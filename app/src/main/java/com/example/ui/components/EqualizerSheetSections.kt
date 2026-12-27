package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun EqualizerAbCompareBar(
    isBypassed: Boolean,
    onToggleBypass: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(Studio.pill)
            .background(if (isBypassed) c.warning.copy(alpha = 0.16f) else c.accentSoft)
            .border(
                0.75.dp,
                if (isBypassed) c.warning.copy(alpha = 0.45f) else c.accent.copy(alpha = 0.35f),
                Studio.pill
            )
            .clickable(onClick = onToggleBypass)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("eq_ab_compare_button"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
            contentDescription = null,
            tint = if (isBypassed) c.warning else c.accent,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = if (isBypassed) "A · Original (Bypassed)" else "B · Mastered (Live)",
            style = StudioType.footnote,
            fontWeight = FontWeight.SemiBold,
            color = if (isBypassed) c.warning else c.accent,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "Tap to A/B",
            style = StudioType.mono,
            fontSize = 10.sp,
            color = c.labelSecondary
        )
    }
}

@Composable
internal fun EqualizerTooltipBar() {
    val c = Studio.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Studio EQ & Mastering Tips",
            style = StudioType.caption,
            color = c.labelSecondary,
            modifier = Modifier.weight(1f)
        )
        StudioInfoTooltipButton(topic = StudioTooltipCatalog.Q_FACTOR)
        StudioInfoTooltipButton(topic = StudioTooltipCatalog.FILTER_TYPE)
        StudioInfoTooltipButton(topic = StudioTooltipCatalog.LUFS_TARGET)
    }
}

@Composable
internal fun CalibrationSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    val c = Studio.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = StudioType.caption, color = c.label)
            Text(text = valueText, style = StudioType.mono, fontSize = 11.sp, color = c.accent)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = c.accent,
                activeTrackColor = c.accent,
                inactiveTrackColor = c.separator
            )
        )
    }
}
