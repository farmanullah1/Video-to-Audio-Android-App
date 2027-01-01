package com.example.ui.library

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.SurroundSound
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.ai.CoverArtStyle
import com.example.data.AudioEntity
import com.example.data.CoverHistoryEntry
import com.example.domain.OutputFormat
import com.example.ui.components.StudioCollapsibleCard

@Composable
internal fun DetailInfoExportSection(
    record: AudioEntity,
    isBusy: Boolean,
    hasActiveFx: Boolean,
    playbackSpeed: Float,
    playbackPitch: Float,
    masteringCompress: Boolean,
    masteringVocalRemover: Boolean,
    onMasteringCompressChange: (Boolean) -> Unit,
    onMasteringVocalRemoverChange: (Boolean) -> Unit,
    onUpdateCoverArt: (Uri?) -> Unit,
    aiCoverBusyTrackId: Long? = null,
    aiCoverErrorMessage: String? = null,
    coverHistory: List<CoverHistoryEntry> = emptyList(),
    onSelectCoverHistory: (CoverHistoryEntry) -> Unit = {},
    onDeleteCoverHistory: (CoverHistoryEntry) -> Unit = {},
    onGenerateAiCoverArt: (style: CoverArtStyle, customPrompt: String, useProModel: Boolean, remixExisting: Boolean) -> Unit = { _, _, _, _ -> },
    onCancelAiCoverJob: () -> Unit = {},
    onUpdateMetadata: (title: String, artist: String, album: String, genre: String, collectionName: String) -> Unit,
    onExportAudiogram: () -> Unit,
    onSetRingtone: () -> Unit,
    onTranscodeFormat: (OutputFormat) -> Unit,
    onBakePlaybackEffects: () -> Unit,
    onMasterCleanPodcast: () -> Unit = {},
    onShareZipBundle: () -> Unit,
    onStartWifiShare: () -> Unit,
    onExportToMusic: () -> Unit,
    onShare: () -> Unit,
    masteringBypassActive: Boolean = false,
    onToggleMasteringBypass: () -> Unit = {},
    clarityDynamics: com.example.dsp.ClarityDynamicsState = com.example.dsp.ClarityDynamicsState(),
    hasGainEnvelope: Boolean = false,
    chapters: List<com.example.dsp.ChapterMarker> = emptyList(),
    onEmbedChaptersInMp3: (List<com.example.dsp.ChapterMarker>) -> Unit = {},
    spatialReverb: com.example.dsp.SpatialReverbState = com.example.dsp.SpatialReverbState(),
    onUpdateSpatialReverb: (com.example.dsp.SpatialReverbState) -> Unit = {},
    onExportPodcastRss: () -> Unit = {},
    trackNote: String = "",
    trackVersionTag: String = "",
    onSaveNoteAndTag: (note: String, versionTag: String) -> Unit = { _, _ -> },
    vocalRemoverStrength: Float = 0.92f,
    onVocalRemoverStrengthChange: (Float) -> Unit = {},
    humNotchPreset: com.example.dsp.HumNotchPreset = com.example.dsp.HumNotchPreset.OFF,
    onHumNotchPresetChange: (com.example.dsp.HumNotchPreset) -> Unit = {},
    onRemoveDeadAir: () -> Unit = {},
    onSnapLoopToBpm: ((Int) -> Unit)? = null,
    currentPositionMs: Long = 0L,
    onRunQuickMaster: (com.example.domain.QuickMasterPreset) -> Unit = {},
    onCreateRingtoneClip: (startMs: Long, endMs: Long, applyFade: Boolean, setAsRingtone: Boolean) -> Unit = { _, _, _, _ -> },
    onShowMessage: (String) -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        DetailCoverStudioCard(
            record = record,
            isBusy = isBusy,
            aiCoverBusyTrackId = aiCoverBusyTrackId,
            aiCoverErrorMessage = aiCoverErrorMessage,
            coverHistory = coverHistory,
            onUpdateCoverArt = onUpdateCoverArt,
            onSelectCoverHistory = onSelectCoverHistory,
            onDeleteCoverHistory = onDeleteCoverHistory,
            onGenerateAiCoverArt = onGenerateAiCoverArt,
            onCancelAiCoverJob = onCancelAiCoverJob,
            onShowMessage = onShowMessage
        )

        DetailMetadataTagCard(
            record = record,
            onUpdateMetadata = onUpdateMetadata
        )

        QuickMasterRingtoneCard(
            record = record,
            currentPositionMs = currentPositionMs,
            isBusy = isBusy,
            onRunQuickMaster = onRunQuickMaster,
            onCreateRingtoneClip = onCreateRingtoneClip
        )

        StudioCollapsibleCard(
            title = "Audio Insights & Diagnostics",
            subtitle = "Loudness, BPM/key & spectrogram",
            icon = Icons.Default.Insights,
            testTag = "detail_expand_insights_btn"
        ) {
            LoudnessReportCard(
                waveform = record.waveformList,
                filePath = record.filePath
            )
            AudioAnalysisCard(
                filePath = record.filePath,
                waveform = record.waveformList,
                playbackPitch = playbackPitch,
                onSnapLoopToBpm = onSnapLoopToBpm
            )
            SpectrogramCard(
                filePath = record.filePath,
                waveform = record.waveformList
            )
        }

        StudioCollapsibleCard(
            title = "Notes & Spec Report",
            subtitle = if (trackVersionTag.isNotBlank() || trackNote.isNotBlank()) {
                listOfNotNull(
                    trackVersionTag.takeIf { it.isNotBlank() },
                    if (trackNote.isNotBlank()) "Note saved" else null
                ).joinToString(" · ")
            } else {
                "Private notes, version tags & exports"
            },
            icon = Icons.Default.EditNote,
            testTag = "detail_expand_notes_btn"
        ) {
            AudioNotesCard(
                trackId = record.id,
                initialNote = trackNote,
                initialVersionTag = trackVersionTag,
                onSave = onSaveNoteAndTag
            )
            SpecReportExportCard(
                record = record,
                chapters = chapters,
                versionTag = trackVersionTag,
                note = trackNote,
                onResultMessage = onShowMessage
            )
        }

        StudioCollapsibleCard(
            title = "Spatial Audio & Reverb",
            subtitle = if (spatialReverb.isActive) "Active DSP shaping" else "Stereo width, balance & room",
            icon = Icons.Default.SurroundSound,
            testTag = "detail_expand_reverb_btn"
        ) {
            SpatialReverbCard(
                state = spatialReverb,
                isStereo = record.channels >= 2,
                onStateChange = onUpdateSpatialReverb
            )
        }

        DetailMasteringExportCard(
            record = record,
            isBusy = isBusy,
            hasActiveFx = hasActiveFx,
            playbackSpeed = playbackSpeed,
            playbackPitch = playbackPitch,
            masteringCompress = masteringCompress,
            masteringVocalRemover = masteringVocalRemover,
            onMasteringCompressChange = onMasteringCompressChange,
            onMasteringVocalRemoverChange = onMasteringVocalRemoverChange,
            onTranscodeFormat = onTranscodeFormat,
            onBakePlaybackEffects = onBakePlaybackEffects,
            onMasterCleanPodcast = onMasterCleanPodcast,
            masteringBypassActive = masteringBypassActive,
            onToggleMasteringBypass = onToggleMasteringBypass,
            clarityDynamics = clarityDynamics,
            hasGainEnvelope = hasGainEnvelope,
            chapters = chapters,
            onEmbedChaptersInMp3 = onEmbedChaptersInMp3,
            vocalRemoverStrength = vocalRemoverStrength,
            onVocalRemoverStrengthChange = onVocalRemoverStrengthChange,
            humNotchPreset = humNotchPreset,
            onHumNotchPresetChange = onHumNotchPresetChange,
            onRemoveDeadAir = onRemoveDeadAir,
            onShowMessage = onShowMessage
        )

        if (record.aiSummary.isNotBlank() || record.smartTagList.isNotEmpty()) {
            DetailAiSummaryTagsCard(record = record)
        }

        DetailExportShareCard(
            record = record,
            onExportAudiogram = onExportAudiogram,
            onSetRingtone = onSetRingtone,
            onShareZipBundle = onShareZipBundle,
            onStartWifiShare = onStartWifiShare,
            onExportToMusic = onExportToMusic,
            onShare = onShare,
            onExportPodcastRss = onExportPodcastRss
        )
    }
}
