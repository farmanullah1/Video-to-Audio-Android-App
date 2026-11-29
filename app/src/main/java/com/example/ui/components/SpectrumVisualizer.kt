package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.example.ui.theme.Studio
import kotlin.math.sin

@Composable
fun SpectrumVisualizer(
    isPlaying: Boolean,
    bands: List<Float> = emptyList(),
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val barCount = 28
    val transition = rememberInfiniteTransition(label = "spectrum")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val animatedBands = List(barCount) { idx ->
        val rawTarget = if (!isPlaying) {
            0.08f
        } else if (bands.isNotEmpty()) {
            val mappedIdx = (idx * bands.size / barCount).coerceIn(0, bands.lastIndex)
            bands[mappedIdx].coerceIn(0.06f, 1.0f)
        } else {
            val normalizedIdx = idx / barCount.toFloat()
            val wave1 = (sin((phase + normalizedIdx * 4.5).toDouble()) + 1.0) / 2.0
            val wave2 = (sin((phase * 1.5 - normalizedIdx * 3.0).toDouble()) + 1.0) / 2.0
            ((wave1 * 0.6 + wave2 * 0.4).toFloat() * 0.75f + 0.15f).coerceIn(0.12f, 0.95f)
        }
        val smooth by animateFloatAsState(
            targetValue = rawTarget,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "band_$idx"
        )
        smooth
    }

    val gradientBrush = Brush.verticalGradient(
        colors = listOf(c.accent, c.accent.copy(alpha = 0.35f))
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        val totalWidth = size.width
        val canvasHeight = size.height
        val barWidth = totalWidth / (barCount * 1.6f)
        val gap = (totalWidth - (barCount * barWidth)) / (barCount - 1).coerceAtLeast(1)

        for (i in 0 until barCount) {
            val amp = animatedBands[i]
            val barHeight = canvasHeight * amp
            val x = i * (barWidth + gap)
            val y = canvasHeight - barHeight

            drawRoundRect(
                brush = gradientBrush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
