package com.example.ui.convert

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.dsp.LoudnessReport
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import java.util.Locale

/**
 * Dismissible post-conversion loudness and peak summary banner shown on the Convert screen.
 */
@Composable
internal fun ConversionLoudnessBanner(
    title: String,
    report: LoudnessReport,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val readyCount = report.platformReadiness.count { it.ready }
    val statusColor = when {
        report.isClipping -> c.danger
        readyCount > 0 -> c.accent
        else -> c.warning
    }
    val summaryLabel = when {
        report.isClipping -> "Hot peak detected"
        readyCount == report.platformReadiness.size -> "Streaming ready"
        readyCount > 0 -> "Ready for $readyCount/${report.platformReadiness.size} platforms"
        else -> "Below/above target LUFS"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surfaceElevated)
            .border(0.75.dp, statusColor.copy(alpha = 0.40f), RoundedCornerShape(14.dp))
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
            .testTag("conversion_loudness_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Default.GraphicEq,
            contentDescription = "Loudness summary",
            tint = statusColor,
            modifier = Modifier.size(20.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Converted: $title",
                style = StudioType.caption,
                fontWeight = FontWeight.SemiBold,
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = String.format(
                    Locale.US,
                    "%.1f LUFS • %.1f dBFS peak • %s",
                    report.integratedLufs,
                    report.peakDbfs,
                    summaryLabel
                ),
                style = StudioType.mono,
                color = statusColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .size(48.dp)
                .testTag("conversion_loudness_dismiss_btn")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss loudness summary",
                tint = c.labelSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
