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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.ui.ErrorBannerState
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioScreenHeader
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@Composable
fun ConvertScreen(
    probes: List<MediaProbe>,
    customSettings: Map<String, ItemCustomSettings>,
    conversionErrors: Map<String, String>,
    globalOptions: GlobalConversionOptions,
    isProbing: Boolean,
    isLoadingSample: Boolean,
    isConverting: Boolean,
    progressFraction: Float?,
    currentStage: String?,
    errorBanner: ErrorBannerState?,
    bottomClearance: Dp,
    onPickVideos: () -> Unit,
    onBrowseFiles: () -> Unit,
    onLoadSampleVideo: () -> Unit,
    onQuickFormatSelect: (OutputFormat) -> Unit,
    onOpenOptions: () -> Unit,
    onOpenItemEdit: (MediaProbe) -> Unit,
    onRemoveProbe: (MediaProbe) -> Unit,
    onRemoveInvalid: () -> Unit,
    onClearAll: () -> Unit,
    onStartConversion: () -> Unit,
    onRetryFailed: () -> Unit,
    onCancelConversion: () -> Unit,
    onDismissErrorBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (probes.isEmpty()) {
        EmptyConvertState(
            isProbing = isProbing,
            isLoadingSample = isLoadingSample,
            errorBanner = errorBanner,
            bottomClearance = bottomClearance,
            onPickVideos = onPickVideos,
            onBrowseFiles = onBrowseFiles,
            onLoadSampleVideo = onLoadSampleVideo,
            onDismissErrorBanner = onDismissErrorBanner,
            modifier = modifier
        )
    } else {
        QueueConvertContent(
            probes = probes,
            customSettings = customSettings,
            conversionErrors = conversionErrors,
            globalOptions = globalOptions,
            isProbing = isProbing,
            isLoadingSample = isLoadingSample,
            isConverting = isConverting,
            progressFraction = progressFraction,
            currentStage = currentStage,
            errorBanner = errorBanner,
            bottomClearance = bottomClearance,
            onPickVideos = onPickVideos,
            onBrowseFiles = onBrowseFiles,
            onLoadSampleVideo = onLoadSampleVideo,
            onQuickFormatSelect = onQuickFormatSelect,
            onOpenOptions = onOpenOptions,
            onOpenItemEdit = onOpenItemEdit,
            onRemoveProbe = onRemoveProbe,
            onRemoveInvalid = onRemoveInvalid,
            onClearAll = onClearAll,
            onStartConversion = onStartConversion,
            onRetryFailed = onRetryFailed,
            onCancelConversion = onCancelConversion,
            onDismissErrorBanner = onDismissErrorBanner,
            modifier = modifier
        )
    }
}

@Composable
private fun EmptyConvertState(
    isProbing: Boolean,
    isLoadingSample: Boolean,
    errorBanner: ErrorBannerState?,
    bottomClearance: Dp,
    onPickVideos: () -> Unit,
    onBrowseFiles: () -> Unit,
    onLoadSampleVideo: () -> Unit,
    onDismissErrorBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Studio.screenPadding)
            .padding(bottom = bottomClearance + 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        StudioScreenHeader(
            title = "Studio",
            subtitle = "On-device video to audio extraction"
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (errorBanner != null) {
                StudioErrorBanner(
                    title = errorBanner.title,
                    message = errorBanner.message,
                    detail = errorBanner.detail,
                    onDismiss = onDismissErrorBanner
                )
            }

            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(c.accentSoft)
                    .border(0.75.dp, c.accent.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isProbing || isLoadingSample) {
                    CircularProgressIndicator(
                        color = c.accent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(32.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Extract Studio Audio",
                    style = StudioType.title,
                    color = c.label,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Pick videos from your gallery or documents to extract, trim, and normalize audio offline.",
                    style = StudioType.subhead,
                    color = c.labelSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            PrimaryButton(
                text = if (isProbing) "Analyzing Videos..." else "Choose Videos",
                icon = Icons.Default.VideoFile,
                enabled = !isProbing && !isLoadingSample,
                onClick = onPickVideos,
                modifier = Modifier.testTag("choose_videos_button")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryButton(
                    text = "Documents",
                    icon = Icons.Default.FolderOpen,
                    enabled = !isProbing && !isLoadingSample,
                    onClick = onBrowseFiles,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("browse_documents_button")
                )

                SecondaryButton(
                    text = if (isLoadingSample) "Creating..." else "Sample Clip",
                    icon = Icons.Default.PlayCircleOutline,
                    enabled = !isProbing && !isLoadingSample,
                    onClick = onLoadSampleVideo,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("load_sample_button")
                )
            }
        }

        // Minimalist format capabilities strip
        GroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "SUPPORTED OUTPUTS",
                    style = StudioType.sectionLabel,
                    color = c.labelSecondary
                )
                Text(
                    text = "MP3 • M4A (AAC) • WAV (16-bit PCM) • Original Stream Copy • FLAC • OGG",
                    style = StudioType.footnote,
                    color = c.label
                )
            }
        }
    }
}

