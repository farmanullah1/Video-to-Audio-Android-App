package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Studio
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun SpectrumVisualizer(
    isPlaying: Boolean,
    bands: List<Float> = emptyList(),
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val barCount = 28
    val smoothedBars = remember { FloatArray(barCount) { 0.08f } }
    val latestBands by rememberUpdatedState(bands)
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying, reduceMotion) {
        if (reduceMotion) {
            for (i in 0 until barCount) {
                smoothedBars[i] = if (!isPlaying) 0.08f else 0.34f
            }
            frameTick++
            return@LaunchedEffect
        }
        var phase = 0.0
        var lastFrameMs = 0L
        while (isActive) {
            var settled = !isPlaying
            withFrameMillis { nowMs ->
                val dtSec = if (lastFrameMs == 0L) 0.016 else ((nowMs - lastFrameMs).coerceIn(1L, 64L) / 1000.0)
                lastFrameMs = nowMs
                phase = (phase + dtSec * 5.2) % (Math.PI * 2.0)

                val source = latestBands
                val smoothing = (dtSec * 14.0).toFloat().coerceIn(0.12f, 0.45f)
                var maxDelta = 0f

                for (i in 0 until barCount) {
                    val target = if (!isPlaying) {
                        0.08f
                    } else if (source.isNotEmpty()) {
                        val mappedIdx = (i * source.size / barCount).coerceIn(0, source.lastIndex)
                        source[mappedIdx].coerceIn(0.06f, 1.0f)
                    } else {
                        val normalizedIdx = i / barCount.toFloat()
                        val wave1 = (sin(phase + normalizedIdx * 4.5) + 1.0) * 0.5
                        val wave2 = (sin(phase * 1.5 - normalizedIdx * 3.0) + 1.0) * 0.5
                        ((wave1 * 0.6 + wave2 * 0.4).toFloat() * 0.75f + 0.15f).coerceIn(0.12f, 0.95f)
                    }
                    val delta = target - smoothedBars[i]
                    smoothedBars[i] += delta * smoothing
                    val absDelta = abs(delta)
                    if (absDelta > maxDelta) maxDelta = absDelta
                }

                settled = !isPlaying && maxDelta < 0.005f
                if (settled) {
                    for (i in 0 until barCount) smoothedBars[i] = 0.08f
                }
                frameTick = nowMs
            }
            if (settled) break
        }
    }

    val gradientBrush = remember(c.accent) {
        Brush.verticalGradient(
            colors = listOf(c.accent, c.accent.copy(alpha = 0.28f))
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        // Observe frameTick inside draw lambda without triggering recomposition.
        @Suppress("UNUSED_EXPRESSION")
        frameTick

        val totalWidth = size.width
        val canvasHeight = size.height
        if (totalWidth <= 0f || canvasHeight <= 0f) return@Canvas
        val barWidth = totalWidth / (barCount * 1.6f)
        val gap = (totalWidth - (barCount * barWidth)) / (barCount - 1).coerceAtLeast(1)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        for (i in 0 until barCount) {
            val amp = if (reduceMotion) {
                if (!isPlaying) {
                    0.08f
                } else if (bands.isNotEmpty()) {
                    val mappedIdx = (i * bands.size / barCount).coerceIn(0, bands.lastIndex)
                    bands[mappedIdx].coerceIn(0.06f, 1.0f)
                } else {
                    val normalizedIdx = i / barCount.toFloat()
                    (0.24f + 0.36f * abs(sin(normalizedIdx * Math.PI * 2.0)).toFloat()).coerceIn(0.14f, 0.75f)
                }
            } else {
                smoothedBars[i].coerceIn(0.06f, 1.0f)
            }
            val barHeight = (canvasHeight * amp).coerceAtLeast(barWidth)
            val x = i * (barWidth + gap)
            val y = canvasHeight - barHeight

            drawRoundRect(
                brush = gradientBrush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = radius
            )
        }
    }
}
