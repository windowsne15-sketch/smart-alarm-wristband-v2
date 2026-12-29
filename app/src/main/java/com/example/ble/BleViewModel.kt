package com.example.ble

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AlarmDatabase
import com.example.AlarmRepository
import com.example.model.AlarmConfig
import com.example.model.AlarmScheduleCalculator
import com.example.model.BleState
import com.example.model.LogType
import com.example.model.StatusLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@SuppressLint("MissingPermission")
class BleViewModel(application: Application) : AndroidViewModel(application) {

    var connectionState by mutableStateOf(BleState.DISCONNECTED)
        private set

    var connectedDeviceName by mutableStateOf<String?>(null)
        private set

    var connectedDeviceAddress by mutableStateOf<String?>(null)
        private set

    var syncedWristbandCount by mutableIntStateOf(-1)
        private set

    var isSyncing by mutableStateOf(false)
        private set

    val logsList = mutableStateListOf<StatusLog>()
    val alarmsList = mutableStateListOf<AlarmConfig>()

    var activeRingingAlarm by mutableStateOf<AlarmConfig?>(null)
        private set

    private val database = AlarmDatabase.getDatabase(application)
    private val repository = AlarmRepository(database.alarmDao)

    private val bluetoothManager = application.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager?
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private var bluetoothGatt: BluetoothGatt? = null
    private var writeCharacteristic: BluetoothGattCharacteristic? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var scanJob: Job? = null
    private var reconnectJob: Job? = null
    private var writeWatchdogJob: Job? = null

    // Serialized GATT write queue to prevent Android BLE packet drops
    private val commandQueue = ArrayDeque<String>()
    private var isWriteInFlight = false
    private var pendingAutoSyncAfterDescriptor = false

    private var isUserInitiatedDisconnect = false
    private var isReconnecting = false
    private var lastTriggeredDay = -1
    private var lastTriggeredHour = -1
    private var lastTriggeredMinute = -1
    private var seededDefaults = false

    companion object {
        const val TARGET_DEVICE_NAME = "Smart-Wristband"
        const val SERVICE_UUID_STRING = "4fafc201-1fb5-459e-8fcc-c5c9c331914b"
        const val CHARACTERISTIC_UUID_STRING = "beb5483e-36e1-4688-b7f5-ea07361b26a8"
        private const val CCCD_UUID_STRING = "00002902-0000-1000-8000-00805f9b34fb"
        private const val MAX_LOGS = 80
    }

    init {
        viewModelScope.launch {
            repository.allAlarmsFlow.collect { newList ->
                if (newList.isEmpty() && !seededDefaults) {
                    seededDefaults = true
                    val defaults = listOf(
                        AlarmConfig(
                            id = 0,
                            initialTitleAr = "الاستيقاظ الصباحي",
                            titleEn = "Morning Wake",
                            initialHour = 6,
                            initialMinute = 30,
                            initialPattern = 1,
                            initialDuration = 20,
                            initialIsActive = true,
                            initialDays = listOf(false, true, true, true, true, true, false)
                        ),
                        AlarmConfig(
                            id = 0,
                            initialTitleAr = "بداية العمل",
                            titleEn = "Work Routine",
                            initialHour = 8,
                            initialMinute = 0,
                            initialPattern = 2,
                            initialDuration = 25,
                            initialIsActive = true,
                            initialDays = listOf(false, true, true, true, true, true, false)
                        )
                    )
                    defaults.forEach { repository.insertAlarm(it) }
                } else {
                    alarmsList.clear()
                    alarmsList.addAll(newList)
                }
            }
        }

        // Background minute monitor: auto-reconnects wristband at due alarm minute
        viewModelScope.launch {
            while (true) {
                delay(1000)
                val now = Calendar.getInstance()
                val dayOfYear = now.get(Calendar.DAY_OF_YEAR)
                val curHour = now.get(Calendar.HOUR_OF_DAY)
                val curMin = now.get(Calendar.MINUTE)
                val dayIdx = AlarmScheduleCalculator.calendarDayToIndex(now.get(Calendar.DAY_OF_WEEK))

                val alreadyTriggeredThisMinute =
                    lastTriggeredDay == dayOfYear &&
                        lastTriggeredHour == curHour &&
                        lastTriggeredMinute == curMin

                if (activeRingingAlarm == null && !alreadyTriggeredThisMinute) {
                    val due = alarmsList.firstOrNull { alarm ->
                        if (!alarm.isActive || alarm.hour != curHour || alarm.minute != curMin) {
                            false
                        } else {
                            val hasRepeat = alarm.daysActive.any { it }
                            !hasRepeat || (alarm.daysActive.getOrNull(dayIdx) == true)
                        }
                    }
                    if (due != null) {
                        lastTriggeredDay = dayOfYear
                        lastTriggeredHour = curHour
                        lastTriggeredMinute = curMin
                        addLog("حان موعد منبه «${due.titleAr}».", LogType.INFO)
                        if (connectionState == BleState.DISCONNECTED || connectionState == BleState.ERROR) {
                            startDeviceScanning()
                        }
                    }
                }
            }
        }
    }

