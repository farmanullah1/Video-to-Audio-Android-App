package com.example.ui.convert

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSheet(
    probes: List<MediaProbe>,
    format: OutputFormat,
    bitrateKbps: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val totalDurationMs = probes.sumOf { it.durationMs ?: 0L }
    val totalSeconds = totalDurationMs / 1000
    val durationFormatted = String.format("%02d:%02d", totalSeconds / 60, totalSeconds % 60)

    val estimatedSizeBytes = if (format == OutputFormat.WAV) {
        totalSeconds * 44100 * 2 * 2 // 16-bit stereo PCM
    } else {
        totalSeconds * (bitrateKbps * 1000 / 8)
    }
    val estimatedMb = String.format("%.1f MB", estimatedSizeBytes / (1024.0 * 1024.0).coerceAtLeast(0.1))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceElevated,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(c.separator)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "Review & Convert", style = StudioType.title, color = c.label)
                    Text(text = "${probes.size} videos selected", style = StudioType.footnote, color = c.labelSecondary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            // Summary Card
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Output Format", style = StudioType.subhead, color = c.labelSecondary)
                        Text(text = format.label, style = StudioType.headline, color = c.accent)
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Total Playtime", style = StudioType.subhead, color = c.labelSecondary)
                        Text(text = durationFormatted, style = StudioType.mono, color = c.label)
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Estimated File Size", style = StudioType.subhead, color = c.labelSecondary)
                        Text(text = "≈ $estimatedMb", style = StudioType.mono, color = c.label)
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Storage Destination", style = StudioType.subhead, color = c.labelSecondary)
                        Text(text = "Audio Vault (On-Device)", style = StudioType.body, color = c.label)
                    }
                }
            }

            // Notice
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Default.Speed, contentDescription = null, tint = c.accent)
                Text(
                    text = "Hardware acceleration enabled. Source videos will not be modified or deleted.",
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
            }

            // Primary Convert Button
            PrimaryButton(
                text = "Convert ${probes.size} Videos Now",
                onClick = {
                    onConfirm()
                    onDismiss()
                }
            )
        }
    }
}
