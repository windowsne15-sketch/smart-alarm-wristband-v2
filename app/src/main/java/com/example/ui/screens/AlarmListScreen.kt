package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ble.BleViewModel
import com.example.model.AlarmConfig
import com.example.model.AlarmScheduleCalculator
import com.example.model.BleState
import com.example.model.VibrationPattern
import com.example.ui.components.HapticPatternIcon
import com.example.ui.components.WristbandVectorIcon
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldConnected
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

@Composable
fun AlarmListScreen(
    viewModel: BleViewModel,
    onEditAlarm: (AlarmConfig) -> Unit,
    onOpenConnection: () -> Unit,
    onLaunchSimulator: (AlarmConfig) -> Unit
) {
    // Live ticker so countdown always stays accurate
    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000)
            nowTick = System.currentTimeMillis()
        }
    }

    val nowCal = remember(nowTick) { Calendar.getInstance() }
    val activeAlarms = viewModel.alarmsList.filter { it.isActive }

    var nextAlarm: AlarmConfig? = null
    var minSeconds = Long.MAX_VALUE
    activeAlarms.forEach { alarm ->
        val sec = AlarmScheduleCalculator.computeSecondsUntilNext(
            hour = alarm.hour,
            minute = alarm.minute,
            daysActive = alarm.daysActive,
            now = nowCal
        )
        if (sec < minSeconds) {
            minSeconds = sec
            nextAlarm = alarm
        }
    }

    Scaffold(
        containerColor = ObsidianBg,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    val fresh = AlarmConfig(
                        id = 0,
                        initialTitleAr = "منبه جديد",
                        titleEn = "New Alarm",
                        initialHour = 7,
                        initialMinute = 0,
                        initialPattern = 1,
                        initialDuration = 20,
                        initialIsActive = true
                    )
                    onEditAlarm(fresh)
                },
                containerColor = AmberAccent,
                contentColor = ObsidianBg,
                shape = CircleShape,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                modifier = Modifier.size(58.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "إضافة منبه",
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar: Brand title + Compact Wristband Status Pill
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "PulseBand",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            letterSpacing = 0.4.sp
                        )
                        Text(
                            text = "سوار المنبه الذكي",
                            fontSize = 12.sp,
                            color = TextTertiary
                        )
                    }

                    WristbandStatusPill(
                        state = viewModel.connectionState,
                        syncedCount = viewModel.syncedWristbandCount,
                        onClick = onOpenConnection
                    )
                }
            }

            // Hero Next Alarm Card
            item(key = "hero") {
                NextAlarmHeroCard(
                    nextAlarm = nextAlarm,
                    secondsRemaining = if (nextAlarm != null) minSeconds else -1L,
                    isConnected = viewModel.connectionState == BleState.CONNECTED,
                    onSyncClick = {
                        if (viewModel.connectionState == BleState.CONNECTED) {
                            viewModel.syncAllAlarms()
                        } else {
                            onOpenConnection()
                        }
                    }
                )
            }

            // Section label
            item(key = "section_label") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "المنبهات",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondary
                    )
                    Text(
                        text = "${activeAlarms.size} من ${viewModel.alarmsList.size} نشط",
                        fontSize = 12.sp,
                        color = TextTertiary
                    )
                }
            }

            if (viewModel.alarmsList.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(ObsidianSurface)
                            .border(1.dp, ObsidianBorder, RoundedCornerShape(20.dp))
                            .padding(vertical = 42.dp, horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            WristbandVectorIcon(size = 34.dp, tint = TextTertiary)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "لا توجد منبهات بعد",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "اضغط على زر الإضافة لإنشاء أول منبه ومزامنته مع السوار",
                                fontSize = 12.sp,
                                color = TextTertiary
                            )
                        }
                    }
                }
            } else {
                items(viewModel.alarmsList, key = { it.id }) { alarm ->
                    AlarmItemCard(
                        alarm = alarm,
                        onCardClick = { onEditAlarm(alarm.createDraftCopy()) },
                        onToggleActive = { active -> viewModel.toggleAlarmActive(alarm, active) },
                        onLaunchSimulator = { onLaunchSimulator(alarm) },
                        onSync = { viewModel.syncAlarm(alarm) },
                        onDuplicate = { viewModel.duplicateAlarm(alarm) },
                        onDelete = { viewModel.deleteAlarm(alarm) }
                    )
                }
            }
        }
    }
}

