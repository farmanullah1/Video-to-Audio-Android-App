package com.example.ui.convert

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AudioRepository
import com.example.domain.ConversionEstimator
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.engine.EngineRouter
import com.example.ui.ErrorBannerState
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioScreenHeader
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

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
    onMergeQueue: () -> Unit = {},
    onOpenRecorder: () -> Unit = {},
    onOpenVoiceoverDuck: () -> Unit = {},
    onboardingDismissed: Boolean = true,
    onDismissOnboarding: () -> Unit = {},
    isWideLayout: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (probes.isEmpty()) {
        EmptyConvertState(
            selectedFormat = globalOptions.format,
            isProbing = isProbing,
            isLoadingSample = isLoadingSample,
            errorBanner = errorBanner,
            bottomClearance = bottomClearance,
            onboardingDismissed = onboardingDismissed,
            onDismissOnboarding = onDismissOnboarding,
            onQuickFormatSelect = onQuickFormatSelect,
            onOpenOptions = onOpenOptions,
            onPickVideos = onPickVideos,
            onBrowseFiles = onBrowseFiles,
            onLoadSampleVideo = onLoadSampleVideo,
            onOpenRecorder = onOpenRecorder,
            onOpenVoiceoverDuck = onOpenVoiceoverDuck,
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
            isWideLayout = isWideLayout,
            onPickVideos = onPickVideos,
            onBrowseFiles = onBrowseFiles,
            onLoadSampleVideo = onLoadSampleVideo,
            onOpenRecorder = onOpenRecorder,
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
            onMergeQueue = onMergeQueue,
            modifier = modifier
        )
    }
}