    // ========================================================================
    // Alarm CRUD & Sync
    // ========================================================================

    fun saveAlarm(draft: AlarmConfig) {
        viewModelScope.launch {
            if (draft.id == 0) {
                val insertedId = repository.insertAlarm(draft).toInt()
                addLog("تمت إضافة منبه «${draft.titleAr}».", LogType.SUCCESS)
                val savedCopy = AlarmConfig(
                    id = insertedId,
                    initialTitleAr = draft.titleAr,
                    titleEn = draft.titleEn,
                    initialHour = draft.hour,
                    initialMinute = draft.minute,
                    initialPattern = draft.vibrationPattern,
                    initialDuration = draft.durationSeconds,
                    initialIsActive = draft.isActive,
                    initialMission = draft.mission,
                    initialDays = draft.daysActive.toList(),
                    initialSnoozeDuration = draft.snoozeDurationMinutes,
                    initialSnoozeCount = draft.snoozeCount
                )
                if (connectionState == BleState.CONNECTED && savedCopy.isActive) {
                    syncAlarm(savedCopy)
                    enqueueCommand("PING")
                }
            } else {
                repository.updateAlarm(draft)
                addLog("تم تحديث منبه «${draft.titleAr}».", LogType.SUCCESS)
                if (connectionState == BleState.CONNECTED) {
                    if (draft.isActive) {
                        syncAlarm(draft)
                    } else {
                        enqueueCommand("${draft.id}|0|0|0")
                    }
                    enqueueCommand("PING")
                }
            }
        }
    }

    fun duplicateAlarm(source: AlarmConfig) {
        val copy = AlarmConfig(
            id = 0,
            initialTitleAr = "${source.titleAr} (نسخة)",
            titleEn = "${source.titleEn} Copy",
            initialHour = source.hour,
            initialMinute = source.minute,
            initialPattern = source.vibrationPattern,
            initialDuration = source.durationSeconds,
            initialIsActive = source.isActive,
            initialMission = source.mission,
            initialDays = source.daysActive.toList(),
            initialSnoozeDuration = source.snoozeDurationMinutes,
            initialSnoozeCount = source.snoozeCount
        )
        saveAlarm(copy)
    }

    fun deleteAlarm(alarm: AlarmConfig) {
        viewModelScope.launch {
            if (alarm.id != 0) {
                if (connectionState == BleState.CONNECTED) {
                    enqueueCommand("${alarm.id}|0|0|0")
                    enqueueCommand("PING")
                }
                repository.deleteById(alarm.id)
                addLog("تم حذف منبه «${alarm.titleAr}».", LogType.INFO)
            }
        }
    }

    fun toggleAlarmActive(alarm: AlarmConfig, isActive: Boolean) {
        alarm.isActive = isActive
        viewModelScope.launch {
            if (alarm.id != 0) {
                repository.updateAlarm(alarm)
                addLog(
                    if (isActive) "تم تفعيل «${alarm.titleAr}»." else "تم إيقاف «${alarm.titleAr}».",
                    LogType.INFO
                )
                if (connectionState == BleState.CONNECTED) {
                    if (isActive) {
                        syncAlarm(alarm)
                    } else {
                        enqueueCommand("${alarm.id}|0|0|0")
                    }
                    enqueueCommand("PING")
                }
            }
        }
    }

    fun syncAllAlarms() {
        if (connectionState != BleState.CONNECTED) {
            addLog("تعذّرت المزامنة: السوار غير متصل.", LogType.ERROR)
            return
        }
        isSyncing = true
        addLog("بدء مزامنة جميع المنبهات النشطة مع السوار...", LogType.INFO)
        enqueueCommand("CLEAR_ALL")
        alarmsList.filter { it.isActive }.forEach { alarm ->
            syncAlarm(alarm)
        }
        enqueueCommand("PING")
    }