@Composable
private fun WristbandStatusPill(
    state: BleState,
    syncedCount: Int,
    onClick: () -> Unit
) {
    val isPulsing = state == BleState.SCANNING || state == BleState.CONNECTING
    val infiniteTransition = rememberInfiniteTransition(label = "ble_dot")
    val dotAlpha by if (isPulsing) {
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(850, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "dot_alpha"
        )
    } else {
        remember { mutableStateOf(1f) }
    }

    val (dotColor, bgColor, borderColor, label) = when (state) {
        BleState.CONNECTED -> Quad(
            EmeraldConnected,
            EmeraldContainer,
            EmeraldConnected.copy(alpha = 0.32f),
            if (syncedCount >= 0) "متصل · $syncedCount" else "متصل"
        )
        BleState.SCANNING -> Quad(AmberAccent, AmberContainer, AmberBorder, "بحث...")
        BleState.CONNECTING -> Quad(AmberAccent, AmberContainer, AmberBorder, "اتصال...")
        BleState.ERROR -> Quad(CrimsonAlert, ObsidianSurface, CrimsonAlert.copy(alpha = 0.35f), "خطأ")
        BleState.DISCONNECTED -> Quad(TextTertiary, ObsidianSurface, ObsidianBorder, "غير متصل")
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .alpha(dotAlpha)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TextPrimary
        )
        WristbandVectorIcon(size = 15.dp, tint = dotColor)
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
private fun NextAlarmHeroCard(
    nextAlarm: AlarmConfig?,
    secondsRemaining: Long,
    isConnected: Boolean,
    onSyncClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        ObsidianSurfaceElevated,
                        ObsidianSurface
                    )
                )
            )
            .border(
                width = 1.dp,
                color = if (nextAlarm != null) AmberBorder else ObsidianBorder,
                shape = RoundedCornerShape(22.dp)
            )
            .padding(20.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (nextAlarm != null) "المنبه القادم" else "لا يوجد منبه نشط",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (nextAlarm != null) AmberAccent else TextTertiary
                )

                Text(
                    text = if (isConnected) "مزامنة الآن" else "توصيل السوار",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AmberGlow,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AmberContainer)
                        .clickable { onSyncClick() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (nextAlarm != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = AlarmScheduleCalculator.formatRemainingArabic(secondsRemaining),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${nextAlarm.titleAr} · ${VibrationPattern.fromId(nextAlarm.vibrationPattern).labelAr}",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = String.format(Locale.US, "%02d:%02d", nextAlarm.hour, nextAlarm.minute),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Light,
                        color = AmberGlow,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            } else {
                Text(
                    text = "فعّل أحد المنبهات أو أضف منبهاً جديداً لجدولة السوار.",
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun AlarmItemCard(
    alarm: AlarmConfig,
    onCardClick: () -> Unit,
    onToggleActive: (Boolean) -> Unit,
    onLaunchSimulator: () -> Unit,
    onSync: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val pattern = VibrationPattern.fromId(alarm.vibrationPattern)
    val contentAlpha = if (alarm.isActive) 1f else 0.48f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(ObsidianSurface)
            .border(
                width = 1.dp,
                color = if (alarm.isActive) ObsidianBorder else ObsidianBorder.copy(alpha = 0.5f),
                shape = RoundedCornerShape(20.dp)
            )
            .clickable { onCardClick() }
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Time + Title
            Column(
                modifier = Modifier
                    .weight(1f)
                    .alpha(contentAlpha)
            ) {
                Text(
                    text = String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minute),
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Light,
                    color = TextPrimary,
                    style = TextStyle(
                        fontFeatureSettings = "tnum",
                        letterSpacing = (-0.8).sp
                    )
                )
                Text(
                    text = alarm.titleAr,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Switch + Overflow menu
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Switch(
                    checked = alarm.isActive,
                    onCheckedChange = onToggleActive,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBg,
                        checkedTrackColor = AmberAccent,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = ObsidianSurfaceHigh,
                        uncheckedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.testTag("alarm_active_switch_${alarm.id}")
                )

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "خيارات",
                            tint = TextTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        modifier = Modifier.background(ObsidianSurfaceElevated)
                    ) {
                        DropdownMenuItem(
                            text = { Text("تعديل", color = TextPrimary, fontSize = 13.sp) },
                            onClick = {
                                menuExpanded = false
                                onCardClick()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("معاينة الاهتزاز", color = TextPrimary, fontSize = 13.sp) },
                            onClick = {
                                menuExpanded = false
                                onLaunchSimulator()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("مزامنة هذا المنبه", color = TextPrimary, fontSize = 13.sp) },
                            onClick = {
                                menuExpanded = false
                                onSync()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("نسخ المنبه", color = TextPrimary, fontSize = 13.sp) },
                            onClick = {
                                menuExpanded = false
                                onDuplicate()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("حذف", color = CrimsonAlert, fontSize = 13.sp) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Bottom subtle metadata bar: Weekday pills + Haptic pattern badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(contentAlpha),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                AlarmScheduleCalculator.arabicShortDays.forEachIndexed { idx, letter ->
                    val active = alarm.daysActive.getOrNull(idx) == true
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (active) AmberContainer else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = letter,
                            fontSize = 10.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (active) AmberAccent else TextTertiary.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                HapticPatternIcon(
                    patternId = pattern.id,
                    size = 14.dp,
                    tint = if (alarm.isActive) AmberAccent else TextTertiary
                )
                Text(
                    text = "${pattern.labelAr} · ${alarm.durationSeconds}ث",
                    fontSize = 11.sp,
                    color = TextSecondary
                )
            }
        }
    }
}
