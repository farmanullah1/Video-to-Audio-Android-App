package com.example.ui.convert

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.OutputFormat
import com.example.engine.EngineRouter
import com.example.ui.components.GroupedCard
import com.example.ui.components.LiquidWaveProgressRing
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioScreenHeader
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
internal fun QueueHeader(
    itemCount: Int,
    formattedTotalDuration: String,
    isConverting: Boolean,
    isLoadingSample: Boolean,
    isProbing: Boolean,
    onPickVideos: () -> Unit,
    onBrowseFiles: () -> Unit,
    onLoadSampleVideo: () -> Unit,
    onOpenRecorder: () -> Unit,
    onClearAll: () -> Unit
) {
    val c = Studio.colors
    var showAddMenu by remember { mutableStateOf(false) }

    StudioScreenHeader(
        title = "Convert Queue",
        subtitle = "$itemCount item${if (itemCount == 1) "" else "s"} • $formattedTotalDuration total",
        actions = {
            if (!isConverting) {
                Box {
                    IconButton(
                        onClick = { showAddMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("queue_add_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Media",
                            tint = c.accent
                        )
                    }
                    DropdownMenu(
                        expanded = showAddMenu,
                        onDismissRequest = { showAddMenu = false },
                        containerColor = c.surfaceElevated
                    ) {
                        DropdownMenuItem(
                            text = { Text("Choose from Gallery", style = StudioType.subhead, color = c.label) },
                            leadingIcon = { Icon(Icons.Default.VideoFile, null, tint = c.accent) },
                            onClick = {
                                showAddMenu = false
                                onPickVideos()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Browse Audio & Video", style = StudioType.subhead, color = c.label) },
                            leadingIcon = { Icon(Icons.Default.FolderOpen, null, tint = c.accent) },
                            onClick = {
                                showAddMenu = false
                                onBrowseFiles()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isLoadingSample) "Creating Sample..." else "Load Sample Clip",
                                    style = StudioType.subhead,
                                    color = c.label
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.PlayCircleOutline, null, tint = c.accent) },
                            enabled = !isLoadingSample && !isProbing,
                            onClick = {
                                showAddMenu = false
                                onLoadSampleVideo()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Record Voice Memo", style = StudioType.subhead, color = c.label) },
                            leadingIcon = { Icon(Icons.Default.Mic, null, tint = c.accent) },
                            onClick = {
                                showAddMenu = false
                                onOpenRecorder()
                            }
                        )
                    }
                }
                IconButton(
                    onClick = onOpenRecorder,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("queue_record_audio_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Record Audio",
                        tint = c.accent
                    )
                }
                IconButton(
                    onClick = onClearAll,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("queue_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Clear Queue",
                        tint = c.labelSecondary
                    )
                }
            }
        }
    )
}

@Composable
internal fun ProbingStatusCard(
    isLoadingSample: Boolean,
    currentStage: String?
) {
    val c = Studio.colors
    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isLoadingSample) "Generating sample video clip..." else currentStage ?: "Analyzing selected videos...",
                style = StudioType.subhead,
                color = c.label
            )
            StudioProgress(fraction = null)
        }
    }
}

@Composable
internal fun QuickFormatSelector(
    selectedFormat: OutputFormat,
    isConverting: Boolean,
    showHeader: Boolean = true,
    isCleanPodcastActive: Boolean = false,
    onApplyCleanPodcastPreset: (() -> Unit)? = null,
    onQuickFormatSelect: (OutputFormat) -> Unit
) {
    val c = Studio.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showHeader) {
            Text(
                text = "QUICK FORMAT & PRESETS",
                style = StudioType.sectionLabel,
                color = c.labelSecondary
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onApplyCleanPodcastPreset != null) {
                item(key = "preset_clean_podcast") {
                    StudioFilterChip(
                        label = "Clean Podcast",
                        selected = isCleanPodcastActive,
                        onClick = { if (!isConverting) onApplyCleanPodcastPreset() },
                        modifier = Modifier.testTag("quick_clean_podcast_preset")
                    )
                }
            }
            items(OutputFormat.entries, key = { it.name }) { fmt ->
                val shortLabel = when (fmt) {
                    OutputFormat.MP3 -> "MP3"
                    OutputFormat.M4A -> "M4A"
                    OutputFormat.WAV -> "WAV"
                    OutputFormat.FLAC -> "FLAC"
                    OutputFormat.OGG -> "OGG"
                    OutputFormat.ORIGINAL -> "Original"
                }
                StudioFilterChip(
                    label = shortLabel,
                    selected = selectedFormat == fmt,
                    onClick = { if (!isConverting) onQuickFormatSelect(fmt) },
                    modifier = Modifier.testTag("quick_format_${fmt.name}")
                )
            }
        }
    }
}

@Composable
internal fun GlobalOptionsSummaryCard(
    globalOptions: GlobalConversionOptions,
    isConverting: Boolean,
    onOpenOptions: () -> Unit
) {
    val c = Studio.colors
    GroupedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isConverting) { onOpenOptions() }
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
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(c.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                val isFallback = remember(globalOptions.format) {
                    EngineRouter.isFallbackToM4a(globalOptions.format)
                }
                Column {
                    Text(
                        text = "Preset: ${globalOptions.preset.label}",
                        style = StudioType.headline,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(globalOptions.format.label)
                            if (isFallback) append(" (M4A fallback)")
                            if (globalOptions.format.hasBitrate) append(" • ${globalOptions.bitrateKbps} kbps")
                            if (globalOptions.sampleRateHz > 0) {
                                val khz = if (globalOptions.sampleRateHz == 22050) "22kHz" else "${globalOptions.sampleRateHz / 1000}kHz"
                                append(" • $khz")
                            }
                            append(" • ${if (globalOptions.channels == 1) "Mono" else "Stereo"}")
                            if (globalOptions.noiseReduction || globalOptions.trimSilence) append(" • DSP")
                        },
                        style = StudioType.footnote,
                        color = c.labelSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = "Options ›",
                style = StudioType.subhead,
                fontWeight = FontWeight.SemiBold,
                color = c.accent,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

@Composable
internal fun ActiveConversionProgressCard(
    currentStage: String?,
    progressFraction: Float?,
    onCancelConversion: () -> Unit
) {
    val c = Studio.colors
    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidWaveProgressRing(
                    progress = progressFraction,
                    size = 72.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = currentStage ?: "Processing audio...",
                        style = StudioType.subhead,
                        fontWeight = FontWeight.SemiBold,
                        color = c.label,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    StudioProgress(fraction = progressFraction)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .clickable { onCancelConversion() }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        style = StudioType.subhead,
                        fontWeight = FontWeight.SemiBold,
                        color = c.danger
                    )
                }
            }
        }
    }
}
