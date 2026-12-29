package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AlarmConfig
import com.example.model.AlarmScheduleCalculator
import com.example.model.VibrationPattern
import com.example.ui.components.HapticPatternIcon
import com.example.ui.components.MoonVectorIcon
import com.example.ui.components.TimeWheelPicker
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun AlarmEditScreen(
    draftAlarm: AlarmConfig,
    isWristbandConnected: Boolean,
    onTestPatternOnWristband: (Int) -> Unit,
    onSave: (AlarmConfig) -> Unit,
    onDelete: (AlarmConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = ObsidianSurface,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = "حذف المنبه",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )
            },
            text = {
                Text(
                    text = "هل تريد حذف «${draftAlarm.titleAr}» وإزالته من السوار؟",
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(draftAlarm)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonAlert,
                        contentColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("حذف", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("إلغاء", color = TextSecondary)
                }
            }
        )
    }

    val remainingSeconds = AlarmScheduleCalculator.computeSecondsUntilNext(
        hour = draftAlarm.hour,
        minute = draftAlarm.minute,
        daysActive = draftAlarm.daysActive
    )

    Scaffold(
        containerColor = ObsidianBg,
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBg)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Button(
                    onClick = { onSave(draftAlarm) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberAccent,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text(
                        text = if (isWristbandConnected) "حفظ ومزامنة مع السوار" else "حفظ المنبه",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "إلغاء",
                        tint = TextSecondary
                    )
                }

                Text(
                    text = if (draftAlarm.id == 0) "منبه جديد" else "تعديل المنبه",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary
                )

                if (draftAlarm.id != 0) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "حذف",
                            tint = CrimsonAlert
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(48.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Time wheel picker
            TimeWheelPicker(
                hour = draftAlarm.hour,
                minute = draftAlarm.minute,
                onTimeChanged = { h, m ->
                    draftAlarm.hour = h
                    draftAlarm.minute = m
                }
            )

            // Live weekday-aware remaining pill
            Box(
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 20.dp)
                    .clip(RoundedCornerShape(50))
                    .background(AmberContainer)
                    .border(1.dp, AmberBorder, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "يرن ${AlarmScheduleCalculator.formatRemainingArabic(remainingSeconds)}",
                    fontSize = 12.sp,
                    color = AmberAccent,
                    fontWeight = FontWeight.Medium
                )
            }

            // Title input card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "التسمية",
                    fontSize = 11.sp,
                    color = TextTertiary,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(6.dp))
                BasicTextField(
                    value = draftAlarm.titleAr,
                    onValueChange = { draftAlarm.titleAr = it },
                    textStyle = TextStyle(
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(AmberAccent),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Weekday selector card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "التكرار الأسبوعي",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )
                    Text(
                        text = AlarmScheduleCalculator.formatDaysSummaryArabic(draftAlarm.daysActive),
                        fontSize = 11.sp,
                        color = AmberAccent
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AlarmScheduleCalculator.arabicShortDays.forEachIndexed { idx, label ->
                        val active = draftAlarm.daysActive[idx]
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (active) AmberAccent else ObsidianSurfaceElevated)
                                .border(
                                    width = 1.dp,
                                    color = if (active) AmberAccent else ObsidianBorder,
                                    shape = CircleShape
                                )
                                .clickable { draftAlarm.daysActive[idx] = !active },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) ObsidianBg else TextSecondary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Haptic pattern & duration card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "نمط الاهتزاز",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )

                    if (isWristbandConnected) {
                        OutlinedButton(
                            onClick = { onTestPatternOnWristband(draftAlarm.vibrationPattern) },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, AmberBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberAccent),
                            modifier = Modifier.height(30.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                        ) {
                            Text("تجربة على السوار", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VibrationPattern.entries.forEach { pat ->
                        val selected = draftAlarm.vibrationPattern == pat.id
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) AmberContainer else ObsidianSurfaceElevated)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) AmberBorder else ObsidianBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { draftAlarm.vibrationPattern = pat.id }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HapticPatternIcon(
                                patternId = pat.id,
                                size = 20.dp,
                                tint = if (selected) AmberAccent else TextSecondary
                            )
                            Text(
                                text = pat.labelAr,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) AmberAccent else TextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "مدة دورة الاهتزاز", fontSize = 12.sp, color = TextSecondary)
                    Text(
                        text = "${draftAlarm.durationSeconds} ثانية",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AmberAccent
                    )
                }

                Slider(
                    value = draftAlarm.durationSeconds.toFloat(),
                    onValueChange = { draftAlarm.durationSeconds = (it.toInt() / 5) * 5 },
                    valueRange = 5f..120f,
                    steps = 22,
                    colors = SliderDefaults.colors(
                        activeTrackColor = AmberAccent,
                        inactiveTrackColor = ObsidianSurfaceHigh,
                        thumbColor = AmberAccent
                    )
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Snooze card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MoonVectorIcon(size = 18.dp, tint = AmberAccent)
                        Text(
                            text = "الغفوة التلقائية",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        )
                    }

                    Switch(
                        checked = draftAlarm.snoozeCount > 0,
                        onCheckedChange = { enabled ->
                            draftAlarm.snoozeCount = if (enabled) 3 else 0
                            if (enabled && draftAlarm.snoozeDurationMinutes <= 0) {
                                draftAlarm.snoozeDurationMinutes = 5
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = AmberAccent,
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = ObsidianSurfaceHigh,
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                }

                if (draftAlarm.snoozeCount > 0) {
                    Spacer(modifier = Modifier.height(14.dp))

                    Text(text = "الفاصل الزمني", fontSize = 12.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1, 3, 5, 10, 15).forEach { mins ->
                            val selected = draftAlarm.snoozeDurationMinutes == mins
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) AmberContainer else ObsidianSurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (selected) AmberBorder else ObsidianBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { draftAlarm.snoozeDurationMinutes = mins }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$mins د",
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) AmberAccent else TextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(text = "عدد مرات الغفوة", fontSize = 12.sp, color = TextSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1 to "1", 2 to "2", 3 to "3", 5 to "5", 999 to "مفتوح").forEach { (cnt, lbl) ->
                            val selected = draftAlarm.snoozeCount == cnt
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) AmberContainer else ObsidianSurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (selected) AmberBorder else ObsidianBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { draftAlarm.snoozeCount = cnt }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lbl,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) AmberAccent else TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
