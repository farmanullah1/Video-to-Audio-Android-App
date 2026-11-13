package com.example.ui.convert

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioRepository
import com.example.domain.MediaProbe
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.StudioProgress
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
fun ConvertScreen(
    probes: List<MediaProbe>,
    customSettings: Map<String, ItemCustomSettings>,
    globalOptions: GlobalConversionOptions,
    isConverting: Boolean,
    progressFraction: Float?,
    currentStage: String?,
    onPickVideos: () -> Unit,
    onBrowseFiles: () -> Unit,
    onOpenOptions: () -> Unit,
    onOpenItemEdit: (MediaProbe) -> Unit,
    onRemoveProbe: (MediaProbe) -> Unit,
    onClearAll: () -> Unit,
    onStartConversion: () -> Unit,
    onCancelConversion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors

    if (probes.isEmpty()) {
        EmptyConvertState(
            onPickVideos = onPickVideos,
            onBrowseFiles = onBrowseFiles,
            modifier = modifier
        )
    } else {
        QueueConvertContent(
            probes = probes,
            customSettings = customSettings,
            globalOptions = globalOptions,
            isConverting = isConverting,
            progressFraction = progressFraction,
            currentStage = currentStage,
            onPickVideos = onPickVideos,
            onOpenOptions = onOpenOptions,
            onOpenItemEdit = onOpenItemEdit,
            onRemoveProbe = onRemoveProbe,
            onClearAll = onClearAll,
            onStartConversion = onStartConversion,
            onCancelConversion = onCancelConversion,
            modifier = modifier
        )
    }
}

@Composable
private fun EmptyConvertState(
    onPickVideos: () -> Unit,
    onBrowseFiles: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Studio.screenPadding),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Calm iOS Liquid Glass symbol
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(c.surface)
                    .border(0.7.dp, c.separator, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "◣≋",
                    fontSize = 32.sp,
                    color = c.accent,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Video to Audio Tool",
                    style = StudioType.largeTitle,
                    color = c.label,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Extract studio-quality audio directly on your device.\n100% private, zero uploads.",
                    style = StudioType.subhead,
                    color = c.labelSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            PrimaryButton(
                text = "Choose Videos",
                onClick = onPickVideos,
                modifier = Modifier.testTag("choose_videos_button")
            )

            Row(
                modifier = Modifier
                    .clip(Studio.pill)
                    .clickable { onBrowseFiles() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = c.labelSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Browse file documents",
                    style = StudioType.subhead,
                    color = c.labelSecondary
                )
            }
        }
    }
}

@Composable
private fun QueueConvertContent(
    probes: List<MediaProbe>,
    customSettings: Map<String, ItemCustomSettings>,
    globalOptions: GlobalConversionOptions,
    isConverting: Boolean,
    progressFraction: Float?,
    currentStage: String?,
    onPickVideos: () -> Unit,
    onOpenOptions: () -> Unit,
    onOpenItemEdit: (MediaProbe) -> Unit,
    onRemoveProbe: (MediaProbe) -> Unit,
    onClearAll: () -> Unit,
    onStartConversion: () -> Unit,
    onCancelConversion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val totalDurationMs = probes.sumOf { it.durationMs ?: 0L }
    val formattedTotalDuration = AudioRepository.formatDuration(totalDurationMs)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Studio.screenPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp)
    ) {
        // Queue Header Summary
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "CONVERT QUEUE",
                        style = StudioType.caption,
                        color = c.labelSecondary,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = "${probes.size} videos · $formattedTotalDuration total",
                        style = StudioType.title,
                        color = c.label
                    )
                }

                if (!isConverting) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(onClick = onPickVideos) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = "Add More", tint = c.accent)
                        }
                        IconButton(onClick = onClearAll) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Clear Queue", tint = c.labelTertiary)
                        }
                    }
                }
            }
        }

        // Global Options Row Trigger
        item {
            GroupedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenOptions() }
                    .testTag("global_options_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(c.accent.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Preset: ${globalOptions.preset.label}",
                                style = StudioType.headline,
                                color = c.label
                            )
                            Text(
                                text = "${globalOptions.format.label} • ${if (globalOptions.format.hasBitrate) "${globalOptions.bitrateKbps} kbps" else "Master"} • ${if (globalOptions.channels == 1) "Mono" else "Stereo"}",
                                style = StudioType.footnote,
                                color = c.labelSecondary
                            )
                        }
                    }

                    Text(
                        text = "Edit ›",
                        style = StudioType.subhead,
                        color = c.accent
                    )
                }
            }
        }

        // Conversion Progress Bar if Active
        if (isConverting) {
            item {
                GroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentStage ?: "Processing audio...",
                                style = StudioType.subhead,
                                color = c.label
                            )
                            if (progressFraction != null) {
                                Text(
                                    text = "${(progressFraction * 100).toInt()}%",
                                    style = StudioType.mono,
                                    color = c.accent
                                )
                            }
                        }

                        StudioProgress(fraction = progressFraction)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Text(
                                text = "Cancel",
                                style = StudioType.subhead,
                                color = c.danger,
                                modifier = Modifier
                                    .clickable { onCancelConversion() }
                                    .padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Probe Items
        items(probes, key = { it.uri.toString() }) { probe ->
            val settings = customSettings[probe.uri.toString()]
            val hasAudio = probe.audioTracks.isNotEmpty()
            val durationMs = probe.durationMs ?: 0L

            GroupedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenItemEdit(probe) }
                    .testTag("queue_item_${probe.displayName}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (hasAudio) c.surfaceElevated else c.danger.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (hasAudio) Icons.Default.MusicNote else Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (hasAudio) c.accent else c.danger,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = settings?.title ?: probe.displayName,
                            style = StudioType.body,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = AudioRepository.formatDuration(durationMs),
                                style = StudioType.footnote,
                                color = c.labelSecondary
                            )
                            if (probe.sizeBytes != null) {
                                Text(
                                    text = "• ${AudioRepository.formatFileSize(probe.sizeBytes)}",
                                    style = StudioType.footnote,
                                    color = c.labelSecondary
                                )
                            }
                            if (!hasAudio) {
                                Text(
                                    text = "• No audio track",
                                    style = StudioType.footnote,
                                    color = c.danger,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (settings?.hasCustomSettings == true) {
                                Text(
                                    text = "• Custom Trim/Name",
                                    style = StudioType.footnote,
                                    color = c.accent
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onOpenItemEdit(probe) }) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit Item",
                                tint = c.labelSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (!isConverting) {
                            IconButton(onClick = { onRemoveProbe(probe) }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove",
                                    tint = c.labelTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Big Convert Pill Action
        item {
            Spacer(modifier = Modifier.height(10.dp))
            val validAudioCount = probes.count { it.audioTracks.isNotEmpty() }
            PrimaryButton(
                text = if (isConverting) "Converting..." else "Convert $validAudioCount Videos",
                enabled = !isConverting && validAudioCount > 0,
                onClick = onStartConversion,
                modifier = Modifier.testTag("start_convert_button")
            )
        }
    }
}