@Composable
private fun EmptyConvertState(
    selectedFormat: OutputFormat,
    isProbing: Boolean,
    isLoadingSample: Boolean,
    errorBanner: ErrorBannerState?,
    bottomClearance: Dp,
    onboardingDismissed: Boolean,
    onDismissOnboarding: () -> Unit,
    onQuickFormatSelect: (OutputFormat) -> Unit,
    onOpenOptions: () -> Unit,
    onPickVideos: () -> Unit,
    onBrowseFiles: () -> Unit,
    onLoadSampleVideo: () -> Unit,
    onOpenRecorder: () -> Unit,
    onOpenVoiceoverDuck: () -> Unit,
    onDismissErrorBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val compactHeight = maxHeight < 560.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = bottomClearance + 20.dp),
            verticalArrangement = Arrangement.spacedBy(if (compactHeight) 12.dp else 16.dp)
        ) {
            StudioScreenHeader(
                title = "Studio",
                subtitle = "On-device video to audio extraction",
                actions = {
                    IconButton(
                        onClick = onOpenOptions,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("header_conversion_options_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Default Conversion Options",
                            tint = c.labelSecondary
                        )
                    }
                    IconButton(
                        onClick = onOpenRecorder,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("header_record_audio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Record Audio",
                            tint = c.accent
                        )
                    }
                }
            )

            if (errorBanner != null) {
                StudioErrorBanner(
                    title = errorBanner.title,
                    message = errorBanner.message,
                    detail = errorBanner.detail,
                    onDismiss = onDismissErrorBanner
                )
            }

            // Hero Glass Showcase with custom studio wave artwork
            GroupedCard(
                accentTint = c.accent,
                elevated = true
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (compactHeight) 108.dp else 148.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_studio_wave),
                            contentDescription = "Studio audio extraction wave showcase",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            c.surfaceElevated.copy(alpha = if (c.isDark) 0.85f else 0.72f)
                                        )
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .clip(Studio.pill)
                                .background(c.accent.copy(alpha = 0.92f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isProbing || isLoadingSample) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(12.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = when {
                                        isLoadingSample -> "CREATING SAMPLE..."
                                        isProbing -> "ANALYZING MEDIA..."
                                        else -> "LOSSLESS STUDIO ENGINE"
                                    },
                                    style = StudioType.sectionLabel,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Extract Studio Audio",
                                style = StudioType.title,
                                color = c.label
                            )
                            Text(
                                text = "Pick videos or audio files from your gallery or documents to extract, trim, enhance, and merge offline.",
                                style = StudioType.subhead,
                                color = c.labelSecondary
                            )
                        }

                        PrimaryButton(
                            text = if (isProbing) "Analyzing Media..." else "Choose Videos",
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
                                text = "Audio & Video",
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SecondaryButton(
                                text = "Record Voice",
                                icon = Icons.Default.Mic,
                                enabled = !isProbing && !isLoadingSample,
                                onClick = onOpenRecorder,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("record_audio_button")
                            )

                            SecondaryButton(
                                text = "Voiceover Duck",
                                icon = Icons.Default.GraphicEq,
                                enabled = !isProbing && !isLoadingSample,
                                onClick = onOpenVoiceoverDuck,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("voiceover_duck_button")
                            )
                        }
                    }
                }
            }

            if (!onboardingDismissed) {
                GroupedCard(modifier = Modifier.testTag("studio_onboarding_card")) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "STUDIO QUICK START",
                                    style = StudioType.sectionLabel,
                                    color = c.accent
                                )
                            }
                            IconButton(
                                onClick = onDismissOnboarding,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("dismiss_onboarding_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss quick start guide",
                                    tint = c.labelSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        QuickStartActionRow(
                            stepNumber = "1",
                            title = "Try instant conversion with a sample clip",
                            enabled = !isProbing && !isLoadingSample,
                            onClick = onLoadSampleVideo
                        )
                        QuickStartActionRow(
                            stepNumber = "2",
                            title = "Duck background music under live voiceovers",
                            enabled = !isProbing && !isLoadingSample,
                            onClick = onOpenVoiceoverDuck
                        )
                        QuickStartActionRow(
                            stepNumber = "3",
                            title = "Capture a live voice memo directly to Library",
                            enabled = !isProbing && !isLoadingSample,
                            onClick = onOpenRecorder
                        )
                    }
                }
            }

            // Interactive Pre-Queue Format Selector
            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DEFAULT OUTPUT FORMAT",
                            style = StudioType.sectionLabel,
                            color = c.labelSecondary
                        )
                        Text(
                            text = selectedFormat.label,
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = c.accent
                        )
                    }
                    QuickFormatSelector(
                        selectedFormat = selectedFormat,
                        isConverting = false,
                        showHeader = false,
                        onQuickFormatSelect = onQuickFormatSelect
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickStartActionRow(
    stepNumber: String,
    title: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface.copy(alpha = if (c.isDark) 0.55f else 0.72f))
            .clickable(enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(c.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stepNumber,
                style = StudioType.mono,
                fontWeight = FontWeight.Bold,
                color = c.accent
            )
        }
        Text(
            text = title,
            style = StudioType.footnote,
            color = c.label,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "›",
            style = StudioType.headline,
            color = c.accent
        )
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
    isWideLayout: Boolean,
    onPickVideos: () -> Unit,
    onBrowseFiles: () -> Unit,
    onLoadSampleVideo: () -> Unit,
    onOpenRecorder: () -> Unit,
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
    onMergeQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val uniqueProbes = remember(probes) { probes.distinctBy { it.uri.toString() } }
    val totalDurationMs = uniqueProbes.sumOf { it.durationMs ?: 0L }
    val formattedTotalDuration = AudioRepository.formatDuration(totalDurationMs)
    val estimatedOutputBytes = remember(uniqueProbes, customSettings, globalOptions) {
        ConversionEstimator.estimateQueueBytes(uniqueProbes, customSettings, globalOptions)
    }
    val failedCount = uniqueProbes.count { it.uri.toString() in conversionErrors }
    val convertibleCount = uniqueProbes.count { it.isConvertible }
    val invalidCount = uniqueProbes.size - convertibleCount
    var showAddMenu by remember { mutableStateOf(false) }

    if (isWideLayout) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = Studio.screenPadding)
        ) {
            StudioScreenHeader(
                title = "Convert Queue",
                subtitle = "${uniqueProbes.size} item${if (uniqueProbes.size == 1) "" else "s"} • $formattedTotalDuration total",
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

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1.15f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = bottomClearance + 20.dp)
                ) {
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
                    items(uniqueProbes, key = { it.uri.toString() }) { probe ->
                        SwipeableQueueProbeCard(
                            probe = probe,
                            settings = customSettings[probe.uri.toString()],
                            itemError = conversionErrors[probe.uri.toString()] ?: probe.probeError,
                            isConverting = isConverting,
                            onOpenItemEdit = { onOpenItemEdit(probe) },
                            onRemoveProbe = { onRemoveProbe(probe) }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(0.85f)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = bottomClearance + 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    QuickFormatSelector(
                        selectedFormat = globalOptions.format,
                        isConverting = isConverting,
                        onQuickFormatSelect = onQuickFormatSelect
                    )
                    GlobalOptionsSummaryCard(
                        globalOptions = globalOptions,
                        isConverting = isConverting,
                        onOpenOptions = onOpenOptions
                    )
                    if (isConverting) {
                        ActiveConversionProgressCard(
                            currentStage = currentStage,
                            progressFraction = progressFraction,
                            onCancelConversion = onCancelConversion
                        )
                    }
                    ConversionActionButtons(
                        invalidCount = invalidCount,
                        failedCount = failedCount,
                        convertibleCount = convertibleCount,
                        estimatedOutputBytes = estimatedOutputBytes,
                        isConverting = isConverting,
                        onRemoveInvalid = onRemoveInvalid,
                        onRetryFailed = onRetryFailed,
                        onMergeQueue = onMergeQueue,
                        onStartConversion = onStartConversion
                    )
                }
            }
        }
        return
    }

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
                subtitle = "${uniqueProbes.size} item${if (uniqueProbes.size == 1) "" else "s"} • $formattedTotalDuration total",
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
            QuickFormatSelector(
                selectedFormat = globalOptions.format,
                isConverting = isConverting,
                onQuickFormatSelect = onQuickFormatSelect
            )
        }

        // Global Options Summary Card
        item {
            GlobalOptionsSummaryCard(
                globalOptions = globalOptions,
                isConverting = isConverting,
                onOpenOptions = onOpenOptions
            )
        }

        // Active Conversion Progress Card
        if (isConverting) {
            item {
                ActiveConversionProgressCard(
                    currentStage = currentStage,
                    progressFraction = progressFraction,
                    onCancelConversion = onCancelConversion
                )
            }
        }

        // Queue Items
        items(uniqueProbes, key = { it.uri.toString() }) { probe ->
            SwipeableQueueProbeCard(
                probe = probe,
                settings = customSettings[probe.uri.toString()],
                itemError = conversionErrors[probe.uri.toString()] ?: probe.probeError,
                isConverting = isConverting,
                onOpenItemEdit = { onOpenItemEdit(probe) },
                onRemoveProbe = { onRemoveProbe(probe) }
            )
        }

        // Primary Actions
        item {
            Spacer(modifier = Modifier.height(6.dp))
            ConversionActionButtons(
                invalidCount = invalidCount,
                failedCount = failedCount,
                convertibleCount = convertibleCount,
                estimatedOutputBytes = estimatedOutputBytes,
                isConverting = isConverting,
                onRemoveInvalid = onRemoveInvalid,
                onRetryFailed = onRetryFailed,
                onMergeQueue = onMergeQueue,
                onStartConversion = onStartConversion
            )
        }
    }
}

