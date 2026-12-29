/*
 * ============================================================================
 * PulseBand — ESP32-C3 Smart Alarm Wristband Firmware (v2.0)
 * Target Board: ESP32-C3 (e.g. ESP32-C3 SuperMini — GPIO 8/9/10)
 *
 * Key Upgrades in v2.0:
 *  - Collision-free alarm slots (matches originalId or allocates free slot)
 *  - Short press (< 1.8s) = Snooze | Long press (>= 1.8s) = Full Stop
 *  - Post-ring BLE grace window (45s) before Deep Sleep
 *  - Clean BLE protocol: ID|Sec|Dur|Pat|SnzMin|SnzCnt, CLEAR_ALL,
 *    TEST[:pat:dur], STOP, SNOOZE, PING -> PONG:<activeCount> + ACK:<id>
 *  - Configurable LED polarity for ESP32-C3 SuperMini onboard LED (GPIO 8)
 * ============================================================================
 */

#include <Arduino.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>
#include <sys/time.h>
#include "esp_sleep.h"

// BLE Service & Characteristic UUIDs (must match Android companion app)
#define SERVICE_UUID        "4fafc201-1fb5-459e-8fcc-c5c9c331914b"
#define CHARACTERISTIC_UUID "beb5483e-36e1-4688-b7f5-ea07361b26a8"

// Hardware Pins (ESP32-C3 SuperMini default)
constexpr int  BUTTON_PIN              = 9;     // Tactile button (active-LOW with internal pull-up)
constexpr int  VIBRATOR_PIN            = 10;    // PWM-capable motor driver / MOSFET gate
constexpr int  LED_PIN                 = 8;     // Onboard status LED on ESP32-C3 SuperMini
constexpr bool LED_ACTIVE_LOW          = true;  // Set false if your LED turns ON with HIGH

// Timing Constants
constexpr int  MAX_ALARMS              = 10;
constexpr unsigned long long LONG_PRESS_MS          = 1800ULL;   // Hold >= 1.8s while ringing to STOP
constexpr unsigned long long BLE_ADV_TIMEOUT_MS     = 120000ULL; // 2 min idle advertising window
constexpr unsigned long long POST_RING_GRACE_MS     = 45000ULL;  // 45s window after ring before sleep

// Monotonic time preserved across Deep Sleep via RTC
unsigned long long getSystemTimeMs() {
    struct timeval tv;
    gettimeofday(&tv, nullptr);
    return (unsigned long long)tv.tv_sec * 1000ULL + (tv.tv_usec / 1000ULL);
}

inline void setStatusLed(bool on) {
    digitalWrite(LED_PIN, (on ^ LED_ACTIVE_LOW) ? HIGH : LOW);
}

// Persistent Alarm Slot (stored in RTC memory across Deep Sleep)
struct AlarmSlot {
    bool               used                  = false;
    bool               active                = false;
    int                originalId            = -1;
    unsigned long long triggerTimeMs         = 0;
    int                vibePattern           = 1;
    int                vibeDurationSec       = 20;
    int                snoozeDurationMinutes = 5;
    int                snoozeCount           = 3;
    int                snoozeRemaining       = 0;
};

RTC_DATA_ATTR AlarmSlot          alarms[MAX_ALARMS];
RTC_DATA_ATTR bool               isVibrating        = false;
RTC_DATA_ATTR bool               isTestVibration    = false;
RTC_DATA_ATTR int                activeAlarmIndex   = -1;
RTC_DATA_ATTR unsigned long long vibrationStartMs   = 0;
RTC_DATA_ATTR int                currentPattern     = 1;
RTC_DATA_ATTR int                currentDurationSec = 10;

// Runtime BLE State
BLEServer*         pServer              = nullptr;
BLECharacteristic* pCharacteristic      = nullptr;
bool               deviceConnected      = false;
bool               bleAdvertisingActive = false;
unsigned long long bleAdvStartMs        = 0;
unsigned long long postRingGraceUntilMs = 0;

// Button Debounce / Press State
bool               btnPressed           = false;
bool               btnLongHandled       = false;
unsigned long long btnPressStartMs      = 0;

