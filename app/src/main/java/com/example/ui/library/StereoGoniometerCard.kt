package com.example.ui.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.MonoSafetyState
import com.example.domain.StereoScopeMath
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import java.util.Locale

/**
 * Compact Lissajous Stereo Goniometer / Vectorscope & Mono-Safety badge built atop
 * existing StereoMetrics inside AudioAnalysisCard.
 */
@Composable
internal fun StereoGoniometerPanel(
    waveform: List<Float>,
    balance: Float,
    phaseCorrelation: Float,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val safety = remember(phaseCorrelation) { StereoScopeMath.classifyMonoSafety(phaseCorrelation) }
    val points = remember(waveform, balance, phaseCorrelation) {
        StereoScopeMath.projectPoints(waveform, balance, phaseCorrelation, maxPoints = 88)
    }
    val safetyColor = when (safety) {
        MonoSafetyState.SAFE -> c.success
        MonoSafetyState.WIDE -> c.accent
        MonoSafetyState.PHASE_RISK -> c.danger
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (c.isDark) Color(0xFF0E0D0B) else Color(0xFFF6F2E9))
            .border(0.75.dp, c.glassStroke, RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("stereo_goniometer_panel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "STEREO GONIOMETER",
                style = StudioType.sectionLabel,
                fontSize = 10.sp,
                color = c.labelSecondary
            )
            Box(
                modifier = Modifier
                    .clip(Studio.pill)
                    .background(safetyColor.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
                    .testTag("stereo_mono_safety_badge")
            ) {
                Text(
                    text = "${safety.label} (${String.format(Locale.US, "%+.2f", phaseCorrelation)})",
                    style = StudioType.mono,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = safetyColor
                )
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
        ) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val radius = minOf(cx, cy) * 0.86f

            // Reference concentric rings & M/S crosshairs
            drawCircle(
                color = c.separator.copy(alpha = 0.45f),
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = 1.1f)
            )
            drawCircle(
                color = c.separator.copy(alpha = 0.25f),
                radius = radius * 0.52f,
                center = Offset(cx, cy),
                style = Stroke(width = 0.9f)
            )
            drawLine(
                color = c.separator.copy(alpha = 0.42f),
                start = Offset(cx - radius, cy),
                end = Offset(cx + radius, cy),
                strokeWidth = 1f
            )
            drawLine(
                color = c.separator.copy(alpha = 0.42f),
                start = Offset(cx, cy - radius),
                end = Offset(cx, cy + radius),
                strokeWidth = 1f
            )

            // Lissajous vectorscope dot cloud
            points.forEachIndexed { idx, pt ->
                val alpha = (0.30f + (idx.toFloat() / points.size.toFloat()) * 0.55f).coerceIn(0.25f, 0.9f)
                drawCircle(
                    color = safetyColor.copy(alpha = alpha),
                    radius = 2.6f,
                    center = Offset(cx + pt.x * radius, cy - pt.y * radius)
                )
            }

            // L/R balance arc indicator along top perimeter
            val indicatorX = cx + balance.coerceIn(-1f, 1f) * radius * 0.85f
            drawCircle(
                color = c.accent,
                radius = 4.2f,
                center = Offset(indicatorX, cy - radius - 2f)
            )
        }
    }
}
