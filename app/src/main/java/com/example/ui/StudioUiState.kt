package com.example.ui

import android.net.Uri
import androidx.compose.ui.graphics.Color
import com.example.ai.AiTrackInsights
import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.data.CaptureWorkflowMode
import com.example.data.CoverHistoryEntry
import com.example.data.ShareWorkflowMode
import com.example.domain.AudiogramBrandTemplate
import com.example.domain.CustomEqPreset
import com.example.domain.CustomStudioPreset
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.StorageStats
import com.example.domain.StudioCustomizationConfig
import com.example.dsp.ClarityDynamicsState
import com.example.dsp.EqualizerState
import com.example.dsp.FftCalibration
import com.example.dsp.GainEnvelopeConfig
import com.example.dsp.HumNotchPreset
import com.example.dsp.PlaybackSpectrumFeed
import com.example.dsp.RecorderState
import com.example.naming.NamingEngine
import com.example.ui.components.Tab
import com.example.ui.convert.GlobalConversionOptions
import com.example.ui.convert.ItemCustomSettings
import com.example.ui.convert.MergeCandidateItem
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import java.io.File

data class ErrorBannerState(
    val title: String,
    val message: String,
    val detail: String? = null,
    val canRetry: Boolean = false
)

enum class TextImportTarget { TRANSCRIPT, LYRICS }

enum class RepeatMode { OFF, ALL, ONE }

object PlaybackQueueHelper {
    fun buildShuffledQueue(allIds: List<Long>, activeId: Long?): List<Long> {
        if (allIds.isEmpty()) return emptyList()
        if (activeId == null || activeId !in allIds) return allIds.shuffled()
        val rest = allIds.filter { it != activeId }.shuffled()
        return listOf(activeId) + rest
    }

    fun moveItem(list: List<Long>, fromIndex: Int, toIndex: Int): List<Long> {
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return list
        val mutable = list.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        return mutable
    }
}

sealed interface ConfirmationAction {
    data object ClearQueue : ConfirmationAction
    data class DeleteRecord(val record: AudioEntity) : ConfirmationAction
    data class BatchDelete(val ids: Set<Long>) : ConfirmationAction
    data class CleanDuplicates(val count: Int, val bytesToFree: Long) : ConfirmationAction
    data object ClearCache : ConfirmationAction
}

sealed interface UndoSnapshot {
    data class QueueRemoval(
        val probe: MediaProbe,
        val customSettings: ItemCustomSettings?,
        val error: String?,
        val index: Int
    ) : UndoSnapshot

    data class TrackDeletion(val record: AudioEntity) : UndoSnapshot
}

sealed interface PendingWorkflowPrompt {
    data class CapturedRecording(val record: AudioEntity) : PendingWorkflowPrompt
    data class SharedMedia(val uris: List<Uri>, val mimeType: String) : PendingWorkflowPrompt
}

enum class WorkflowResolution {
    SAVE_TO_LIBRARY,
    OPEN_EDITOR,
    ADD_TO_QUEUE
}

