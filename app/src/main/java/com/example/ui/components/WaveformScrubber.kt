package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.ui.theme.Studio

@Composable
fun WaveformScrubber(
    waveform: List<Float>,
    progress: Float,
    durationMs: Long,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    var lastHapticDetent by remember { mutableFloatStateOf(0f) }

    // Fallback if waveform points are empty: create realistic 48 sample bars
    val points = remember(waveform) {
        if (waveform.isNotEmpty()) waveform else List(48) { i ->
            (kotlin.math.sin(i * 0.4) * 0.4 + 0.5).toFloat().coerceIn(0.15f, 0.9f)
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .pointerInput(points, durationMs) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSeek(fraction)
                }
            }
            .pointerInput(points, durationMs) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    // Haptic detent tick every 5%
                    if (kotlin.math.abs(fraction - lastHapticDetent) > 0.05f) {
                        lastHapticDetent = fraction
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onSeek(fraction)
                }
            }
    ) {
        val count = points.size
        val totalWidth = size.width
        val canvasHeight = size.height
        val barWidth = (totalWidth / count) * 0.65f
        val gap = (totalWidth - (count * barWidth)) / (count - 1).coerceAtLeast(1)

        points.forEachIndexed { i, amp ->
            val barFraction = i / count.toFloat()
            val isPlayed = barFraction <= progress
            val barHeight = (canvasHeight * amp.coerceIn(0.12f, 1f))
            val x = i * (barWidth + gap)
            val y = (canvasHeight - barHeight) / 2f

            drawRoundRect(
                color = if (isPlayed) c.accent else c.labelTertiary.copy(alpha = 0.35f),
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }

        // Scrubber position playhead cursor
        val cursorX = totalWidth * progress
        drawLine(
            color = c.accent,
            start = Offset(cursorX, 0f),
            end = Offset(cursorX, canvasHeight),
            strokeWidth = 2.5f
        )
        drawCircle(
            color = c.accent,
            radius = 5.5f,
            center = Offset(cursorX, 0f)
        )
    }
}
