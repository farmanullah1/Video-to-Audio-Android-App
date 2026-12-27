package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.StereoVuBallistics
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dual-channel analog-inspired segmented LED Stereo VU Meter with peak-hold ticks.
 * Respects Reduce Motion and pauses its frame loop when playback stops.
 */
@Composable
fun StereoVuMeter(
    isPlaying: Boolean,
    bands: List<Float>,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val ballistics = remember { StereoVuBallistics() }
    val latestBands by rememberUpdatedState(bands)
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying, reduceMotion) {
        if (reduceMotion) {
            ballistics.update(
                bands = latestBands,
                isPlaying = isPlaying,
                dtSec = 0.25f,
                attackRate = 100f,
                releaseRate = 100f
            )
            frameTick++
            return@LaunchedEffect
        }
        var lastMs = 0L
        while (isActive) {
            withFrameMillis { nowMs ->
                val dt = if (lastMs == 0L) 0.016f else ((nowMs - lastMs).coerceIn(1L, 64L) / 1000f)
                lastMs = nowMs
                ballistics.update(latestBands, isPlaying, dt)
                frameTick = nowMs
            }
            if (!isPlaying && ballistics.leftLevel < 0.01f && ballistics.rightLevel < 0.01f &&
                ballistics.leftPeak < 0.01f && ballistics.rightPeak < 0.01f
            ) {
                ballistics.reset()
                frameTick++
                break
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("stereo_vu_meter"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        VuChannelRow(
            channel = "L",
            level = ballistics.leftLevel,
            peak = ballistics.leftPeak,
            frameTick = frameTick,
            safeColor = c.success,
            warnColor = c.warning,
            clipColor = c.danger,
            inactiveColor = c.surfaceHighlight
        )
        VuChannelRow(
            channel = "R",
            level = ballistics.rightLevel,
            peak = ballistics.rightPeak,
            frameTick = frameTick,
            safeColor = c.success,
            warnColor = c.warning,
            clipColor = c.danger,
            inactiveColor = c.surfaceHighlight
        )
    }
}

@Composable
private fun VuChannelRow(
    channel: String,
    level: Float,
    peak: Float,
    frameTick: Long,
    safeColor: Color,
    warnColor: Color,
    clipColor: Color,
    inactiveColor: Color
) {
    val c = Studio.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = channel,
            style = StudioType.mono.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = c.labelSecondary,
            modifier = Modifier.width(12.dp)
        )
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
        ) {
            @Suppress("UNUSED_EXPRESSION")
            frameTick
            val segments = 24
            val gap = 3.dp.toPx()
            val segW = ((size.width - gap * (segments - 1)) / segments).coerceAtLeast(2f)
            val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            val activeCount = (level * segments).roundToInt().coerceIn(0, segments)
            val peakIdx = ((peak * segments).roundToInt() - 1).coerceIn(0, segments - 1)

            for (i in 0 until segments) {
                val frac = (i + 1).toFloat() / segments
                val zoneColor = when {
                    frac > 0.86f -> clipColor
                    frac > 0.65f -> warnColor
                    else -> safeColor
                }
                val isLit = i < activeCount
                val isPeak = peak > 0.05f && i == peakIdx
                val drawColor = when {
                    isLit -> zoneColor
                    isPeak -> zoneColor.copy(alpha = 0.92f)
                    else -> inactiveColor
                }
                drawRoundRect(
                    color = drawColor,
                    topLeft = Offset(i * (segW + gap), 0f),
                    size = Size(segW, size.height),
                    cornerRadius = corner
                )
            }
        }
    }
}

/**
 * Animated circular conversion progress ring with dual-layer morphing liquid-wave interior fill.
 */
@Composable
fun LiquidWaveProgressRing(
    progress: Float?,
    size: Dp = 76.dp,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val targetFraction = (progress ?: 0.38f).coerceIn(0f, 1f)
    val smoothFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 180f),
        label = "wave_ring_progress"
    )
    var phase by remember { mutableLongStateOf(0L) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) return@LaunchedEffect
        while (isActive) {
            withFrameMillis { nowMs ->
                phase = nowMs
            }
        }
    }

    val isDone = progress != null && progress >= 0.999f

    Box(
        modifier = modifier
            .size(size)
            .testTag("liquid_wave_progress_ring"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 5.dp.toPx()
            val ringRadius = (this.size.minDimension - strokePx) / 2f
            val innerRadius = (ringRadius - strokePx * 0.85f).coerceAtLeast(1f)
            val phaseSec = if (reduceMotion) 0f else (phase / 1000f)

            // Inner clipped liquid chamber with dual-layer sine wave morphing
            val innerCircle = Path().apply {
                addOval(
                    androidx.compose.ui.geometry.Rect(
                        left = center.x - innerRadius,
                        top = center.y - innerRadius,
                        right = center.x + innerRadius,
                        bottom = center.y + innerRadius
                    )
                )
            }
            clipPath(innerCircle) {
                drawRect(color = c.surfaceHighlight)
                val fillTopY = (center.y + innerRadius) - (innerRadius * 2f * smoothFraction)
                val waveAmp = if (reduceMotion || isDone) 1.5f else (4.dp.toPx() * (1f - kotlin.math.abs(smoothFraction - 0.5f) * 1.1f)).coerceAtLeast(1.5f)

                // Back wave layer
                val backWave = Path().apply {
                    moveTo(center.x - innerRadius, center.y + innerRadius)
                    val steps = 28
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val x = center.x - innerRadius + innerRadius * 2f * t
                        val y = fillTopY + sin(t * PI.toFloat() * 2f + phaseSec * 2.8f + 1.4f) * waveAmp
                        lineTo(x, y)
                    }
                    lineTo(center.x + innerRadius, center.y + innerRadius)
                    close()
                }
                drawPath(backWave, color = c.accent.copy(alpha = 0.28f))

                // Front wave layer
                val frontWave = Path().apply {
                    moveTo(center.x - innerRadius, center.y + innerRadius)
                    val steps = 28
                    for (i in 0..steps) {
                        val t = i.toFloat() / steps
                        val x = center.x - innerRadius + innerRadius * 2f * t
                        val y = fillTopY + sin(t * PI.toFloat() * 2.4f - phaseSec * 3.4f) * waveAmp
                        lineTo(x, y)
                    }
                    lineTo(center.x + innerRadius, center.y + innerRadius)
                    close()
                }
                drawPath(
                    frontWave,
                    brush = Brush.verticalGradient(
                        listOf(c.accent.copy(alpha = 0.62f), c.accent.copy(alpha = 0.88f))
                    )
                )
            }

            // Outer track & glowing progress sweep arc
            drawCircle(
                color = c.separator.copy(alpha = 0.6f),
                radius = ringRadius,
                center = center,
                style = Stroke(width = strokePx)
            )
            val startAngle = if (progress == null && !reduceMotion) (phaseSec * 140f) % 360f - 90f else -90f
            val sweep = if (progress == null) 115f else (smoothFraction * 360f).coerceAtLeast(8f)
            drawArc(
                brush = Brush.sweepGradient(
                    listOf(c.accent.copy(alpha = 0.65f), c.accent, if (isDone) c.success else c.accent)
                ),
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                size = Size(ringRadius * 2f, ringRadius * 2f),
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        if (isDone) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Conversion complete",
                tint = Studio.onAccent,
                modifier = Modifier.size(26.dp)
            )
        } else {
            Text(
                text = if (progress != null) "${(smoothFraction * 100f).roundToInt()}%" else "…",
                style = StudioType.mono.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = if (smoothFraction > 0.56f) Studio.onAccent else c.label
            )
        }
    }
}