// Forward Declarations
void sendBleNotify(const String& msg);
int  findSlotByOriginalId(int alarmId);
int  findFreeSlot();
int  countActiveAlarms();
void clearAllAlarms();
void parseAlarmPayload(const String& payload);
void handleStopCommand(bool sendFeedbackPulse);
void handleSnoozeCommand();
void executeVibrationPatterns();
void startBleAdvertising();
void stopBleAdvertising();
void configureNextAlarmWakeup();
void goToDeepSleep();

// ============================================================================
// BLE Helper & Slot Management
// ============================================================================

void sendBleNotify(const String& msg) {
    if (deviceConnected && pCharacteristic != nullptr) {
        pCharacteristic->setValue(msg.c_str());
        pCharacteristic->notify();
    }
}

int findSlotByOriginalId(int alarmId) {
    for (int i = 0; i < MAX_ALARMS; i++) {
        if (alarms[i].used && alarms[i].originalId == alarmId) {
            return i;
        }
    }
    return -1;
}

int findFreeSlot() {
    for (int i = 0; i < MAX_ALARMS; i++) {
        if (!alarms[i].used) return i;
    }
    for (int i = 0; i < MAX_ALARMS; i++) {
        if (!alarms[i].active) return i;
    }
    return -1;
}

int countActiveAlarms() {
    int n = 0;
    for (int i = 0; i < MAX_ALARMS; i++) {
        if (alarms[i].used && alarms[i].active) n++;
    }
    return n;
}

void clearAllAlarms() {
    for (int i = 0; i < MAX_ALARMS; i++) {
        alarms[i] = AlarmSlot{};
    }
    if (isVibrating && !isTestVibration) {
        isVibrating = false;
        activeAlarmIndex = -1;
        analogWrite(VIBRATOR_PIN, 0);
    }
    configureNextAlarmWakeup();
    Serial.println("[Alarm] All slots cleared.");
}

// ============================================================================
// BLE Callbacks
// ============================================================================

class WristbandServerCallbacks : public BLEServerCallbacks {
    void onConnect(BLEServer* server) override {
        deviceConnected = true;
        bleAdvertisingActive = false;
        Serial.println("[BLE] Companion app connected.");
        if (isVibrating && !isTestVibration && activeAlarmIndex >= 0 && activeAlarmIndex < MAX_ALARMS) {
            sendBleNotify("RINGING:" + String(alarms[activeAlarmIndex].originalId));
        }
    }

    void onDisconnect(BLEServer* server) override {
        deviceConnected = false;
        Serial.println("[BLE] Companion app disconnected. Re-advertising...");
        startBleAdvertising();
    }
};

class WristbandCharCallbacks : public BLECharacteristicCallbacks {
    void onWrite(BLECharacteristic* characteristic) override {
        String rx = characteristic->getValue().c_str();
        rx.trim();
        if (rx.isEmpty()) return;

        Serial.println("[BLE] RX: " + rx);

        if (rx == "PING") {
            sendBleNotify("PONG:" + String(countActiveAlarms()));
        } else if (rx == "CLEAR_ALL") {
            clearAllAlarms();
            sendBleNotify("CLEARED_ALL");
        } else if (rx == "STOP") {
            handleStopCommand(false);
        } else if (rx == "SNOOZE") {
            handleSnoozeCommand();
        } else if (rx == "TEST" || rx.startsWith("TEST:")) {
            int pat = 3;
            int dur = 3;
            if (rx.startsWith("TEST:")) {
                int p = 3, d = 3;
                int matched = sscanf(rx.c_str() + 5, "%d:%d", &p, &d);
                if (matched >= 1) pat = constrain(p, 1, 4);
                if (matched >= 2) dur = constrain(d, 1, 10);
            }
            isTestVibration    = true;
            isVibrating        = true;
            currentPattern     = pat;
            currentDurationSec = dur;
            vibrationStartMs   = getSystemTimeMs();
            sendBleNotify("TESTING:" + String(pat));
            Serial.printf("[Haptic] Test pattern=%d duration=%ds\n", pat, dur);
        } else {
            parseAlarmPayload(rx);
        }
    }
};

// ============================================================================
// Alarm Payload Parser & Actions
// ============================================================================

