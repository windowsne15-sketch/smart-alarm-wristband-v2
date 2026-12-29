package com.example.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AlarmConfig
import com.example.model.VibrationPattern
import com.example.ui.components.HapticPatternIcon
import com.example.ui.components.HapticWaveVisualizer
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * Interactive haptic preview dialog with real phone Vibrator playback,
 * smooth oscilloscope Canvas waveform, and optional direct wristband trigger.
 */
@Composable
fun HapticSimulatorDialog(
    alarm: AlarmConfig,
    isWristbandConnected: Boolean,
    onTestOnWristband: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val pattern = VibrationPattern.fromId(alarm.vibrationPattern)
    val previewDuration = alarm.durationSeconds.coerceAtMost(12)

    var isRunning by remember { mutableStateOf(true) }
    var elapsedSec by remember { mutableIntStateOf(0) }

    val vibrator = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    DisposableEffect(Unit) {
        onDispose { vibrator?.cancel() }
    }

    LaunchedEffect(isRunning, alarm.vibrationPattern) {
        if (!isRunning) {
            vibrator?.cancel()
            return@LaunchedEffect
        }

        elapsedSec = 0
        startPhoneHapticPreview(vibrator, alarm.vibrationPattern)

        while (isRunning && elapsedSec < previewDuration) {
            delay(1_000)
            elapsedSec++
        }
        vibrator?.cancel()
        isRunning = false
    }

    val infiniteTransition = rememberInfiniteTransition(label = "wave_phase")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_anim"
    )

    AlertDialog(
        onDismissRequest = {
            vibrator?.cancel()
            onDismiss()
        },
        containerColor = ObsidianSurface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(AmberContainer)
                        .border(1.dp, AmberBorder, RoundedCornerShape(10.dp))
                        .padding(8.dp)
                ) {
                    HapticPatternIcon(patternId = pattern.id, size = 20.dp, tint = AmberAccent)
                }
                Column {
                    Text(
                        text = "معاينة نمط «${pattern.labelAr}»",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary
                    )
                    Text(
                        text = pattern.subtitleAr,
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(108.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ObsidianBg)
                        .border(1.dp, ObsidianBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    HapticWaveVisualizer(
                        patternId = pattern.id,
                        phase = phase,
                        progress = if (previewDuration > 0) elapsedSec.toFloat() / previewDuration else 0f,
                        isRunning = isRunning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(78.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (isRunning) {
                        "الاهتزاز نشط على الهاتف · $elapsedSec / $previewDuration ث"
                    } else {
                        "انتهت المعاينة"
                    },
                    fontSize = 12.sp,
                    color = if (isRunning) AmberAccent else TextSecondary,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { isRunning = !isRunning },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRunning) ObsidianSurfaceElevated else AmberAccent,
                            contentColor = if (isRunning) TextPrimary else ObsidianBg
                        )
                    ) {
                        Text(
                            text = if (isRunning) "إيقاف" else "إعادة التشغيل",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (isWristbandConnected) {
                        OutlinedButton(
                            onClick = onTestOnWristband,
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AmberBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberAccent)
                        ) {
                            Text(
                                text = "على السوار",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = {
                    vibrator?.cancel()
                    onDismiss()
                }
            ) {
                Text("إغلاق", color = TextSecondary)
            }
        }
    )
}

private fun startPhoneHapticPreview(vibrator: Vibrator?, patternId: Int) {
    if (vibrator == null || !vibrator.hasVibrator()) return
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = when (patternId) {
                1 -> VibrationEffect.createWaveform(
                    longArrayOf(0, 140, 70, 130, 360),
                    intArrayOf(0, 255, 0, 180, 0),
                    0
                )
                2 -> VibrationEffect.createWaveform(
                    longArrayOf(0, 180, 180, 180, 180, 180),
                    intArrayOf(0, 80, 160, 240, 160, 80),
                    0
                )
                3 -> VibrationEffect.createOneShot(12_000, 255)
                4 -> VibrationEffect.createWaveform(
                    longArrayOf(0, 1000, 1000, 1000, 1000, 1000),
                    intArrayOf(0, 60, 110, 160, 210, 255),
                    -1
                )
                else -> VibrationEffect.createOneShot(3_000, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vibrator.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(longArrayOf(0, 200, 150, 200, 400), 0)
        }
    } catch (_: Exception) {
    }
}
