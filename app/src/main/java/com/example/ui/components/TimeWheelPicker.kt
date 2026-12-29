package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.util.Locale

/**
 * Refined HH : MM time tumbler locked to LTR so digital hours always appear on the left
 * and minutes on the right, with fixed continuous vertical drag via rememberUpdatedState.
 */
@Composable
fun TimeWheelPicker(
    hour: Int,
    minute: Int,
    onTimeChanged: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TimeWheelColumn(
                value = hour,
                rangeLimit = 24,
                label = "الساعة",
                onValueChange = { onTimeChanged(it, minute) },
                modifier = Modifier.weight(1f)
            )

            Text(
                text = ":",
                fontSize = 36.sp,
                fontWeight = FontWeight.Light,
                color = AmberAccent.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )

            TimeWheelColumn(
                value = minute,
                rangeLimit = 60,
                label = "الدقيقة",
                onValueChange = { onTimeChanged(hour, it) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TimeWheelColumn(
    value: Int,
    rangeLimit: Int,
    label: String,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)

    val prevValue = (value - 1 + rangeLimit) % rangeLimit
    val nextValue = (value + 1) % rangeLimit
    var dragAccumulator by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .pointerInput(rangeLimit) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccumulator = 0f },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumulator += dragAmount
                        val stepPx = 38f
                        while (dragAccumulator >= stepPx) {
                            currentOnChange((currentValue - 1 + rangeLimit) % rangeLimit)
                            dragAccumulator -= stepPx
                        }
                        while (dragAccumulator <= -stepPx) {
                            currentOnChange((currentValue + 1) % rangeLimit)
                            dragAccumulator += stepPx
                        }
                    }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = TextTertiary,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        // Previous value
        Box(
            modifier = Modifier
                .width(104.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onValueChange(prevValue) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = String.format(Locale.US, "%02d", prevValue),
                fontSize = 22.sp,
                fontWeight = FontWeight.Light,
                color = TextTertiary.copy(alpha = 0.65f),
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Active value capsule (editable on tap)
        var manualText by remember(value) { mutableStateOf(String.format(Locale.US, "%02d", value)) }
        var isFocused by remember { mutableStateOf(false) }
        val focusManager = LocalFocusManager.current

        Box(
            modifier = Modifier
                .width(116.dp)
                .height(68.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (isFocused) AmberContainer else ObsidianSurfaceElevated)
                .border(
                    width = 1.dp,
                    color = if (isFocused) AmberBorder else ObsidianBorder,
                    shape = RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            BasicTextField(
                value = manualText,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() }.take(2)
                    manualText = filtered
                    val parsed = filtered.toIntOrNull()
                    if (parsed != null && parsed in 0 until rangeLimit) {
                        onValueChange(parsed)
                    }
                },
                textStyle = TextStyle(
                    color = TextPrimary,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    fontFeatureSettings = "tnum"
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { focusManager.clearFocus() }
                ),
                cursorBrush = SolidColor(AmberAccent),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state ->
                        isFocused = state.isFocused
                        if (!state.isFocused) {
                            manualText = String.format(Locale.US, "%02d", value)
                        }
                    }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Next value
        Box(
            modifier = Modifier
                .width(104.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onValueChange(nextValue) },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = String.format(Locale.US, "%02d", nextValue),
                fontSize = 22.sp,
                fontWeight = FontWeight.Light,
                color = TextTertiary.copy(alpha = 0.65f),
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}