void parseAlarmPayload(const String& payload) {
    int  alarmId        = 0;
    long secondsToWait  = 0;
    int  vDuration      = 0;
    int  vPattern       = 0;
    int  snoozeDuration = 5;
    int  snoozeLimit    = 3;

    // Protocol: ID|SecondsToWait|Duration|Pattern|SnoozeDuration|SnoozeCount
    // Clear:    ID|0|0|0
    int parsed = sscanf(payload.c_str(), "%d|%ld|%d|%d|%d|%d",
                        &alarmId, &secondsToWait, &vDuration, &vPattern,
                        &snoozeDuration, &snoozeLimit);

    if (parsed < 3 || alarmId < 0) {
        Serial.println("[Alarm] Invalid payload format.");
        sendBleNotify("ERR:PARSE");
        return;
    }

    int slotIdx = findSlotByOriginalId(alarmId);

    // Deactivation / Delete command
    if (vDuration <= 0 || vPattern <= 0) {
        if (slotIdx >= 0) {
            alarms[slotIdx] = AlarmSlot{};
            if (isVibrating && !isTestVibration && activeAlarmIndex == slotIdx) {
                isVibrating = false;
                activeAlarmIndex = -1;
                analogWrite(VIBRATOR_PIN, 0);
            }
            Serial.printf("[Alarm] Cleared ID=%d (slot %d)\n", alarmId, slotIdx);
        }
        configureNextAlarmWakeup();
        sendBleNotify("CLEARED:" + String(alarmId));
        return;
    }

    if (slotIdx < 0) {
        slotIdx = findFreeSlot();
    }
    if (slotIdx < 0) {
        Serial.println("[Alarm] Storage full (MAX_ALARMS reached).");
        sendBleNotify("ERR:FULL");
        return;
    }

    if (secondsToWait < 1) secondsToWait = 1;

    AlarmSlot& slot            = alarms[slotIdx];
    slot.used                  = true;
    slot.active                = true;
    slot.originalId            = alarmId;
    slot.triggerTimeMs         = getSystemTimeMs() + ((unsigned long long)secondsToWait * 1000ULL);
    slot.vibeDurationSec       = constrain(vDuration, 5, 120);
    slot.vibePattern           = constrain(vPattern, 1, 4);
    slot.snoozeDurationMinutes = (parsed >= 5) ? constrain(snoozeDuration, 1, 30) : 5;
    slot.snoozeCount           = (parsed >= 6) ? snoozeLimit : 3;
    slot.snoozeRemaining       = slot.snoozeCount;

    Serial.printf("[Alarm] Saved ID=%d -> slot %d | in %lds | dur=%ds pat=%d snz=%dm x%d\n",
                  alarmId, slotIdx, secondsToWait, slot.vibeDurationSec,
                  slot.vibePattern, slot.snoozeDurationMinutes, slot.snoozeCount);

    configureNextAlarmWakeup();
    sendBleNotify("ACK:" + String(alarmId));
}

void handleStopCommand(bool sendFeedbackPulse) {
    isVibrating     = false;
    isTestVibration = false;
    analogWrite(VIBRATOR_PIN, 0);

    if (activeAlarmIndex >= 0 && activeAlarmIndex < MAX_ALARMS) {
        alarms[activeAlarmIndex].active          = false;
        alarms[activeAlarmIndex].snoozeRemaining = 0;
        activeAlarmIndex                         = -1;
    }

    if (sendFeedbackPulse) {
        // Two crisp confirmation taps so the user feels the alarm is completely stopped
        for (int k = 0; k < 2; k++) {
            analogWrite(VIBRATOR_PIN, 200);
            delay(80);
            analogWrite(VIBRATOR_PIN, 0);
            delay(70);
        }
    }

    sendBleNotify("STOPPED");
    postRingGraceUntilMs = getSystemTimeMs() + POST_RING_GRACE_MS;
    configureNextAlarmWakeup();
    Serial.println("[Alarm] Stopped completely.");
}