@Composable
private fun QueueConvertContent(
    probes: List<MediaProbe>,
    customSettings: Map<String, ItemCustomSettings>,
    conversionErrors: Map<String, String>,
    globalOptions: GlobalConversionOptions,
    isProbing: Boolean,
    isLoadingSample: Boolean,
    isConverting: Boolean,
    progressFraction: Float?,
    currentStage: String?,
    errorBanner: ErrorBannerState?,
    bottomClearance: Dp,
    onPickVideos: () -> Unit,
    onBrowseFiles: () -> Unit,
    onLoadSampleVideo: () -> Unit,
    onQuickFormatSelect: (OutputFormat) -> Unit,
    onOpenOptions: () -> Unit,
    onOpenItemEdit: (MediaProbe) -> Unit,
    onRemoveProbe: (MediaProbe) -> Unit,
    onRemoveInvalid: () -> Unit,
    onClearAll: () -> Unit,
    onStartConversion: () -> Unit,
    onRetryFailed: () -> Unit,
    onCancelConversion: () -> Unit,
    onDismissErrorBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val totalDurationMs = probes.sumOf { it.durationMs ?: 0L }
    val formattedTotalDuration = AudioRepository.formatDuration(totalDurationMs)
    val failedCount = probes.count { it.uri.toString() in conversionErrors }
    val convertibleCount = probes.count { it.isConvertible }
    val invalidCount = probes.size - convertibleCount
    var showAddMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Studio.screenPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = bottomClearance + 20.dp)
    ) {
        item {
            StudioScreenHeader(
                title = "Convert Queue",
                subtitle = "${probes.size} video${if (probes.size == 1) "" else "s"} • $formattedTotalDuration total",
                actions = {
                    if (!isConverting) {
                        Box {
                            IconButton(
                                onClick = { showAddMenu = true },
                                modifier = Modifier.testTag("queue_add_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Add Videos",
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
                                    text = { Text("Browse Documents", style = StudioType.subhead, color = c.label) },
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
                            }
                        }
                        IconButton(
                            onClick = onClearAll,
                            modifier = Modifier.testTag("queue_clear_button")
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

        if (isProbing || isLoadingSample) {
            item {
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
        }

        if (errorBanner != null) {
            item {
                StudioErrorBanner(
                    title = errorBanner.title,
                    message = errorBanner.message,
                    detail = errorBanner.detail,
                    onRetry = if (errorBanner.canRetry && failedCount > 0 && !isConverting) onRetryFailed else null,
                    retryLabel = "Retry Failed ($failedCount)",
                    onDismiss = onDismissErrorBanner
                )
            }
        }

        // Quick Format Pills directly above queue
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "QUICK FORMAT",
                    style = StudioType.sectionLabel,
                    color = c.labelSecondary
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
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
                            selected = globalOptions.format == fmt,
                            onClick = { if (!isConverting) onQuickFormatSelect(fmt) },
                            modifier = Modifier.testTag("quick_format_${fmt.name}")
                        )
                    }
                }
            }
        }

        // Global Options Summary Card
        item {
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
                        Column {
                            Text(
                                text = "Preset: ${globalOptions.preset.label}",
                                style = StudioType.headline,
                                color = c.label
                            )
                            Text(
                                text = buildString {
                                    append(globalOptions.format.label)
                                    if (globalOptions.format.hasBitrate) append(" • ${globalOptions.bitrateKbps} kbps")
                                    append(" • ${if (globalOptions.channels == 1) "Mono" else "Stereo"}")
                                },
                                style = StudioType.footnote,
                                color = c.labelSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = "Options ›",
                        style = StudioType.subhead,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accent
                    )
                }
            }
        }

        // Active Conversion Progress Card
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
                                color = c.label,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (progressFraction != null) {
                                Spacer(modifier = Modifier.width(8.dp))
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
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(Studio.pill)
                                    .clickable { onCancelConversion() }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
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
        }

        // Queue Items
        items(probes, key = { it.uri.toString() }) { probe ->
            val key = probe.uri.toString()
            val settings = customSettings[key]
            val itemError = conversionErrors[key] ?: probe.probeError
            val hasError = itemError != null
            val durationMs = probe.durationMs ?: 0L

            GroupedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isConverting) { onOpenItemEdit(probe) }
                    .testTag("queue_item_${probe.displayName}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (!hasError) c.accentSoft
                                    else c.danger.copy(alpha = 0.14f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (!hasError) Icons.Default.MusicNote else Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = if (!hasError) c.accent else c.danger,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = settings?.title ?: probe.displayName,
                                style = StudioType.headline,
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
                                    style = StudioType.mono,
                                    color = c.labelSecondary
                                )
                                if (probe.sizeBytes != null) {
                                    Text(
                                        text = "• ${AudioRepository.formatFileSize(probe.sizeBytes)}",
                                        style = StudioType.mono,
                                        color = c.labelSecondary
                                    )
                                }
                                if (settings?.hasCustomSettings == true) {
                                    Text(
                                        text = "• Custom",
                                        style = StudioType.caption,
                                        color = c.accent
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onOpenItemEdit(probe) },
                                enabled = !isConverting
                            ) {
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
                                        contentDescription = "Remove Item",
                                        tint = c.labelTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (itemError != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.danger.copy(alpha = if (c.isDark) 0.14f else 0.08f))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = itemError,
                                style = StudioType.caption,
                                color = c.danger
                            )
                        }
                    }
                }
            }
        }

        // Primary Actions
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (invalidCount > 0 && !isConverting) {
                    SecondaryButton(
                        text = "Remove Unconvertible ($invalidCount)",
                        icon = Icons.Default.DeleteOutline,
                        danger = true,
                        onClick = onRemoveInvalid,
                        modifier = Modifier.testTag("remove_invalid_button")
                    )
                }

                if (failedCount > 0 && !isConverting) {
                    SecondaryButton(
                        text = "Retry Failed ($failedCount)",
                        icon = Icons.Default.Refresh,
                        onClick = onRetryFailed,
                        modifier = Modifier.testTag("retry_failed_button")
                    )
                }

                PrimaryButton(
                    text = if (isConverting) {
                        "Converting..."
                    } else {
                        "Convert $convertibleCount Video${if (convertibleCount == 1) "" else "s"}"
                    },
                    enabled = !isConverting && convertibleCount > 0,
                    onClick = onStartConversion,
                    modifier = Modifier.testTag("start_convert_button")
                )
            }
        }
    }
}