@Composable
private fun QuickFormatSelector(
    selectedFormat: OutputFormat,
    isConverting: Boolean,
    showHeader: Boolean = true,
    onQuickFormatSelect: (OutputFormat) -> Unit
) {
    val c = Studio.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showHeader) {
            Text(
                text = "QUICK FORMAT",
                style = StudioType.sectionLabel,
                color = c.labelSecondary
            )
        }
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
                    selected = selectedFormat == fmt,
                    onClick = { if (!isConverting) onQuickFormatSelect(fmt) },
                    modifier = Modifier.testTag("quick_format_${fmt.name}")
                )
            }
        }
    }
}

@Composable
private fun GlobalOptionsSummaryCard(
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
private fun ActiveConversionProgressCard(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableQueueProbeCard(
    probe: MediaProbe,
    settings: ItemCustomSettings?,
    itemError: String?,
    isConverting: Boolean,
    onOpenItemEdit: () -> Unit,
    onRemoveProbe: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    if (isConverting) {
        QueueProbeCard(
            probe = probe,
            settings = settings,
            itemError = itemError,
            isConverting = true,
            onOpenItemEdit = onOpenItemEdit,
            onRemoveProbe = onRemoveProbe
        )
        return
    }

    val currentOnRemove by rememberUpdatedState(onRemoveProbe)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target -> target == SwipeToDismissBoxValue.EndToStart }
    )
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            currentOnRemove()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(Studio.cardShape)
                    .background(c.danger.copy(alpha = 0.16f))
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Remove from queue",
                    tint = c.danger
                )
            }
        }
    ) {
        QueueProbeCard(
            probe = probe,
            settings = settings,
            itemError = itemError,
            isConverting = false,
            onOpenItemEdit = onOpenItemEdit,
            onRemoveProbe = onRemoveProbe
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueueProbeCard(
    probe: MediaProbe,
    settings: ItemCustomSettings?,
    itemError: String?,
    isConverting: Boolean,
    onOpenItemEdit: () -> Unit,
    onRemoveProbe: () -> Unit
) {
    val c = Studio.colors
    val hasError = itemError != null
    val durationMs = probe.durationMs ?: 0L

    GroupedCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "${settings?.title ?: probe.displayName}, ${AudioRepository.formatDuration(durationMs)}"
            }
            .clickable(enabled = !isConverting) { onOpenItemEdit() }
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
                val effectiveArtUri = settings?.albumArtUri ?: probe.thumbnailUri
                if (hasError) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.danger.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = c.danger,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else if (effectiveArtUri != null) {
                    AlbumCoverArt(
                        albumArtUri = effectiveArtUri,
                        title = settings?.title ?: probe.displayName,
                        size = 44.dp,
                        cornerRadius = 12.dp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = settings?.title ?: probe.displayName,
                        style = StudioType.headline,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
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
                        if (probe.hasSubtitles) {
                            Text(
                                text = "• Subtitles",
                                style = StudioType.caption,
                                color = c.accent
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
                        onClick = onOpenItemEdit,
                        enabled = !isConverting,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Item",
                            tint = c.labelSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (!isConverting) {
                        IconButton(
                            onClick = onRemoveProbe,
                            modifier = Modifier.size(48.dp)
                        ) {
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

@Composable
private fun ConversionActionButtons(
    invalidCount: Int,
    failedCount: Int,
    convertibleCount: Int,
    estimatedOutputBytes: Long,
    isConverting: Boolean,
    onRemoveInvalid: () -> Unit,
    onRetryFailed: () -> Unit,
    onMergeQueue: () -> Unit,
    onStartConversion: () -> Unit
) {
    val c = Studio.colors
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

        if (convertibleCount >= 2 && !isConverting) {
            SecondaryButton(
                text = "Merge Queue ($convertibleCount)",
                icon = Icons.AutoMirrored.Filled.CallMerge,
                onClick = onMergeQueue,
                modifier = Modifier.testTag("merge_queue_button")
            )
        }

        if (convertibleCount > 0 && estimatedOutputBytes > 0L && !isConverting) {
            Text(
                text = "Estimated output size: ~${AudioRepository.formatFileSize(estimatedOutputBytes)}",
                style = StudioType.caption,
                color = c.labelSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("queue_estimated_size")
            )
        }

        PrimaryButton(
            text = if (isConverting) {
                "Converting..."
            } else {
                "Convert $convertibleCount Item${if (convertibleCount == 1) "" else "s"}"
            },
            enabled = !isConverting && convertibleCount > 0,
            onClick = onStartConversion,
            modifier = Modifier.testTag("start_convert_button")
        )
    }
}