void handleSnoozeCommand() {
    if (isTestVibration) {
        handleStopCommand(false);
        return;
    }

    isVibrating = false;
    analogWrite(VIBRATOR_PIN, 0);

    if (activeAlarmIndex >= 0 && activeAlarmIndex < MAX_ALARMS) {
        AlarmSlot& slot = alarms[activeAlarmIndex];
        if (slot.snoozeRemaining == 999 || slot.snoozeRemaining > 0) {
            if (slot.snoozeRemaining != 999) {
                slot.snoozeRemaining--;
            }
            slot.triggerTimeMs = getSystemTimeMs() +
                                 ((unsigned long long)slot.snoozeDurationMinutes * 60ULL * 1000ULL);
            slot.active = true;
            sendBleNotify("SNOOZED:" + String(slot.snoozeDurationMinutes) + ":" + String(slot.snoozeRemaining));
            Serial.printf("[Alarm] Snoozed slot %d for %d min (remaining: %d)\n",
                          activeAlarmIndex, slot.snoozeDurationMinutes, slot.snoozeRemaining);
        } else {
            slot.active      = false;
            activeAlarmIndex = -1;
            sendBleNotify("STOPPED");
            Serial.println("[Alarm] No snoozes remaining; stopped.");
        }
    } else {
        sendBleNotify("STOPPED");
    }

    postRingGraceUntilMs = getSystemTimeMs() + POST_RING_GRACE_MS;
    configureNextAlarmWakeup();
}

// ============================================================================
// Non-Blocking Haptic Driver
// ============================================================================

void executeVibrationPatterns() {
    if (!isVibrating) {
        analogWrite(VIBRATOR_PIN, 0);
        return;
    }

    unsigned long long now     = getSystemTimeMs();
    unsigned long long elapsed = now - vibrationStartMs;
    unsigned long long maxMs   = (unsigned long long)currentDurationSec * 1000ULL;

    if (elapsed >= maxMs) {
        isVibrating = false;
        analogWrite(VIBRATOR_PIN, 0);

        if (isTestVibration) {
            isTestVibration = false;
            sendBleNotify("TEST_DONE");
            Serial.println("[Haptic] Test finished.");
            return;
        }

        Serial.println("[Haptic] Ring cycle timed out.");
        if (activeAlarmIndex >= 0 && activeAlarmIndex < MAX_ALARMS) {
            AlarmSlot& slot = alarms[activeAlarmIndex];
            if (slot.snoozeRemaining == 999 || slot.snoozeRemaining > 0) {
                if (slot.snoozeRemaining != 999) {
                    slot.snoozeRemaining--;
                }
                slot.triggerTimeMs = now + ((unsigned long long)slot.snoozeDurationMinutes * 60ULL * 1000ULL);
                slot.active        = true;
                sendBleNotify("SNOOZED:" + String(slot.snoozeDurationMinutes) + ":" + String(slot.snoozeRemaining));
                Serial.printf("[Alarm] Auto-snoozed slot %d (%d min, rem=%d)\n",
                              activeAlarmIndex, slot.snoozeDurationMinutes, slot.snoozeRemaining);
            } else {
                slot.active      = false;
                activeAlarmIndex = -1;
                sendBleNotify("STOPPED");
            }
        } else {
            sendBleNotify("STOPPED");
        }

        postRingGraceUntilMs = now + POST_RING_GRACE_MS;
        configureNextAlarmWakeup();
        return;
    }

    switch (currentPattern) {
        case 1: { // Heartbeat double pulse
            unsigned long long phase = elapsed % 700ULL;
            if (phase < 140ULL) {
                analogWrite(VIBRATOR_PIN, 255);
            } else if (phase >= 210ULL && phase < 340ULL) {
                analogWrite(VIBRATOR_PIN, 185);
            } else {
                analogWrite(VIBRATOR_PIN, 0);
            }
            break;
        }
        case 2: { // Soft breathing wave
            float angle = ((float)elapsed / 700.0f) * PI;
            int intensity = (int)(((sinf(angle) + 1.0f) * 0.5f) * 240.0f);
            analogWrite(VIBRATOR_PIN, intensity);
            break;
        }
        case 3: // Continuous steady buzz
            analogWrite(VIBRATOR_PIN, 255);
            break;
        case 4: { // Progressive crescendo
            float progress = (maxMs > 0) ? ((float)elapsed / (float)maxMs) : 1.0f;
            if (progress > 1.0f) progress = 1.0f;
            int intensity = 45 + (int)(progress * 210.0f);
            analogWrite(VIBRATOR_PIN, intensity);
            break;
        }
        default:
            analogWrite(VIBRATOR_PIN, 200);
            break;
    }
}

// ============================================================================
// BLE Power & Deep Sleep
// ============================================================================