data class StudioUiState(
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val accentPalette: StudioAccentPalette = StudioAccentPalette.AMBER,
    val dynamicArtworkTint: Boolean = true,
    val dynamicArtworkAccent: Color? = null,
    val customizationConfig: StudioCustomizationConfig = StudioCustomizationConfig(),
    val audiogramTemplates: List<AudiogramBrandTemplate> = emptyList(),
    val customEqPresets: List<CustomEqPreset> = emptyList(),
    val workspaceProfiles: List<com.example.domain.WorkspaceProfile> = emptyList(),
    val onboardingDismissed: Boolean = false,
    val lastCloudSyncMs: Long = 0L,
    val reduceTransparency: Boolean = false,
    val reduceMotion: Boolean = false,
    val defaultPreset: Preset = Preset.MUSIC,
    val defaultFormat: OutputFormat = OutputFormat.M4A,
    val namingTemplate: String = NamingEngine.DEFAULT_TEMPLATE,
    val captureWorkflowMode: CaptureWorkflowMode = CaptureWorkflowMode.ASK_EACH_TIME,
    val shareWorkflowMode: ShareWorkflowMode = ShareWorkflowMode.ASK_EACH_TIME,
    val pendingWorkflowPrompt: PendingWorkflowPrompt? = null,
    val pendingOpenRecorderShortcut: Boolean = false,
    val activeTab: Tab = Tab.CONVERT,
    val probes: List<MediaProbe> = emptyList(),
    val customSettings: Map<String, ItemCustomSettings> = emptyMap(),
    val conversionErrors: Map<String, String> = emptyMap(),
    val globalOptions: GlobalConversionOptions = GlobalConversionOptions(),
    val isProbing: Boolean = false,
    val isLoadingSample: Boolean = false,
    val isConverting: Boolean = false,
    val isDetailBusy: Boolean = false,
    val showRecorderSheet: Boolean = false,
    val recorderState: RecorderState = RecorderState(),
    val progressFraction: Float? = null,
    val currentStage: String? = null,
    val errorBanner: ErrorBannerState? = null,
    val pendingConfirmation: ConfirmationAction? = null,
    val storageStats: StorageStats = StorageStats(),
    val editingProbe: MediaProbe? = null,
    val showOptionsSheet: Boolean = false,
    val showReviewSheet: Boolean = false,
    val mergeCandidates: List<MergeCandidateItem>? = null,
    val selectedDetailRecord: AudioEntity? = null,
    val activeRecordBookmarks: List<BookmarkEntity> = emptyList(),
    val equalizerState: EqualizerState = EqualizerState(),
    val clarityDynamics: ClarityDynamicsState = ClarityDynamicsState(),
    val gainEnvelopes: Map<Long, GainEnvelopeConfig> = emptyMap(),
    val trackPositionsMs: Map<Long, Long> = emptyMap(),
    val chapterTitlesByTrack: Map<Long, Map<Long, String>> = emptyMap(),
    val lastConvertedLoudness: com.example.dsp.LoudnessReport? = null,
    val lastConvertedTitle: String? = null,
    val masteringBypassActive: Boolean = false,
    val fftCalibration: FftCalibration = FftCalibration(),
    val customPresets: List<CustomStudioPreset> = emptyList(),
    val showCustomPresetsSheet: Boolean = false,
    val batchSplitTargets: List<AudioEntity>? = null,
    val masteringCompress: Boolean = false,
    val masteringVocalRemover: Boolean = false,
    val masteringVocalRemoverStrength: Float = 0.92f,
    val humNotchPreset: HumNotchPreset = HumNotchPreset.OFF,
    val showEqualizerSheet: Boolean = false,
    val showQueueSheet: Boolean = false,
    val wifiShareUrl: String? = null,
    val wifiShareQrUrl: String? = null,
    val wifiSharePin: String? = null,
    val wifiSharingRecord: AudioEntity? = null,
    val sleepTimerRemainingSeconds: Long? = null,
    val showSleepTimerDialog: Boolean = false,
    val currentlyPlayingRecord: AudioEntity? = null,
    val playbackQueueIds: List<Long> = emptyList(),
    val baseQueueIds: List<Long> = emptyList(),
    val isShuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val autoPlayNext: Boolean = true,
    val isPlaying: Boolean = false,
    val playbackProgress: Float = 0f,
    val currentPositionMs: Long = 0L,
    val spectrumBands: List<Float> = List(PlaybackSpectrumFeed.DEFAULT_BAND_COUNT) { 0.08f },
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val scrubAuditionEnabled: Boolean = false,
    val searchFocusSignal: Int = 0,
    val abLoopStartMs: Long? = null,
    val abLoopEndMs: Long? = null,
    val isAbLoopEnabled: Boolean = false,
    val manualSplitMarkersMs: Map<Long, List<Long>> = emptyMap(),
    val trimPreviewActive: Boolean = false,
    val trimPreviewStartMs: Long = 0L,
    val trimPreviewEndMs: Long = 0L,
    val aiBusyTrackId: Long? = null,
    val aiQueuedTrackIds: Set<Long> = emptySet(),
    val aiStreamingTranscript: String? = null,
    val aiStatusMessage: String? = null,
    val aiErrorMessage: String? = null,
    val aiInsightsByTrack: Map<Long, AiTrackInsights> = emptyMap(),
    val aiCoverBusyTrackId: Long? = null,
    val aiCoverErrorMessage: String? = null,
    val activeCoverHistory: List<CoverHistoryEntry> = emptyList(),
    val showVoiceoverDuckSheet: Boolean = false,
    val showMultiTrackMixerSheet: Boolean = false,
    val pendingMixerPreloadRecord: AudioEntity? = null,
    val batchTranscodeTargets: List<AudioEntity>? = null,
    val spatialReverb: com.example.dsp.SpatialReverbState = com.example.dsp.SpatialReverbState(),
    val customSmartRules: List<com.example.data.CustomSmartRule> = emptyList(),
    val trackNotes: Map<Long, String> = emptyMap(),
    val trackVersionTags: Map<Long, String> = emptyMap(),
    val savedPhraseLoops: List<com.example.domain.SavedPhraseLoop> = emptyList(),
    val exportHistory: List<com.example.domain.ExportHistoryEntry> = emptyList(),
    val pinnedTools: List<com.example.domain.PinnedToolKey> = com.example.domain.PinnedToolsCodec.DEFAULT_PINS,
    val ambientSoundscape: com.example.domain.AmbientSoundscape = com.example.domain.AmbientSoundscape.OFF,
    val ambientMixLevel: Float = 0.35f,
    val showAmbientSheet: Boolean = false,
    val showToneTunerSheet: Boolean = false,
    val showCrossfadeDeckSheet: Boolean = false,
    val showQuickPinsEditorSheet: Boolean = false,
    val quoteCardTargetRecord: AudioEntity? = null,
    val audiogramHighlightRangeMs: Pair<Long, Long>? = null,
    val compareTracksPair: Pair<AudioEntity, AudioEntity>? = null,
    val rssDialogEpisodes: Pair<String, List<AudioEntity>>? = null,
    val duckingProgress: Float? = null,
    val duckingStage: String? = null,
    val audiogramTargetRecord: AudioEntity? = null,
    val audiogramProgress: Float? = null,
    val audiogramExportedFile: File? = null,
    val backupProgress: Float? = null,
    val diagnosticsNonFatalEnabled: Boolean = true,
    val showErrorLogSheet: Boolean = false,
    val toastMessage: String? = null,
    val toastCanUndo: Boolean = false,
    val toastId: Long = 0L
)
