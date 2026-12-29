package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.sin

/**
 * Minimalist vector wristband icon (replaces emoji ⌚).
 */
@Composable
fun WristbandVectorIcon(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = AmberAccent
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // Top & bottom strap stubs
        drawLine(tint.copy(alpha = 0.7f), Offset(w * 0.36f, h * 0.08f), Offset(w * 0.64f, h * 0.08f), stroke.width, StrokeCap.Round)
        drawLine(tint.copy(alpha = 0.7f), Offset(w * 0.36f, h * 0.92f), Offset(w * 0.64f, h * 0.92f), stroke.width, StrokeCap.Round)

        // Sleek capsule body
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.24f, h * 0.20f),
            size = Size(w * 0.52f, h * 0.60f),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
            style = stroke
        )

        // Subtle pulse indicator inside capsule
        val path = Path().apply {
            moveTo(w * 0.34f, h * 0.50f)
            lineTo(w * 0.43f, h * 0.50f)
            lineTo(w * 0.48f, h * 0.38f)
            lineTo(w * 0.53f, h * 0.61f)
            lineTo(w * 0.58f, h * 0.50f)
            lineTo(w * 0.66f, h * 0.50f)
        }
        drawPath(path, color = tint, style = Stroke(width = w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/**
 * Clean Bluetooth vector glyph (replaces ⛢).
 */
@Composable
fun BluetoothVectorIcon(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = AmberAccent
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.28f, h * 0.30f)
            lineTo(w * 0.72f, h * 0.70f)
            lineTo(w * 0.50f, h * 0.90f)
            lineTo(w * 0.50f, h * 0.10f)
            lineTo(w * 0.72f, h * 0.30f)
            lineTo(w * 0.28f, h * 0.70f)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Clean vector icons for each of the 4 haptic patterns (replaces 💓 🌊 ⚡ 📈).
 */
@Composable
fun HapticPatternIcon(
    patternId: Int,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = AmberAccent
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.09f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (patternId) {
            1 -> { // Heartbeat double pulse
                val path = Path().apply {
                    moveTo(w * 0.08f, h * 0.58f)
                    lineTo(w * 0.26f, h * 0.58f)
                    lineTo(w * 0.36f, h * 0.22f)
                    lineTo(w * 0.48f, h * 0.78f)
                    lineTo(w * 0.60f, h * 0.38f)
                    lineTo(w * 0.70f, h * 0.58f)
                    lineTo(w * 0.92f, h * 0.58f)
                }
                drawPath(path, tint, style = stroke)
            }
            2 -> { // Smooth sine wave
                val path = Path()
                val steps = 24
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val x = w * (0.08f + 0.84f * t)
                    val y = h * (0.50f - 0.28f * sin(t * 2f * PI.toFloat()))
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, tint, style = stroke)
            }
            3 -> { // Continuous steady bars
                val barX = listOf(0.18f, 0.39f, 0.61f, 0.82f)
                barX.forEach { rx ->
                    drawLine(tint, Offset(w * rx, h * 0.26f), Offset(w * rx, h * 0.74f), sw * 1.1f, StrokeCap.Round)
                }
            }
            4 -> { // Progressive crescendo bars
                val bars = listOf(0.18f to 0.22f, 0.39f to 0.38f, 0.61f to 0.54f, 0.82f to 0.72f)
                bars.forEach { (rx, heightRatio) ->
                    val top = h * (0.82f - heightRatio)
                    drawLine(tint, Offset(w * rx, top), Offset(w * rx, h * 0.82f), sw * 1.1f, StrokeCap.Round)
                }
            }
        }
    }
}

/**
 * Crescent moon icon for Snooze (replaces 💤).
 */
@Composable
fun MoonVectorIcon(
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = AmberAccent
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.62f, h * 0.16f)
            cubicTo(w * 0.32f, h * 0.20f, w * 0.18f, h * 0.54f, w * 0.38f, h * 0.76f)
            cubicTo(w * 0.54f, h * 0.92f, w * 0.80f, h * 0.84f, w * 0.86f, h * 0.66f)
            cubicTo(w * 0.64f, h * 0.70f, w * 0.46f, h * 0.52f, w * 0.52f, h * 0.30f)
            cubicTo(w * 0.54f, h * 0.24f, w * 0.57f, h * 0.19f, w * 0.62f, h * 0.16f)
            close()
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

/**
 * Real-time oscilloscope waveform visualizer for haptic preview.
 */
@Composable
fun HapticWaveVisualizer(
    patternId: Int,
    phase: Float,
    progress: Float,
    isRunning: Boolean,
    modifier: Modifier = Modifier,
    activeColor: Color = AmberAccent,
    idleColor: Color = TextSecondary.copy(alpha = 0.25f)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        // Subtle baseline
        drawLine(
            color = idleColor.copy(alpha = 0.35f),
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1.dp.toPx()
        )

        val barCount = 32
        val step = w / barCount
        val barWidth = step * 0.48f

        for (i in 0 until barCount) {
            val normX = i.toFloat() / (barCount - 1).coerceAtLeast(1)
            val envelope = sin(normX * PI.toFloat()).coerceAtLeast(0.15f)
            val amp = if (!isRunning) {
                0.08f
            } else {
                when (patternId) {
                    1 -> { // Double heartbeat thump
                        val p = ((normX * 2.2f - phase * 2.2f) % 1f + 1f) % 1f
                        when {
                            p < 0.16f -> 0.92f
                            p in 0.24f..0.38f -> 0.62f
                            else -> 0.10f
                        }
                    }
                    2 -> { // Smooth breathing sine wave
                        val s = (sin((normX * 3.0f - phase * 2.0f) * PI.toFloat()) + 1f) * 0.5f
                        0.15f + s * 0.78f
                    }
                    3 -> { // High steady continuous buzz
                        val jitter = 0.78f + 0.18f * sin((i * 1.7f + phase * 18f))
                        jitter
                    }
                    4 -> { // Progressive crescendo
                        val scale = (0.20f + 0.80f * progress.coerceIn(0f, 1f))
                        val pulse = 0.65f + 0.35f * sin((normX * 2.5f - phase * 3.0f) * PI.toFloat())
                        (scale * pulse).coerceIn(0.12f, 0.98f)
                    }
                    else -> 0.4f
                }
            }

            val barHalfH = (h * 0.44f) * amp * envelope
            val x = i * step + step / 2f
            val color = if (isRunning) {
                activeColor.copy(alpha = (0.35f + 0.65f * amp).coerceIn(0.3f, 1f))
            } else {
                idleColor
            }

            drawLine(
                color = color,
                start = Offset(x, midY - barHalfH),
                end = Offset(x, midY + barHalfH),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