void startBleAdvertising() {
    if (!bleAdvertisingActive) {
        BLEDevice::startAdvertising();
        bleAdvertisingActive = true;
        Serial.println("[BLE] Advertising started.");
    }
    bleAdvStartMs = getSystemTimeMs();
}

void stopBleAdvertising() {
    if (bleAdvertisingActive) {
        BLEDevice::getAdvertising()->stop();
        bleAdvertisingActive = false;
        Serial.println("[BLE] Advertising stopped.");
    }
}

void configureNextAlarmWakeup() {
    unsigned long long now     = getSystemTimeMs();
    unsigned long long minRem  = 0xFFFFFFFFFFFFFFFFULL;
    int                nextIdx = -1;

    for (int i = 0; i < MAX_ALARMS; i++) {
        if (alarms[i].used && alarms[i].active) {
            unsigned long long rem = (alarms[i].triggerTimeMs > now)
                                         ? (alarms[i].triggerTimeMs - now)
                                         : 0ULL;
            if (rem < minRem) {
                minRem  = rem;
                nextIdx = i;
            }
        }
    }

    if (nextIdx >= 0) {
        uint64_t sleepUs = (uint64_t)minRem * 1000ULL;
        if (sleepUs < 20000ULL) sleepUs = 20000ULL;
        esp_sleep_enable_timer_wakeup(sleepUs);
        Serial.printf("[Sleep] Next timer wakeup: slot %d in %llu ms\n", nextIdx, minRem);
    } else {
        esp_sleep_disable_wakeup_source(ESP_SLEEP_WAKEUP_TIMER);
        Serial.println("[Sleep] No active future alarms.");
    }
}

void goToDeepSleep() {
    Serial.println("[Sleep] Entering Deep Sleep...");
    stopBleAdvertising();

    analogWrite(VIBRATOR_PIN, 0);
    digitalWrite(VIBRATOR_PIN, LOW);
    setStatusLed(false);

#if CONFIG_IDF_TARGET_ESP32
    esp_sleep_enable_ext0_wakeup((gpio_num_t)BUTTON_PIN, 0);
#else
    esp_deep_sleep_enable_gpio_wakeup(1ULL << BUTTON_PIN, ESP_GPIO_WAKEUP_GPIO_LOW);
#endif

    configureNextAlarmWakeup();
    delay(80);
    esp_deep_sleep_start();
}

// ============================================================================
// Setup & Main Loop
// ============================================================================

void triggerAlarmSlot(int idx, unsigned long long now) {
    alarms[idx].active = false;
    activeAlarmIndex   = idx;
    currentPattern     = alarms[idx].vibePattern;
    currentDurationSec = alarms[idx].vibeDurationSec;
    isTestVibration    = false;
    isVibrating        = true;
    vibrationStartMs   = now;

    Serial.printf("[Alarm] TRIGGERED slot %d (ID=%d, pat=%d, dur=%ds)\n",
                  idx, alarms[idx].originalId, currentPattern, currentDurationSec);

    startBleAdvertising();
    sendBleNotify("RINGING:" + String(alarms[idx].originalId));
}

