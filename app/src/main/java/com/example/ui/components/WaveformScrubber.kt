package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun WaveformScrubber(
    waveform: List<Float>,
    progress: Float,
    durationMs: Long,
    onSeek: (Float) -> Unit,
    trimStartFraction: Float? = null,
    trimEndFraction: Float? = null,
    loopRangeFractions: Pair<Float, Float>? = null,
    markerFractions: List<Float> = emptyList(),
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    var lastHapticDetent by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress) }

    val rawProgress = if (isDragging) dragFraction else progress
    val activeProgress = if (rawProgress.isNaN()) 0f else rawProgress.coerceIn(0f, 1f)

    val points = remember(waveform) {
        if (waveform.isNotEmpty()) waveform else List(48) { i ->
            (sin(i * 0.42) * 0.36 + 0.52).toFloat().coerceIn(0.16f, 0.92f)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (isDragging && durationMs > 0L) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .glass(Studio.pill, accentTint = c.accent, elevated = true)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = AudioRepository.formatDuration((durationMs * activeProgress).toLong()),
                        style = StudioType.mono,
                        color = c.accent
                    )
                }
            }
        }

        val currentFormatted = AudioRepository.formatDuration((durationMs * activeProgress).toLong())
        val totalFormatted = AudioRepository.formatDuration(durationMs)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Audio waveform scrubber"
                    stateDescription = "$currentFormatted of $totalFormatted"
                }
                .pointerInput(points, durationMs) {
                    detectTapGestures { offset ->
                        if (size.width <= 0) return@detectTapGestures
                        val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSeek(fraction)
                    }
                }
                .pointerInput(points, durationMs) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (size.width > 0) {
                                isDragging = true
                                dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                            }
                        },
                        onDragEnd = {
                            if (isDragging) {
                                isDragging = false
                                onSeek(dragFraction)
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    ) { change, _ ->
                        change.consume()
                        if (size.width <= 0) return@detectDragGestures
                        val fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        dragFraction = fraction
                        if (abs(fraction - lastHapticDetent) > 0.05f) {
                            lastHapticDetent = fraction
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onSeek(fraction)
                    }
                }
        ) {
            val count = points.size.coerceAtLeast(1)
            val totalWidth = size.width
            val canvasHeight = size.height
            if (totalWidth <= 0f || canvasHeight <= 0f) return@Canvas
            val barWidth = (totalWidth / count) * 0.62f
            val gap = (totalWidth - (count * barWidth)) / (count - 1).coerceAtLeast(1)

            // Optional A-B loop range highlight
            if (loopRangeFractions != null) {
                val loopStart = totalWidth * minOf(loopRangeFractions.first, loopRangeFractions.second).coerceIn(0f, 1f)
                val loopEnd = totalWidth * maxOf(loopRangeFractions.first, loopRangeFractions.second).coerceIn(0f, 1f)
                if (loopEnd > loopStart) {
                    drawRoundRect(
                        color = c.accent.copy(alpha = if (c.isDark) 0.22f else 0.14f),
                        topLeft = Offset(loopStart, 2f),
                        size = Size(loopEnd - loopStart, canvasHeight - 4f),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    drawLine(
                        color = c.accent.copy(alpha = 0.7f),
                        start = Offset(loopStart, 2f),
                        end = Offset(loopStart, canvasHeight - 2f),
                        strokeWidth = 2f
                    )
                    drawLine(
                        color = c.accent.copy(alpha = 0.7f),
                        start = Offset(loopEnd, 2f),
                        end = Offset(loopEnd, canvasHeight - 2f),
                        strokeWidth = 2f
                    )
                }
            }

            // Optional trim range highlight backdrop
            if (trimStartFraction != null && trimEndFraction != null) {
                val startX = totalWidth * trimStartFraction.coerceIn(0f, 1f)
                val endX = totalWidth * trimEndFraction.coerceIn(0f, 1f)
                if (endX > startX) {
                    drawRoundRect(
                        color = c.accentSoft,
                        topLeft = Offset(startX, 2f),
                        size = Size(endX - startX, canvasHeight - 4f),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }
            }

            points.forEachIndexed { i, amp ->
                val barFraction = i / count.toFloat()
                val isPlayed = barFraction <= activeProgress
                val inTrimRange = if (trimStartFraction != null && trimEndFraction != null) {
                    barFraction in trimStartFraction..trimEndFraction
                } else {
                    true
                }
                val barHeight = (canvasHeight * 0.86f * amp.coerceIn(0.14f, 1f))
                val x = i * (barWidth + gap)
                val y = (canvasHeight - barHeight) / 2f

                val barColor = when {
                    isPlayed && inTrimRange -> c.accent
                    inTrimRange -> c.labelTertiary.copy(alpha = if (c.isDark) 0.72f else 0.55f)
                    else -> c.labelTertiary.copy(alpha = if (c.isDark) 0.30f else 0.22f)
                }

                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }

            // Optional bookmark / chapter marker ticks
            markerFractions.forEach { markerFrac ->
                val mx = (totalWidth * markerFrac.coerceIn(0f, 1f)).coerceIn(3f, maxOf(3f, totalWidth - 3f))
                drawCircle(
                    color = c.warning,
                    radius = 3.5f,
                    center = Offset(mx, canvasHeight - 5f)
                )
            }

            val safeMaxX = maxOf(4f, totalWidth - 4f)
            val cursorX = (totalWidth * activeProgress).coerceIn(4f, safeMaxX)
            drawLine(
                color = c.accent,
                start = Offset(cursorX, 4f),
                end = Offset(cursorX, canvasHeight - 4f),
                strokeWidth = 3f
            )
            drawCircle(
                color = c.accent,
                radius = if (isDragging) 7.5f else 5.5f,
                center = Offset(cursorX, 6f)
            )
        }
    }
}
