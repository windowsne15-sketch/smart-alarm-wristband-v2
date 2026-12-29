package com.example.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Calendar

enum class BleState {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    CONNECTED,
    ERROR
}

enum class LogType {
    INFO,
    SUCCESS,
    COMMAND,
    ERROR
}

data class StatusLog(
    val timestamp: String,
    val message: String,
    val type: LogType = LogType.INFO
)

enum class VibrationPattern(
    val id: Int,
    val labelAr: String,
    val subtitleAr: String
) {
    PULSE(1, "نبض", "نبضات مزدوجة متكررة"),
    WAVE(2, "موجي", "تدرّج ناعم متموج"),
    CONTINUOUS(3, "مستمر", "اهتزاز ثابت وقوي"),
    CRESCENDO(4, "تصاعدي", "يزداد تدريجياً مع الوقت");

    companion object {
        fun fromId(id: Int): VibrationPattern = entries.firstOrNull { it.id == id } ?: PULSE
    }
}

/**
 * Canonical day-of-week indexing used everywhere in PulseBand v2.0:
 *   0 = Sunday (الأحد)
 *   1 = Monday (الاثنين)
 *   2 = Tuesday (الثلاثاء)
 *   3 = Wednesday (الأربعاء)
 *   4 = Thursday (الخميس)
 *   5 = Friday (الجمعة)
 *   6 = Saturday (السبت)
 */
object AlarmScheduleCalculator {

    val arabicShortDays = listOf("ح", "ن", "ث", "ر", "خ", "ج", "س")
    val arabicFullDays  = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")

    fun calendarDayToIndex(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
        Calendar.SUNDAY    -> 0
        Calendar.MONDAY    -> 1
        Calendar.TUESDAY   -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY  -> 4
        Calendar.FRIDAY    -> 5
        Calendar.SATURDAY  -> 6
        else               -> 0
    }

    /**
     * Computes the exact next trigger timestamp in milliseconds, respecting active weekdays.
     * If no weekday is selected, treats the alarm as a one-shot for today (if future) or tomorrow.
     */
    fun computeNextTriggerMillis(
        hour: Int,
        minute: Int,
        daysActive: List<Boolean>,
        now: Calendar = Calendar.getInstance()
    ): Long {
        val hasAnyDay = daysActive.size == 7 && daysActive.any { it }

        for (dayOffset in 0..7) {
            val candidate = (now.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (!candidate.after(now)) continue

            if (!hasAnyDay) {
                return candidate.timeInMillis
            }

            val dayIdx = calendarDayToIndex(candidate.get(Calendar.DAY_OF_WEEK))
            if (daysActive[dayIdx]) {
                return candidate.timeInMillis
            }
        }

        // Fallback: next day at specified time
        return (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun computeSecondsUntilNext(
        hour: Int,
        minute: Int,
        daysActive: List<Boolean>,
        now: Calendar = Calendar.getInstance()
    ): Long {
        val targetMs = computeNextTriggerMillis(hour, minute, daysActive, now)
        return ((targetMs - now.timeInMillis) / 1000L).coerceAtLeast(1L)
    }

    fun formatRemainingArabic(totalSeconds: Long): String {
        if (totalSeconds < 60L) return "خلال أقل من دقيقة"
        val totalMinutes = (totalSeconds + 30L) / 60L
        val days = totalMinutes / (24L * 60L)
        val hours = (totalMinutes % (24L * 60L)) / 60L
        val minutes = totalMinutes % 60L

        val parts = mutableListOf<String>()
        if (days > 0) {
            parts.add(
                when (days) {
                    1L -> "يوم"
                    2L -> "يومين"
                    in 3L..10L -> "$days أيام"
                    else -> "$days يوماً"
                }
            )
        }
        if (hours > 0) {
            parts.add(
                when (hours) {
                    1L -> "ساعة"
                    2L -> "ساعتين"
                    in 3L..10L -> "$hours ساعات"
                    else -> "$hours ساعة"
                }
            )
        }
        if (minutes > 0 && days == 0L) {
            parts.add(
                when (minutes) {
                    1L -> "دقيقة"
                    2L -> "دقيقتين"
                    in 3L..10L -> "$minutes دقائق"
                    else -> "$minutes دقيقة"
                }
            )
        }
        return if (parts.isEmpty()) "خلال أقل من دقيقة" else "بعد ${parts.joinToString(" و ")}"
    }

    fun formatDaysSummaryArabic(daysActive: List<Boolean>): String {
        if (daysActive.size != 7) return "مرة واحدة"
        val count = daysActive.count { it }
        if (count == 0) return "مرة واحدة"
        if (count == 7) return "يومياً"
        // Mon–Fri (1..5)
        if (!daysActive[0] && daysActive[1] && daysActive[2] && daysActive[3] && daysActive[4] && daysActive[5] && !daysActive[6]) {
            return "أيام العمل (ن - ج)"
        }
        // Sun–Thu (0..4)
        if (daysActive[0] && daysActive[1] && daysActive[2] && daysActive[3] && daysActive[4] && !daysActive[5] && !daysActive[6]) {
            return "الأحد - الخميس"
        }
        // Sat & Sun (0, 6)
        if (daysActive[0] && !daysActive[1] && !daysActive[2] && !daysActive[3] && !daysActive[4] && !daysActive[5] && daysActive[6]) {
            return "عطلة نهاية الأسبوع"
        }
        return daysActive.mapIndexedNotNull { idx, active -> if (active) arabicShortDays[idx] else null }.joinToString(" · ")
    }
}

class AlarmConfig(
    val id: Int,
    initialTitleAr: String,
    val titleEn: String,
    initialHour: Int = 7,
    initialMinute: Int = 0,
    initialPattern: Int = 1,
    initialDuration: Int = 20,
    initialIsActive: Boolean = true,
    initialMission: String = "normal",
    initialDays: List<Boolean> = listOf(false, true, true, true, true, true, false), // Mon–Fri default
    initialSnoozeDuration: Int = 5,
    initialSnoozeCount: Int = 3
) {
    var titleAr by mutableStateOf(initialTitleAr)
    var hour by mutableIntStateOf(initialHour)
    var minute by mutableIntStateOf(initialMinute)
    var vibrationPattern by mutableIntStateOf(initialPattern)
    var durationSeconds by mutableIntStateOf(initialDuration)
    var isActive by mutableStateOf(initialIsActive)
    var mission by mutableStateOf(initialMission)
    val daysActive = mutableStateListOf<Boolean>().apply {
        if (initialDays.size == 7) addAll(initialDays)
        else addAll(listOf(false, true, true, true, true, true, false))
    }
    var snoozeDurationMinutes by mutableIntStateOf(initialSnoozeDuration)
    var snoozeCount by mutableIntStateOf(initialSnoozeCount)

    /** Creates an isolated draft copy so cancelling edits never mutates the live list. */
    fun createDraftCopy(): AlarmConfig = AlarmConfig(
        id = id,
        initialTitleAr = titleAr,
        titleEn = titleEn,
        initialHour = hour,
        initialMinute = minute,
        initialPattern = vibrationPattern,
        initialDuration = durationSeconds,
        initialIsActive = isActive,
        initialMission = mission,
        initialDays = daysActive.toList(),
        initialSnoozeDuration = snoozeDurationMinutes,
        initialSnoozeCount = snoozeCount
    )
}