void setup() {
    Serial.begin(115200);
    delay(80);

    Serial.println("\n=== PulseBand ESP32-C3 Wristband v2.0 ===");

    pinMode(BUTTON_PIN, INPUT_PULLUP);
    pinMode(VIBRATOR_PIN, OUTPUT);
    analogWrite(VIBRATOR_PIN, 0);
    digitalWrite(VIBRATOR_PIN, LOW);
    pinMode(LED_PIN, OUTPUT);
    setStatusLed(false);

    // Initialize BLE Server
    BLEDevice::init("Smart-Wristband");
    pServer = BLEDevice::createServer();
    pServer->setCallbacks(new WristbandServerCallbacks());

    BLEService* pService = pServer->createService(SERVICE_UUID);
    pCharacteristic = pService->createCharacteristic(
        CHARACTERISTIC_UUID,
        BLECharacteristic::PROPERTY_WRITE |
        BLECharacteristic::PROPERTY_WRITE_NR |
        BLECharacteristic::PROPERTY_NOTIFY
    );
    pCharacteristic->addDescriptor(new BLE2902());
    pCharacteristic->setCallbacks(new WristbandCharCallbacks());
    pService->start();

    BLEAdvertising* pAdvertising = BLEDevice::getAdvertising();
    pAdvertising->addServiceUUID(SERVICE_UUID);
    pAdvertising->setScanResponse(true);
    pAdvertising->setMinPreferred(0x06);
    pAdvertising->setMinPreferred(0x12);

    esp_sleep_wakeup_cause_t cause = esp_sleep_get_wakeup_cause();
    Serial.printf("[Boot] Wakeup cause: %d\n", (int)cause);

    if (cause == ESP_SLEEP_WAKEUP_TIMER) {
        unsigned long long now = getSystemTimeMs();
        int triggeredIdx = -1;
        for (int i = 0; i < MAX_ALARMS; i++) {
            if (alarms[i].used && alarms[i].active && now >= alarms[i].triggerTimeMs) {
                triggeredIdx = i;
                break;
            }
        }
        // Tolerance fallback if woken slightly early (< 3s)
        if (triggeredIdx < 0) {
            unsigned long long minDiff = 3000ULL;
            for (int i = 0; i < MAX_ALARMS; i++) {
                if (alarms[i].used && alarms[i].active && alarms[i].triggerTimeMs > now) {
                    unsigned long long d = alarms[i].triggerTimeMs - now;
                    if (d < minDiff) {
                        minDiff = d;
                        triggeredIdx = i;
                    }
                }
            }
        }

        if (triggeredIdx >= 0) {
            triggerAlarmSlot(triggeredIdx, now);
        } else {
            startBleAdvertising();
        }
    } else if (cause == ESP_SLEEP_WAKEUP_GPIO) {
        // Woken manually by button press -> advertise BLE so phone can connect
        isVibrating     = false;
        isTestVibration = false;
        startBleAdvertising();
    } else {
        // Cold boot -> clear RTC memory cleanly and advertise
        clearAllAlarms();
        isVibrating     = false;
        isTestVibration = false;
        startBleAdvertising();
    }
}

void loop() {
    unsigned long long now = getSystemTimeMs();

    // 1. Haptic state machine
    executeVibrationPatterns();

    // 2. Check due alarms while awake
    if (!isVibrating) {
        for (int i = 0; i < MAX_ALARMS; i++) {
            if (alarms[i].used && alarms[i].active && now >= alarms[i].triggerTimeMs) {
                triggerAlarmSlot(i, now);
                break;
            }
        }
    }

    // 3. Status LED (solid when connected, gentle blink when advertising)
    static unsigned long long lastBlinkMs = 0;
    static bool ledState = false;
    if (deviceConnected) {
        setStatusLed(true);
    } else if (bleAdvertisingActive) {
        if (now - lastBlinkMs >= 600ULL) {
            lastBlinkMs = now;
            ledState = !ledState;
            setStatusLed(ledState);
        }
    } else {
        setStatusLed(false);
    }

    // 4. Physical Button (short press = snooze / wake BLE, long press >= 1.8s while ringing = STOP)
    bool rawDown = (digitalRead(BUTTON_PIN) == LOW);
    if (rawDown && !btnPressed) {
        btnPressed     = true;
        btnLongHandled = false;
        btnPressStartMs = now;
    } else if (rawDown && btnPressed && !btnLongHandled) {
        if (isVibrating && (now - btnPressStartMs >= LONG_PRESS_MS)) {
            btnLongHandled = true;
            Serial.println("[Button] Long press -> Full STOP");
            handleStopCommand(true);
        }
    } else if (!rawDown && btnPressed) {
        unsigned long long heldMs = now - btnPressStartMs;
        btnPressed = false;
        if (!btnLongHandled && heldMs >= 40ULL) {
            if (isVibrating) {
                Serial.println("[Button] Short press -> SNOOZE");
                handleSnoozeCommand();
            } else {
                Serial.println("[Button] Short press -> Extend BLE advertising");
                startBleAdvertising();
            }
        }
    }

    // 5. Power-saving Deep Sleep checks (only when disconnected & not vibrating)
    if (!deviceConnected && !isVibrating) {
        bool postRingDone = (postRingGraceUntilMs > 0 && now >= postRingGraceUntilMs);
        bool advTimedOut  = (bleAdvertisingActive && (now - bleAdvStartMs >= BLE_ADV_TIMEOUT_MS));
        if (postRingDone || advTimedOut) {
            postRingGraceUntilMs = 0;
            goToDeepSleep();
        }
    }

    delay(10);
}
