package com.example.ui.convert

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.domain.ConversionEstimator
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.ui.ErrorBannerState
import com.example.ui.components.StudioErrorBanner
import com.example.ui.theme.Studio

@Composable
internal fun QueueConvertContent(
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
    onApplyCleanPodcastPreset: () -> Unit,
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
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swapThresholdPx = remember(density) { with(density) { 84.dp.toPx() } }
    val uniqueProbes = remember(probes) { probes.distinctBy { it.uri.toString() } }
    val latestProbes by rememberUpdatedState(uniqueProbes)
    val latestOnMove by rememberUpdatedState(onMoveQueueItem)
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }

    val buildDragModifier: (String) -> Modifier = { itemKey ->
        Modifier.pointerInput(itemKey, swapThresholdPx) {
            detectVerticalDragGestures(
                onDragStart = {
                    draggingKey = itemKey
                    draggingOffsetY = 0f
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDragEnd = {
                    draggingKey = null
                    draggingOffsetY = 0f
                },
                onDragCancel = {
                    draggingKey = null
                    draggingOffsetY = 0f
                },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    if (draggingKey != itemKey) return@detectVerticalDragGestures
                    draggingOffsetY += dragAmount
                    val list = latestProbes
                    val currentIndex = list.indexOfFirst { it.uri.toString() == itemKey }
                    if (currentIndex < 0) return@detectVerticalDragGestures
                    if (draggingOffsetY > swapThresholdPx && currentIndex < list.lastIndex) {
                        latestOnMove(currentIndex, currentIndex + 1)
                        draggingOffsetY -= swapThresholdPx
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    } else if (draggingOffsetY < -swapThresholdPx && currentIndex > 0) {
                        latestOnMove(currentIndex, currentIndex - 1)
                        draggingOffsetY += swapThresholdPx
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            )
        }
    }

    val totalDurationMs = uniqueProbes.sumOf { it.durationMs ?: 0L }
    val formattedTotalDuration = AudioRepository.formatDuration(totalDurationMs)
    val estimatedOutputBytes = remember(uniqueProbes, customSettings, globalOptions) {
        ConversionEstimator.estimateQueueBytes(uniqueProbes, customSettings, globalOptions)
    }
    val failedCount = uniqueProbes.count { it.uri.toString() in conversionErrors }
    val convertibleCount = uniqueProbes.count { it.isConvertible }
    val invalidCount = uniqueProbes.size - convertibleCount

    if (isWideLayout) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = Studio.screenPadding)
        ) {
            QueueHeader(
                itemCount = uniqueProbes.size,
                formattedTotalDuration = formattedTotalDuration,
                isConverting = isConverting,
                isLoadingSample = isLoadingSample,
                isProbing = isProbing,
                onPickVideos = onPickVideos,
                onBrowseFiles = onBrowseFiles,
                onLoadSampleVideo = onLoadSampleVideo,
                onOpenRecorder = onOpenRecorder,
                onClearAll = onClearAll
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
                            ProbingStatusCard(isLoadingSample = isLoadingSample, currentStage = currentStage)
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
                    itemsIndexed(uniqueProbes, key = { _, it -> it.uri.toString() }) { index, probe ->
                        val itemKey = probe.uri.toString()
                        SwipeableQueueProbeCard(
                            probe = probe,
                            settings = customSettings[itemKey],
                            itemError = conversionErrors[itemKey] ?: probe.probeError,
                            isConverting = isConverting,
                            index = index,
                            totalCount = uniqueProbes.size,
                            isDragging = draggingKey == itemKey,
                            dragOffsetY = if (draggingKey == itemKey) draggingOffsetY else 0f,
                            dragModifier = if (!isConverting && uniqueProbes.size > 1) buildDragModifier(itemKey) else Modifier,
                            onMoveUp = { if (index > 0) onMoveQueueItem(index, index - 1) },
                            onMoveDown = { if (index < uniqueProbes.lastIndex) onMoveQueueItem(index, index + 1) },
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
                        isCleanPodcastActive = globalOptions.preset == Preset.CLEAN_PODCAST,
                        isConverting = isConverting,
                        onQuickFormatSelect = onQuickFormatSelect,
                        onApplyCleanPodcastPreset = onApplyCleanPodcastPreset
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
            QueueHeader(
                itemCount = uniqueProbes.size,
                formattedTotalDuration = formattedTotalDuration,
                isConverting = isConverting,
                isLoadingSample = isLoadingSample,
                isProbing = isProbing,
                onPickVideos = onPickVideos,
                onBrowseFiles = onBrowseFiles,
                onLoadSampleVideo = onLoadSampleVideo,
                onOpenRecorder = onOpenRecorder,
                onClearAll = onClearAll
            )
        }

        if (isProbing || isLoadingSample) {
            item {
                ProbingStatusCard(isLoadingSample = isLoadingSample, currentStage = currentStage)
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

        item {
            QuickFormatSelector(
                selectedFormat = globalOptions.format,
                isCleanPodcastActive = globalOptions.preset == Preset.CLEAN_PODCAST,
                isConverting = isConverting,
                onQuickFormatSelect = onQuickFormatSelect,
                onApplyCleanPodcastPreset = onApplyCleanPodcastPreset
            )
        }

        item {
            GlobalOptionsSummaryCard(
                globalOptions = globalOptions,
                isConverting = isConverting,
                onOpenOptions = onOpenOptions
            )
        }

        if (isConverting) {
            item {
                ActiveConversionProgressCard(
                    currentStage = currentStage,
                    progressFraction = progressFraction,
                    onCancelConversion = onCancelConversion
                )
            }
        }

        itemsIndexed(uniqueProbes, key = { _, it -> it.uri.toString() }) { index, probe ->
            val itemKey = probe.uri.toString()
            SwipeableQueueProbeCard(
                probe = probe,
                settings = customSettings[itemKey],
                itemError = conversionErrors[itemKey] ?: probe.probeError,
                isConverting = isConverting,
                index = index,
                totalCount = uniqueProbes.size,
                isDragging = draggingKey == itemKey,
                dragOffsetY = if (draggingKey == itemKey) draggingOffsetY else 0f,
                dragModifier = if (!isConverting && uniqueProbes.size > 1) buildDragModifier(itemKey) else Modifier,
                onMoveUp = { if (index > 0) onMoveQueueItem(index, index - 1) },
                onMoveDown = { if (index < uniqueProbes.lastIndex) onMoveQueueItem(index, index + 1) },
                onOpenItemEdit = { onOpenItemEdit(probe) },
                onRemoveProbe = { onRemoveProbe(probe) }
            )
        }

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