    fun syncAlarm(alarm: AlarmConfig) {
        if (connectionState != BleState.CONNECTED) {
            addLog("السوار غير متصل؛ سيتم إرسال المنبه فور الاتصال.", LogType.INFO)
            return
        }
        val secondsToWait = AlarmScheduleCalculator.computeSecondsUntilNext(
            hour = alarm.hour,
            minute = alarm.minute,
            daysActive = alarm.daysActive
        )
        val payload = "${alarm.id}|$secondsToWait|${alarm.durationSeconds}|${alarm.vibrationPattern}|${alarm.snoozeDurationMinutes}|${alarm.snoozeCount}"
        addLog("مزامنة «${alarm.titleAr}» (${AlarmScheduleCalculator.formatRemainingArabic(secondsToWait)}).", LogType.COMMAND)
        enqueueCommand(payload)
    }

    fun testPatternOnWristband(patternId: Int = 1, durationSec: Int = 3) {
        if (connectionState != BleState.CONNECTED) {
            addLog("وصّل السوار أولاً لاختبار الاهتزاز الفعلي.", LogType.ERROR)
            return
        }
        val p = patternId.coerceIn(1, 4)
        val d = durationSec.coerceIn(1, 10)
        addLog("إرسال اختبار اهتزاز (نمط $p لمدة $d ثوانٍ).", LogType.COMMAND)
        enqueueCommand("TEST:$p:$d")
    }

    fun remoteSnoozeAlarm() {
        if (connectionState == BleState.CONNECTED) {
            enqueueCommand("SNOOZE")
            addLog("تم إرسال أمر الغفوة للسوار.", LogType.COMMAND)
        }
        activeRingingAlarm = null
    }

    fun remoteStopAlarm() {
        if (connectionState == BleState.CONNECTED) {
            enqueueCommand("STOP")
            addLog("تم إرسال أمر الإيقاف الكامل للسوار.", LogType.COMMAND)
        }
        activeRingingAlarm = null
    }

    // ========================================================================
    // Logging
    // ========================================================================

    fun addLog(msg: String, type: LogType = LogType.INFO) {
        val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        logsList.add(0, StatusLog(timeLabel, msg, type))
        if (logsList.size > MAX_LOGS) {
            logsList.removeAt(logsList.lastIndex)
        }
    }

    fun clearLogs() {
        logsList.clear()
    }

    // ========================================================================
    // BLE Connection & Serialized GATT Queue
    // ========================================================================

    fun toggleConnection() {
        when (connectionState) {
            BleState.CONNECTED -> {
                addLog("جاري قطع الاتصال بالسوار...", LogType.INFO)
                disconnect()
            }
            BleState.SCANNING, BleState.CONNECTING -> {
                addLog("تم إلغاء محاولة الاتصال.", LogType.INFO)
                stopDeviceScanning()
                disconnect()
            }
            BleState.DISCONNECTED, BleState.ERROR -> {
                isUserInitiatedDisconnect = false
                startDeviceScanning()
            }
        }
    }

    private fun startDeviceScanning() {
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            addLog("يرجى تشغيل البلوتوث على الهاتف أولاً.", LogType.ERROR)
            connectionState = BleState.ERROR
            return
        }

        stopDeviceScanning()
        isUserInitiatedDisconnect = false
        connectionState = BleState.SCANNING
        addLog("جاري البحث عن السوار ($TARGET_DEVICE_NAME)...", LogType.INFO)

