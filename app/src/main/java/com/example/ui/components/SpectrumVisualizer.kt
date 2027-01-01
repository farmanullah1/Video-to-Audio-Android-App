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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.domain.PeakHoldTracker
import com.example.domain.VisualizerStyle
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SpectrumVisualizer(
    isPlaying: Boolean,
    bands: List<Float> = emptyList(),
    styleOverride: VisualizerStyle? = null,
    peakHoldOverride: Boolean? = null,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val custom = LocalStudioCustomization.current
    val style = styleOverride ?: custom.visualizerStyle
    val showPeakHold = peakHoldOverride ?: custom.visualizerPeakHold
    val barCount = custom.clampedSpectrumBarCount
    val sensitivity = custom.clampedSpectrumSensitivity
    val smoothingPref = custom.clampedSpectrumSmoothing
    val smoothedBars = remember(barCount) { FloatArray(barCount) { 0.08f } }
    val peakTracker = remember(barCount) { PeakHoldTracker(barCount) }
    val latestBands by rememberUpdatedState(bands)
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying, reduceMotion, barCount, sensitivity, smoothingPref) {
        if (reduceMotion) {
            for (i in 0 until barCount) {
                smoothedBars[i] = if (!isPlaying) 0.08f else (0.34f * sensitivity).coerceIn(0.08f, 1f)
            }
            peakTracker.reset()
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
                val responsiveness = (1.1f - smoothingPref).coerceIn(0.15f, 0.95f)
                val smoothing = (dtSec * (8.0 + responsiveness * 18.0)).toFloat().coerceIn(0.06f, 0.65f)
                var maxDelta = 0f

                for (i in 0 until barCount) {
                    val target = if (!isPlaying) {
                        0.08f
                    } else if (source.isNotEmpty()) {
                        val mappedIdx = (i * source.size / barCount).coerceIn(0, source.lastIndex)
                        (source[mappedIdx] * sensitivity).coerceIn(0.06f, 1.0f)
                    } else {
                        val normalizedIdx = i / barCount.toFloat()
                        val wave1 = (sin(phase + normalizedIdx * 4.5) + 1.0) * 0.5
                        val wave2 = (sin(phase * 1.5 - normalizedIdx * 3.0) + 1.0) * 0.5
                        (((wave1 * 0.6 + wave2 * 0.4).toFloat() * 0.75f + 0.15f) * sensitivity).coerceIn(0.10f, 1.0f)
                    }
                    val delta = target - smoothedBars[i]
                    smoothedBars[i] += delta * smoothing
                    val absDelta = abs(delta)
                    if (absDelta > maxDelta) maxDelta = absDelta
                }

                peakTracker.update(smoothedBars, dtSec.toFloat())
                settled = !isPlaying && maxDelta < 0.005f
                if (settled) {
                    for (i in 0 until barCount) smoothedBars[i] = 0.08f
                    peakTracker.reset()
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
    val mirrorBrush = remember(c.accent) {
        Brush.verticalGradient(
            colors = listOf(c.accent.copy(alpha = 0.35f), c.accent, c.accent.copy(alpha = 0.35f))
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        @Suppress("UNUSED_EXPRESSION")
        frameTick

        val totalWidth = size.width
        val canvasHeight = size.height
        if (totalWidth <= 0f || canvasHeight <= 0f) return@Canvas
        val barWidth = totalWidth / (barCount * 1.6f)
        val gap = (totalWidth - (barCount * barWidth)) / (barCount - 1).coerceAtLeast(1)
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        fun ampAt(i: Int): Float = if (reduceMotion) {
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

        when (style) {
            VisualizerStyle.BARS -> {
                for (i in 0 until barCount) {
                    val amp = ampAt(i)
                    val barHeight = (canvasHeight * amp).coerceAtLeast(barWidth)
                    val x = i * (barWidth + gap)
                    val y = canvasHeight - barHeight
                    drawRoundRect(
                        brush = gradientBrush,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = radius
                    )
                    if (showPeakHold && !reduceMotion && isPlaying) {
                        val peak = peakTracker.peakAt(i).coerceIn(amp, 1f)
                        val peakY = (canvasHeight - canvasHeight * peak - 3f).coerceIn(1f, canvasHeight - 3f)
                        drawRoundRect(
                            color = c.label.copy(alpha = 0.78f),
                            topLeft = Offset(x, peakY),
                            size = Size(barWidth, 2.5f),
                            cornerRadius = CornerRadius(1.25f, 1.25f)
                        )
                    }
                }
            }
            VisualizerStyle.MIRROR -> {
                val midY = canvasHeight / 2f
                for (i in 0 until barCount) {
                    val amp = ampAt(i)
                    val halfH = (midY * amp * 0.94f).coerceAtLeast(barWidth / 2f)
                    val x = i * (barWidth + gap)
                    drawRoundRect(
                        brush = mirrorBrush,
                        topLeft = Offset(x, midY - halfH),
                        size = Size(barWidth, halfH * 2f),
                        cornerRadius = radius
                    )
                    if (showPeakHold && !reduceMotion && isPlaying) {
                        val peak = peakTracker.peakAt(i).coerceIn(amp, 1f)
                        val pHalf = (midY * peak * 0.94f).coerceAtLeast(2f)
                        drawCircle(
                            color = c.label.copy(alpha = 0.7f),
                            radius = (barWidth * 0.28f).coerceIn(1.2f, 2.6f),
                            center = Offset(x + barWidth / 2f, (midY - pHalf - 2f).coerceAtLeast(2f))
                        )
                    }
                }
            }
            VisualizerStyle.RIBBON -> {
                val linePath = Path()
                val fillPath = Path()
                fillPath.moveTo(0f, canvasHeight)
                for (i in 0 until barCount) {
                    val x = i * (totalWidth / (barCount - 1).coerceAtLeast(1))
                    val y = canvasHeight - (canvasHeight * ampAt(i) * 0.88f).coerceAtLeast(2f)
                    if (i == 0) linePath.moveTo(x, y) else {
                        val prevX = (i - 1) * (totalWidth / (barCount - 1).coerceAtLeast(1))
                        val prevY = canvasHeight - (canvasHeight * ampAt(i - 1) * 0.88f).coerceAtLeast(2f)
                        val cx = (prevX + x) / 2f
                        linePath.cubicTo(cx, prevY, cx, y, x, y)
                        fillPath.cubicTo(cx, prevY, cx, y, x, y)
                    }
                    if (i == 0) fillPath.lineTo(x, y)
                }
                fillPath.lineTo(totalWidth, canvasHeight)
                fillPath.close()
                drawPath(path = fillPath, brush = gradientBrush)
                drawPath(
                    path = linePath,
                    color = c.accent,
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                if (showPeakHold && !reduceMotion && isPlaying) {
                    for (i in 0 until barCount step 2) {
                        val x = i * (totalWidth / (barCount - 1).coerceAtLeast(1))
                        val py = (canvasHeight - canvasHeight * peakTracker.peakAt(i) * 0.88f - 3f).coerceAtLeast(2f)
                        drawCircle(color = c.label.copy(alpha = 0.65f), radius = 1.8f, center = Offset(x, py))
                    }
                }
            }
            VisualizerStyle.DOTS -> {
                val dotRadius = (barWidth * 0.48f).coerceIn(2f, 5f)
                val stepY = (dotRadius * 2.6f).coerceAtLeast(5f)
                val maxRows = ((canvasHeight - dotRadius) / stepY).toInt().coerceAtLeast(1)
                for (i in 0 until barCount) {
                    val amp = ampAt(i)
                    val activeRows = (amp * maxRows).toInt().coerceIn(1, maxRows)
                    val cx = i * (barWidth + gap) + barWidth / 2f
                    for (r in 0 until activeRows) {
                        val cy = canvasHeight - dotRadius - r * stepY
                        val rowAlpha = (0.35f + 0.65f * (r.toFloat() / maxRows.toFloat())).coerceIn(0.3f, 1f)
                        drawCircle(
                            color = c.accent.copy(alpha = rowAlpha),
                            radius = dotRadius,
                            center = Offset(cx, cy)
                        )
                    }
                    if (showPeakHold && !reduceMotion && isPlaying) {
                        val peakRow = (peakTracker.peakAt(i) * maxRows).toInt().coerceIn(activeRows - 1, maxRows - 1)
                        val peakCy = (canvasHeight - dotRadius - peakRow * stepY).coerceAtLeast(dotRadius)
                        drawCircle(
                            color = c.label.copy(alpha = 0.85f),
                            radius = dotRadius * 0.68f,
                            center = Offset(cx, peakCy)
                        )
                    }
                }
            }
            VisualizerStyle.RADIAL -> {
                val centerPt = Offset(totalWidth / 2f, canvasHeight / 2f)
                val innerR = (minOf(totalWidth, canvasHeight) * 0.24f).coerceAtLeast(6f)
                val maxLen = (minOf(totalWidth, canvasHeight) * 0.24f).coerceAtLeast(8f)
                for (i in 0 until barCount) {
                    val angle = (i.toFloat() / barCount) * 2.0 * PI - PI / 2.0
                    val amp = ampAt(i)
                    val len = (amp * maxLen).coerceAtLeast(2.5f)
                    val cosA = cos(angle).toFloat()
                    val sinA = sin(angle).toFloat()
                    drawLine(
                        color = c.accent.copy(alpha = 0.42f + amp * 0.58f),
                        start = Offset(centerPt.x + cosA * innerR, centerPt.y + sinA * innerR),
                        end = Offset(centerPt.x + cosA * (innerR + len), centerPt.y + sinA * (innerR + len)),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round
                    )
                    if (showPeakHold && !reduceMotion && isPlaying) {
                        val peak = peakTracker.peakAt(i).coerceIn(amp, 1f)
                        val pDist = innerR + peak * maxLen + 2.5f
                        drawCircle(
                            color = c.label.copy(alpha = 0.72f),
                            radius = 1.6f,
                            center = Offset(centerPt.x + cosA * pDist, centerPt.y + sinA * pDist)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AnimatedPlayingEqualizerBars(
    isPlaying: Boolean,
    tint: androidx.compose.ui.graphics.Color = Studio.colors.accent,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    var frameTick by remember { mutableLongStateOf(0L) }
    val heights = remember { floatArrayOf(0.45f, 0.85f, 0.6f) }

    LaunchedEffect(isPlaying, reduceMotion) {
        if (!isPlaying) {
            heights[0] = 0.25f
            heights[1] = 0.25f
            heights[2] = 0.25f
            frameTick++
            return@LaunchedEffect
        }
        if (reduceMotion) {
            heights[0] = 0.55f
            heights[1] = 0.90f
            heights[2] = 0.65f
            frameTick++
            return@LaunchedEffect
        }
        var phase = 0.0
        var lastMs = 0L
        while (isActive) {
            withFrameMillis { nowMs ->
                val dt = if (lastMs == 0L) 0.016 else ((nowMs - lastMs).coerceIn(1L, 64L) / 1000.0)
                lastMs = nowMs
                phase = (phase + dt * 7.2) % (Math.PI * 2.0)
                heights[0] = (0.35f + 0.60f * ((sin(phase) + 1.0) * 0.5).toFloat())
                heights[1] = (0.35f + 0.65f * ((sin(phase + 1.9) + 1.0) * 0.5).toFloat())
                heights[2] = (0.35f + 0.58f * ((sin(phase + 3.8) + 1.0) * 0.5).toFloat())
                frameTick = nowMs
            }
        }
    }

    Canvas(
        modifier = modifier
    ) {
        @Suppress("UNUSED_EXPRESSION")
        frameTick

        val totalW = size.width
        val totalH = size.height
        if (totalW <= 0f || totalH <= 0f) return@Canvas
        val barCount = 3
        val barW = (totalW / 5f).coerceAtLeast(2f)
        val gap = ((totalW - barCount * barW) / 2f).coerceAtLeast(1f)
        val radius = CornerRadius(barW / 2f, barW / 2f)

        for (i in 0 until barCount) {
            val h = (totalH * heights[i].coerceIn(0.2f, 1f)).coerceAtLeast(barW)
            val x = i * (barW + gap)
            val y = totalH - h
            drawRoundRect(
                color = tint,
                topLeft = Offset(x, y),
                size = Size(barW, h),
                cornerRadius = radius
            )
        }
    }
}

