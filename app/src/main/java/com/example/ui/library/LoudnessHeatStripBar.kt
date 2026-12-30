package com.example.ui.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.HeatStripZone
import com.example.domain.LoudnessHeatStripMath
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
fun LoudnessHeatStripBar(
    waveform: List<Float>,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val zones = remember(waveform) { LoudnessHeatStripMath.buildZones(waveform, buckets = 48) }
    val clipCount = remember(zones) { LoudnessHeatStripMath.clipCount(zones) }

    val quietColor = c.separator
    val optimalColor = c.success
    val hotColor = c.warning
    val clipColor = c.danger

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("loudness_heat_strip")
            .semantics {
                contentDescription = if (clipCount > 0) {
                    "Loudness heat strip showing $clipCount peak risk zones"
                } else {
                    "Loudness heat strip balanced with no clipping risk"
                }
            },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
        ) {
            val count = zones.size.coerceAtLeast(1)
            val gap = 1.5.dp.toPx()
            val segW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
            val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            zones.forEachIndexed { idx, zone ->
                val zoneColor = when (zone) {
                    HeatStripZone.QUIET -> quietColor
                    HeatStripZone.OPTIMAL -> optimalColor
                    HeatStripZone.HOT -> hotColor
                    HeatStripZone.CLIP_RISK -> clipColor
                }
                drawRoundRect(
                    color = zoneColor,
                    topLeft = Offset(idx * (segW + gap), 0f),
                    size = Size(segW, size.height),
                    cornerRadius = radius
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Dynamics Map",
                style = StudioType.mono,
                color = c.labelTertiary
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (clipCount > 0) {
                    clipColor.copy(alpha = 0.14f)
                } else {
                    optimalColor.copy(alpha = 0.14f)
                }
            ) {
                Text(
                    text = if (clipCount > 0) "$clipCount peak risk" else "Balanced",
                    style = StudioType.mono,
                    fontWeight = FontWeight.SemiBold,
                    color = if (clipCount > 0) clipColor else optimalColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
        }
    }
}
