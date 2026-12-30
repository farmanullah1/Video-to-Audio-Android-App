package com.example.ui.convert

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.example.data.AudioEntity
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.domain.PinnedToolKey
import com.example.domain.PinnedToolsCodec
import com.example.domain.StudioWorkflowRecipe
import com.example.ui.ErrorBannerState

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
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onOpenRecorder: () -> Unit = {},
    onOpenVoiceoverDuck: () -> Unit = {},
    onOpenMultiTrackMixer: () -> Unit = {},
    onApplyCleanPodcastPreset: () -> Unit = {},
    onboardingDismissed: Boolean = true,
    onDismissOnboarding: () -> Unit = {},
    lastConvertedLoudness: com.example.dsp.LoudnessReport? = null,
    lastConvertedTitle: String? = null,
    onDismissLastConvertedLoudness: () -> Unit = {},
    resumeRecord: AudioEntity? = null,
    isResumePlaying: Boolean = false,
    resumeProgress: Float = 0f,
    onOpenResumeRecord: (AudioEntity) -> Unit = {},
    onTogglePlayResumeRecord: (AudioEntity) -> Unit = {},
    onOpenCommandPalette: (() -> Unit)? = null,
    onApplyWorkflowRecipe: (StudioWorkflowRecipe) -> Unit = {},
    pinnedTools: List<PinnedToolKey> = PinnedToolsCodec.DEFAULT_PINS,
    onPinnedToolClick: (PinnedToolKey) -> Unit = {},
    onEditPinnedTools: (() -> Unit)? = null,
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
            onOpenMultiTrackMixer = onOpenMultiTrackMixer,
            onDismissErrorBanner = onDismissErrorBanner,
            lastConvertedLoudness = lastConvertedLoudness,
            lastConvertedTitle = lastConvertedTitle,
            onDismissLastConvertedLoudness = onDismissLastConvertedLoudness,
            resumeRecord = resumeRecord,
            isResumePlaying = isResumePlaying,
            resumeProgress = resumeProgress,
            onOpenResumeRecord = onOpenResumeRecord,
            onTogglePlayResumeRecord = onTogglePlayResumeRecord,
            onOpenCommandPalette = onOpenCommandPalette,
            onApplyWorkflowRecipe = onApplyWorkflowRecipe,
            pinnedTools = pinnedTools,
            onPinnedToolClick = onPinnedToolClick,
            onEditPinnedTools = onEditPinnedTools,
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
            onApplyCleanPodcastPreset = onApplyCleanPodcastPreset,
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
            onMoveQueueItem = onMoveQueueItem,
            modifier = modifier
        )
    }
}
