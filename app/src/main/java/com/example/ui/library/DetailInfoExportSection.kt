package com.example.ui.library

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.example.ai.CoverArtStyle
import com.example.data.AudioEntity
import com.example.data.CoverHistoryEntry
import com.example.domain.OutputFormat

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
            onMasterCleanPodcast = onMasterCleanPodcast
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
            onShare = onShare
        )
    }
}