        scanJob = viewModelScope.launch {
            try {
                bluetoothAdapter.bluetoothLeScanner?.startScan(bleScanCallback)
                delay(12_000)
                if (connectionState == BleState.SCANNING) {
                    stopDeviceScanning()
                    addLog("لم يتم العثور على السوار. اضغط زر السوار لتنشيط البلوتوث ثم أعد المحاولة.", LogType.INFO)
                    connectionState = BleState.DISCONNECTED
                }
            } catch (e: Exception) {
                addLog("تعذّر بدء البحث: ${e.localizedMessage}", LogType.ERROR)
                connectionState = BleState.ERROR
            }
        }
    }

    private fun stopDeviceScanning() {
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(bleScanCallback)
        } catch (_: Exception) {
        }
        scanJob?.cancel()
        scanJob = null
    }

    private val bleScanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            val device = result?.device ?: return
            val devName = device.name ?: result.scanRecord?.deviceName
            if (devName != null && devName.contains(TARGET_DEVICE_NAME, ignoreCase = true)) {
                stopDeviceScanning()
                mainHandler.post {
                    addLog("تم العثور على السوار: $devName", LogType.SUCCESS)
                    connectGattToDevice(device)
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            mainHandler.post {
                addLog("فشل البحث عن البلوتوث (رمز $errorCode).", LogType.ERROR)
                connectionState = BleState.ERROR
            }
        }
    }

    private fun connectGattToDevice(device: BluetoothDevice) {
        isUserInitiatedDisconnect = false
        connectionState = BleState.CONNECTING
        addLog("جاري الاتصال بالسوار...", LogType.INFO)
        try {
            bluetoothGatt?.close()
            bluetoothGatt = device.connectGatt(
                getApplication(),
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE
            )
        } catch (e: Exception) {
            addLog("فشل الاتصال: ${e.localizedMessage}", LogType.ERROR)
            connectionState = BleState.ERROR
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
            mainHandler.post {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    connectedDeviceName = gatt?.device?.name ?: TARGET_DEVICE_NAME
                    connectedDeviceAddress = gatt?.device?.address
                    addLog("تم الاتصال بالسوار. جاري تهيئة الخدمة...", LogType.SUCCESS)
                    gatt?.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    val lastAddr = connectedDeviceAddress
                    addLog("انقطع الاتصال بالسوار.", LogType.INFO)
                    cleanupGatt()
                    isReconnecting = false

                    if (!isUserInitiatedDisconnect && lastAddr != null) {
                        reconnectJob?.cancel()
                        reconnectJob = viewModelScope.launch {
                            delay(4_000)
                            if (!isUserInitiatedDisconnect && connectionState != BleState.CONNECTED) {
                                tryReconnect(lastAddr)
                            }
                        }
                    }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
            mainHandler.post {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    addLog("تعذّر اكتشاف خدمات السوار (رمز $status).", LogType.ERROR)
                    connectionState = BleState.ERROR
                    return@post
                }

                val service = gatt?.getService(UUID.fromString(SERVICE_UUID_STRING))
                val characteristic = service?.getCharacteristic(UUID.fromString(CHARACTERISTIC_UUID_STRING))
                if (service == null || characteristic == null) {
                    addLog("خدمة السوار غير متوافقة مع الإصدار الحالي.", LogType.ERROR)
                    connectionState = BleState.ERROR
                    return@post
                }

                writeCharacteristic = characteristic
                connectionState = BleState.CONNECTED
                isReconnecting = false

                // Enable notifications FIRST; wait for onDescriptorWrite before syncing alarms!
                val descriptor = characteristic.getDescriptor(UUID.fromString(CCCD_UUID_STRING))
                if (descriptor != null) {
                    pendingAutoSyncAfterDescriptor = true
                    gatt.setCharacteristicNotification(characteristic, true)
                    val started = try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == BluetoothStatusCodes.SUCCESS
                        } else {
                            @Suppress("DEPRECATION")
                            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            gatt.writeDescriptor(descriptor)
                        }
                    } catch (_: Exception) {
                        false
                    }
                    if (!started) {
                        pendingAutoSyncAfterDescriptor = false
                        syncAllAlarms()
                    }
                } else {
                    syncAllAlarms()
                }
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt?,
            descriptor: BluetoothGattDescriptor?,
            status: Int
        ) {
            mainHandler.post {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    addLog("تم تفعيل قناة الإشعارات الفورية.", LogType.SUCCESS)
                }
                if (pendingAutoSyncAfterDescriptor) {
                    pendingAutoSyncAfterDescriptor = false
                    syncAllAlarms()
                }
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?,
            status: Int
        ) {
            mainHandler.post {
                writeWatchdogJob?.cancel()
                isWriteInFlight = false
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    addLog("تعذّر إرسال حزمة للسوار (رمز $status).", LogType.ERROR)
                }
                drainCommandQueue()
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            mainHandler.post {
                handleIncomingNotification(String(value, Charsets.UTF_8))
            }
        }

        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?
        ) {
            val value = characteristic?.value ?: return
            mainHandler.post {
                handleIncomingNotification(String(value, Charsets.UTF_8))
            }
        }
    }

    private fun enqueueCommand(payload: String) {
        mainHandler.post {
            commandQueue.addLast(payload)
            drainCommandQueue()
        }
    }

    private fun drainCommandQueue() {
        if (isWriteInFlight) return
        val nextPayload = commandQueue.removeFirstOrNull()
        if (nextPayload == null) {
            if (isSyncing) isSyncing = false
            return
        }

        val char = writeCharacteristic
        val gatt = bluetoothGatt
        if (char == null || gatt == null) {
            commandQueue.clear()
            isSyncing = false
            return
        }

        isWriteInFlight = true
        val bytes = nextPayload.toByteArray(Charsets.UTF_8)
        val ok = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(
                    char,
                    bytes,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                ) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                char.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                @Suppress("DEPRECATION")
                char.value = bytes
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(char)
            }
        } catch (e: Exception) {
            addLog("خطأ أثناء الإرسال: ${e.localizedMessage}", LogType.ERROR)
            false
        }

        if (!ok) {
            isWriteInFlight = false
            drainCommandQueue()
            return
        }

        // Watchdog in case a BLE stack silently drops onCharacteristicWrite
        writeWatchdogJob?.cancel()
        writeWatchdogJob = viewModelScope.launch {
            delay(2_500)
            if (isWriteInFlight) {
                isWriteInFlight = false
                drainCommandQueue()
            }
        }
    }

    private fun tryReconnect(address: String) {
        if (isUserInitiatedDisconnect || connectionState == BleState.CONNECTED || isReconnecting) return
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) return
        isReconnecting = true
        connectionState = BleState.CONNECTING
        addLog("محاولة إعادة الاتصال التلقائي...", LogType.INFO)
        try {
            val device = bluetoothAdapter.getRemoteDevice(address)
            bluetoothGatt?.close()
            bluetoothGatt = device.connectGatt(
                getApplication(),
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE
            )
        } catch (e: Exception) {
            addLog("فشلت إعادة الاتصال: ${e.localizedMessage}", LogType.ERROR)
            connectionState = BleState.DISCONNECTED
            isReconnecting = false
        }
    }

    private fun handleIncomingNotification(payload: String) {
        val msg = payload.trim()
        when {
            msg.startsWith("RINGING:") -> {
                val id = msg.substringAfter("RINGING:").toIntOrNull()
                val match = alarmsList.firstOrNull { it.id == id } ?: alarmsList.firstOrNull { it.isActive }
                if (match != null) {
                    activeRingingAlarm = match
                    addLog("السوار يرن الآن: ${match.titleAr}", LogType.SUCCESS)
                }
            }
            msg.startsWith("PONG:") -> {
                val count = msg.substringAfter("PONG:").toIntOrNull() ?: 0
                syncedWristbandCount = count
                isSyncing = false
                addLog("تمت المزامنة — المنبهات النشطة على السوار: $count.", LogType.SUCCESS)
            }
            msg.startsWith("ACK:") -> {
                val id = msg.substringAfter("ACK:")
                addLog("تم تأكيد استلام المنبه #$id على السوار.", LogType.SUCCESS)
            }
            msg.startsWith("SNOOZED") -> {
                activeRingingAlarm = null
                addLog("تم تفعيل الغفوة من السوار.", LogType.INFO)
            }
            msg == "STOPPED" || msg == "DISMISSED" -> {
                activeRingingAlarm = null
                addLog("تم إيقاف المنبه.", LogType.INFO)
            }
            msg.startsWith("ERR:") -> {
                addLog("تنبيه من السوار: $msg", LogType.ERROR)
            }
        }
    }

    fun disconnect() {
        isUserInitiatedDisconnect = true
        reconnectJob?.cancel()
        stopDeviceScanning()
        try {
            bluetoothGatt?.disconnect()
        } catch (_: Exception) {
        }
        cleanupGatt()
    }

    private fun cleanupGatt() {
        writeWatchdogJob?.cancel()
        commandQueue.clear()
        isWriteInFlight = false
        pendingAutoSyncAfterDescriptor = false
        isSyncing = false
        try {
            bluetoothGatt?.close()
        } catch (_: Exception) {
        }
        bluetoothGatt = null
        writeCharacteristic = null
        connectedDeviceName = null
        connectedDeviceAddress = null
        syncedWristbandCount = -1
        connectionState = BleState.DISCONNECTED
        activeRingingAlarm = null
    }

    override fun onCleared() {
        super.onCleared()
        disconnect()
    }
}
