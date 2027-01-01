package com.example.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.PlaylistWithTracks
import com.example.dsp.ChapterMarker
import com.example.dsp.GainEnvelopeConfig
import com.example.export.ChapterAtomWriter
import com.example.ui.components.GroupedCard
import com.example.ui.components.Tab
import com.example.ui.library.AudioDetailScreen
import com.example.ui.library.LibraryComputedStats
import com.example.ui.library.LibraryScreen
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal data class DetailActions(
    val onImportText: (TextImportTarget) -> Unit,
    val onExportLyrics: (String) -> Unit,
    val onExportTranscript: (String) -> Unit,
    val onExportChaptersCue: (List<ChapterMarker>) -> Unit,
    val onExportChaptersSrt: (List<ChapterMarker>) -> Unit
)

@Composable
internal fun StudioAudioDetailPane(
    record: AudioEntity,
    uiState: StudioUiState,
    libraryRecords: List<AudioEntity>,
    showBackButton: Boolean,
    bottomClearance: Dp,
    textActions: DetailActions,
    viewModel: ExtractionViewModel,
    onSafeStartChooser: (Intent, String) -> Unit,
    onOpenZenPlayer: (() -> Unit)? = null
) {
    val queueIds = if (uiState.playbackQueueIds.isNotEmpty()) {
        uiState.playbackQueueIds
    } else {
        libraryRecords.map { it.id }
    }
    val queueIdx = queueIds.indexOf(record.id)
    val isCurrentPlaying = uiState.currentlyPlayingRecord?.id == record.id
    val canPrev = queueIdx > 0 ||
        (uiState.repeatMode == RepeatMode.ALL && queueIds.size > 1) ||
        (isCurrentPlaying && uiState.currentPositionMs > 3000L)
    val canNext = (queueIdx in 0 until queueIds.lastIndex) ||
        (uiState.repeatMode == RepeatMode.ALL && queueIds.size > 1)
    val scope = rememberCoroutineScope()
    val activeEnvelope = uiState.gainEnvelopes[record.id] ?: GainEnvelopeConfig()
    val hasActiveFx = kotlin.math.abs(uiState.playbackSpeed - 1.0f) > 0.01f ||
        kotlin.math.abs(uiState.playbackPitch - 1.0f) > 0.01f ||
        uiState.masteringCompress ||
        (uiState.masteringVocalRemover && record.channels >= 2) ||
        uiState.humNotchPreset != com.example.dsp.HumNotchPreset.OFF ||
        uiState.clarityDynamics.hasActiveProcessing ||
        uiState.spatialReverb.isActive ||
        activeEnvelope.hasActiveEnvelope ||
        (uiState.equalizerState.isEnabled && (
            uiState.equalizerState.bandLevels.any { it != 0 } ||
                uiState.equalizerState.bassBoostStrength > 0 ||
                uiState.equalizerState.vocalEnhancer
            ))

    AudioDetailScreen(
        record = record,
        isPlaying = isCurrentPlaying && uiState.isPlaying,
        isBusy = uiState.isDetailBusy,
        playbackProgress = if (isCurrentPlaying) uiState.playbackProgress else 0f,
        currentPositionMs = if (isCurrentPlaying) uiState.currentPositionMs else 0L,
        playbackSpeed = uiState.playbackSpeed,
        playbackPitch = uiState.playbackPitch,
        bottomClearance = bottomClearance,
        sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
        showBackButton = showBackButton,
        canSkipPrevious = canPrev,
        canSkipNext = canNext,
        autoPlayNext = uiState.autoPlayNext,
        isShuffleEnabled = uiState.isShuffleEnabled,
        repeatMode = uiState.repeatMode,
        isTrimPreviewPlaying = isCurrentPlaying && uiState.trimPreviewActive && uiState.isPlaying,
        abLoopStartMs = if (isCurrentPlaying) uiState.abLoopStartMs else null,
        abLoopEndMs = if (isCurrentPlaying) uiState.abLoopEndMs else null,
        isAbLoopEnabled = isCurrentPlaying && uiState.isAbLoopEnabled,
        manualSplitMarkersMs = uiState.manualSplitMarkersMs[record.id].orEmpty(),
        hasActiveFx = hasActiveFx,
        spectrumBands = if (isCurrentPlaying) uiState.spectrumBands else emptyList(),
        bookmarks = uiState.activeRecordBookmarks,
        equalizerState = uiState.equalizerState,
        masteringCompress = uiState.masteringCompress,
        masteringVocalRemover = uiState.masteringVocalRemover,
        onAddBookmark = { note -> viewModel.addBookmarkAtCurrentPosition(record, note) },
        onDeleteBookmark = { viewModel.deleteBookmark(it) },
        onMasteringCompressChange = { viewModel.setMasteringCompress(it) },
        onMasteringVocalRemoverChange = { viewModel.setMasteringVocalRemover(it) },
        onMasterCleanPodcast = { viewModel.masterCleanPodcast(record) },
        onRunQuickMaster = { preset -> viewModel.runQuickMaster(record, preset) },
        onCreateRingtoneClip = { startMs, endMs, applyFade, setAsRingtone ->
            viewModel.createRingtoneClip(record, startMs, endMs, applyFade, setAsRingtone)
        },
        onTogglePlay = { viewModel.togglePlayRecord(record) },
        onSeek = { viewModel.seekPlayback(it) },
        onSkip = { viewModel.skipPlayback(it) },
        onSkipPrevious = { viewModel.skipToPrevious() },
        onSkipNext = { viewModel.skipToNext() },
        onToggleAutoPlayNext = { viewModel.toggleAutoPlayNext() },
        onToggleShuffle = { viewModel.toggleShuffle() },
        onCycleRepeat = { viewModel.cycleRepeatMode() },
        onOpenQueue = { viewModel.setQueueSheetVisible(true) },
        onSetAbLoopStart = { viewModel.setAbLoopStart() },
        onSetAbLoopEnd = { viewModel.setAbLoopEnd() },
        onToggleAbLoop = { viewModel.toggleAbLoop() },
        onClearAbLoop = { viewModel.clearAbLoop() },
        onAddSplitMarker = { pos -> viewModel.addSplitMarker(record.id, pos, record.durationMs) },
        onRemoveSplitMarker = { pos -> viewModel.removeSplitMarker(record.id, pos) },
        onClearSplitMarkers = { viewModel.clearSplitMarkers(record.id) },
        onSplitChapters = { chapters -> viewModel.splitTrackIntoChapters(record, chapters) },
        onExportChaptersCue = textActions.onExportChaptersCue,
        onExportChaptersSrt = textActions.onExportChaptersSrt,
        onGenerateSpeechCues = { viewModel.generateSpeechCues(record) },
        onBakePlaybackEffects = { viewModel.bakePlaybackEffects(record) },
        onToggleTrimPreview = { start, end -> viewModel.toggleTrimPreview(record, start, end) },
        onUpdateCoverArt = { uri -> viewModel.updateCoverArt(record.id, uri) },
        onSpeedChange = { viewModel.setPlaybackSpeed(it) },
        onPitchChange = { viewModel.setPlaybackPitch(it) },
        scrubAuditionEnabled = uiState.scrubAuditionEnabled,
        onToggleScrubAudition = { viewModel.setScrubAuditionEnabled(it) },
        onScrubAudition = { viewModel.scrubAudition(it) },
        onScrubEnd = { viewModel.endScrubAudition() },
        onToggleFavorite = { viewModel.toggleFavorite(record, it) },
        onTrimAndSave = { start, end -> viewModel.trimAndSaveRecord(record, start, end) },
        onUpdateTranscript = { viewModel.updateTranscript(record.id, it) },
        onUpdateLyrics = { viewModel.updateLyrics(record.id, it) },
        onUpdateMetadata = { title, artist, album, genre, collectionName ->
            viewModel.updateMetadata(record.id, title, artist, album, genre, collectionName)
        },
        onOpenEqualizer = { viewModel.setEqualizerSheetVisible(true) },
        onOpenSleepTimer = { viewModel.setSleepTimerDialogVisible(true) },
        onSetRingtone = { viewModel.setRingtone(record) },
        onTranscodeFormat = { fmt -> viewModel.transcodeRecord(record, fmt) },
        onShareZipBundle = {
            val activeChapters = buildEffectiveChaptersForExport(
                aiChapters = uiState.aiInsightsByTrack[record.id]?.chapters.orEmpty(),
                manualMarkers = uiState.manualSplitMarkersMs[record.id].orEmpty(),
                durationMs = record.durationMs,
                customTitles = uiState.chapterTitlesByTrack[record.id].orEmpty()
            )
            viewModel.getZipBundleIntent(record, activeChapters) { shareIntent ->
                onSafeStartChooser(shareIntent, "Share Audio Bundle")
            }
        },
        onStartWifiShare = { viewModel.startWifiShare(record) },
        onExportToMusic = { viewModel.exportToMusic(record) },
        onShare = {
            viewModel.createShareIntentSafe(record).onSuccess { intent ->
                onSafeStartChooser(intent, "Share Audio")
            }
        },
        onBack = { viewModel.openDetailRecord(null) },
        onImportText = textActions.onImportText,
        onExportLyrics = textActions.onExportLyrics,
        onExportTranscript = textActions.onExportTranscript,
        aiBusyTrackId = uiState.aiBusyTrackId,
        aiStreamingTranscript = uiState.aiStreamingTranscript,
        aiStatusMessage = uiState.aiStatusMessage,
        aiErrorMessage = uiState.aiErrorMessage,
        aiInsights = uiState.aiInsightsByTrack[record.id],
        onStartAiTranscription = { viewModel.startAiTranscription(record) },
        onGenerateAiSyncedLrc = { viewModel.generateAiSyncedLrc(record) },
        onAnalyzeAiInsights = { viewModel.analyzeAiInsights(record) },
        onApplyAiInsights = { insights -> viewModel.applyAiMetadataAndChapters(record, insights) },
        onCancelAiJob = { viewModel.cancelAiJob() },
        aiCoverBusyTrackId = uiState.aiCoverBusyTrackId,
        aiCoverErrorMessage = uiState.aiCoverErrorMessage,
        coverHistory = uiState.activeCoverHistory,
        onSelectCoverHistory = { entry -> viewModel.selectCoverFromHistory(record, entry) },
        onDeleteCoverHistory = { entry -> viewModel.deleteCoverHistoryEntry(record, entry) },
        onGenerateAiCoverArt = { style, prompt, usePro, remix ->
            viewModel.generateAiCoverArt(
                record = record,
                style = style,
                customPrompt = prompt,
                useProModel = usePro,
                remixExistingCover = remix
            )
        },
        onCancelAiCoverJob = { viewModel.cancelAiCoverJob() },
        onExportAudiogram = { viewModel.openAudiogramSheet(record) },
        onOpenAudiogramForRange = { s, e -> viewModel.openAudiogramSheetWithRange(record, s, e) },
        gainEnvelope = activeEnvelope,
        onUpdateGainEnvelope = { viewModel.updateGainEnvelopeForTrack(record.id, it) },
        masteringBypassActive = uiState.masteringBypassActive,
        onToggleMasteringBypass = { viewModel.toggleMasteringBypass() },
        clarityDynamics = uiState.clarityDynamics,
        onEmbedChaptersInMp3 = { chapters ->
            scope.launch {
                val fmt = record.format.lowercase()
                val ok = withContext(Dispatchers.IO) {
                    if (fmt == "m4a" || fmt == "mp4") {
                        ChapterAtomWriter.embedChaptersInM4a(
                            file = File(record.filePath),
                            chapters = chapters
                        )
                    } else {
                        ChapterAtomWriter.embedChaptersInMp3(
                            file = File(record.filePath),
                            chapters = chapters,
                            totalDurationMs = record.durationMs
                        )
                    }
                }
                val label = if (fmt == "m4a" || fmt == "mp4") fmt.uppercase() else "MP3"
                viewModel.showToast(
                    if (ok) "Embedded ${chapters.size} chapters in $label" else "Could not embed $label chapters"
                )
            }
        },
        chapterTitles = uiState.chapterTitlesByTrack[record.id].orEmpty(),
        onRenameChapter = { markerMs, title ->
            viewModel.setChapterTitleForTrack(record.id, markerMs, title)
        },
        spatialReverb = uiState.spatialReverb,
        onUpdateSpatialReverb = { viewModel.updateSpatialReverb(it) },
        onExportPodcastRss = {
            val episodes = libraryRecords.ifEmpty { listOf(record) }
            viewModel.openRssDialog(
                feedTitle = record.album.ifBlank { "My Studio Podcast" },
                episodes = episodes
            )
        },
        trackNote = uiState.trackNotes[record.id].orEmpty(),
        trackVersionTag = uiState.trackVersionTags[record.id].orEmpty(),
        onSaveNoteAndTag = { note, tag ->
            viewModel.updateTrackNoteAndTag(record.id, note, tag)
        },
        vocalRemoverStrength = uiState.masteringVocalRemoverStrength,
        onVocalRemoverStrengthChange = { viewModel.setMasteringVocalRemoverStrength(it) },
        humNotchPreset = uiState.humNotchPreset,
        onHumNotchPresetChange = { viewModel.setHumNotchPreset(it) },
        onRemoveDeadAir = { viewModel.removeDeadAirAndSave(record) },
        savedPhraseLoops = uiState.savedPhraseLoops.filter { it.recordId == record.id },
        onSavePhraseLoop = { viewModel.savePhraseLoop(it) },
        onDeletePhraseLoop = { viewModel.deletePhraseLoop(it) },
        onApplyPracticeLoop = { s, e, spd -> viewModel.applyPracticeLoop(s, e, spd) },
        onPausePlayback = { if (uiState.isPlaying) viewModel.togglePlayRecord(record) },
        onResumePlayback = { if (!uiState.isPlaying) viewModel.togglePlayRecord(record) },
        onSnapLoopToBpm = { bpm -> viewModel.snapAbLoopToBpm(bpm) },
        onOpenZenPlayer = onOpenZenPlayer,
        onOpenQuoteCard = { viewModel.openQuoteCardSheet(record) },
        onAuditionSoundbite = { startMs, endMs ->
            viewModel.applyPracticeLoop(startMs, endMs, uiState.playbackSpeed)
            if (!uiState.isPlaying || uiState.currentlyPlayingRecord?.id != record.id) {
                viewModel.togglePlayRecord(record)
            }
        },
        onShowMessage = { viewModel.showToast(it) }
    )
}

private fun buildEffectiveChaptersForExport(
    aiChapters: List<ChapterMarker>,
    manualMarkers: List<Long>,
    durationMs: Long,
    customTitles: Map<Long, String>
): List<ChapterMarker> {
    val base = if (aiChapters.isNotEmpty()) {
        aiChapters
    } else if (manualMarkers.isNotEmpty() && durationMs > 0L) {
        val pts = (listOf(0L) + manualMarkers.filter { it in 1L until durationMs }.sorted() + listOf(durationMs)).distinct()
        pts.zipWithNext().mapIndexed { idx, (start, end) ->
            ChapterMarker(index = idx + 1, startMs = start, endMs = end, title = "Part ${idx + 1}")
        }
    } else {
        emptyList()
    }
    return base.map { ch ->
        val custom = customTitles[ch.startMs]
        if (!custom.isNullOrBlank()) ch.copy(title = custom) else ch
    }
}

@Composable
internal fun StudioLibraryPane(
    records: List<AudioEntity>,
    playlists: List<PlaylistWithTracks>,
    uiState: StudioUiState,
    bottomClearance: Dp,
    libraryStats: LibraryComputedStats? = null,
    selectedRecordId: Long? = null,
    viewModel: ExtractionViewModel,
    onSafeStartChooser: (Intent, String) -> Unit,
    onOpenZenPlayerForRecord: (AudioEntity) -> Unit = { viewModel.openDetailRecord(it) },
    modifier: Modifier = Modifier
) {
    val allBookmarks by viewModel.allBookmarks.collectAsStateWithLifecycle()
    LibraryScreen(
        records = records,
        currentlyPlayingId = uiState.currentlyPlayingRecord?.id,
        isPlaying = uiState.isPlaying,
        playbackProgress = uiState.playbackProgress,
        bottomClearance = bottomClearance,
        selectedRecordId = selectedRecordId,
        bookmarks = allBookmarks,
        onOpenSearchMatch = { rec, tsMs -> viewModel.openRecordAtTimestamp(rec, tsMs) },
        onSelectRecord = { viewModel.openDetailRecord(it) },
        onTogglePlay = { viewModel.togglePlayRecord(it) },
        onToggleFavorite = { record, fav -> viewModel.toggleFavorite(record, fav) },
        onShare = { record ->
            viewModel.createShareIntentSafe(record).onSuccess { intent ->
                onSafeStartChooser(intent, "Share Audio")
            }
        },
        onExportToMusic = { viewModel.exportToMusic(it) },
        onDelete = { viewModel.deleteRecordWithUndo(it) },
        onBatchFavorite = { ids, fav -> viewModel.batchSetFavorite(ids, fav) },
        onBatchExportToMusic = { ids -> viewModel.batchExportToMusic(ids) },
        onBatchDelete = { ids -> viewModel.requestConfirmation(ConfirmationAction.BatchDelete(ids)) },
        onNavigateToConvert = { viewModel.setActiveTab(Tab.CONVERT) },
        onCleanDuplicates = { viewModel.requestCleanDuplicates() },
        onBatchShareZip = { ids ->
            viewModel.getBatchZipBundleIntent(ids) { shareIntent ->
                onSafeStartChooser(shareIntent, "Share Audio Archive")
            }
        },
        onBatchMerge = { ids -> viewModel.openMergeSheetForLibrary(ids) },
        onBatchTagAndCollection = { ids, col, artist, album, genre ->
            viewModel.batchUpdateCollectionAndTags(ids, col, artist, album, genre)
        },
        onBatchSetVersionTag = { ids, versionTag ->
            viewModel.batchSetVersionTags(ids, versionTag)
        },
        onBatchApplyMetadataCleanup = { items ->
            viewModel.batchApplyMetadataCleanup(items)
        },
        playlists = playlists,
        onCreatePlaylist = { name, desc, ids -> viewModel.createPlaylist(name, desc, ids) },
        onRenamePlaylist = { pl, name, desc -> viewModel.renamePlaylist(pl, name, desc) },
        onDeletePlaylist = { id -> viewModel.deletePlaylist(id) },
        onAddTracksToPlaylist = { plId, ids -> viewModel.addTracksToPlaylist(plId, ids) },
        onRemoveTrackFromPlaylist = { plId, trackId -> viewModel.removeTrackFromPlaylist(plId, trackId) },
        onMoveTrackInPlaylist = { plId, fromIdx, toIdx -> viewModel.moveTrackInPlaylist(plId, fromIdx, toIdx) },
        onPlayPlaylist = { pl -> viewModel.playPlaylist(pl) },
        onPlayTracks = { tracks, shuffle -> viewModel.playTracks(tracks, shuffle) },
        onBatchCleanPodcast = { ids -> viewModel.batchCleanPodcast(ids) },
        onBatchSplit = { ids -> viewModel.openBatchSplitSheet(ids) },
        onBatchAudiograms = { ids -> viewModel.enqueueBatchAudiograms(ids) },
        onBatchTranscode = { ids -> viewModel.openBatchTranscodeSheet(ids) },
        onBatchCompare = { ids -> viewModel.openTrackCompare(ids) },
        onExportRss = { title, tracks -> viewModel.openRssDialog(title, tracks) },
        customSmartRules = uiState.customSmartRules,
        onAddCustomSmartRule = { rule -> viewModel.addCustomSmartRule(rule) },
        onDeleteCustomSmartRule = { ruleId -> viewModel.deleteCustomSmartRule(ruleId) },
        searchFocusSignal = uiState.searchFocusSignal,
        onPlayNext = { record -> viewModel.playNext(record) },
        onAddToQueue = { record -> viewModel.addToPlaybackQueue(record) },
        aiBusyTrackId = uiState.aiBusyTrackId,
        aiQueuedTrackIds = uiState.aiQueuedTrackIds,
        aiStatusMessage = uiState.aiStatusMessage,
        onCancelAi = { viewModel.cancelAiJob() },
        libraryStats = libraryStats,
        trackNotes = uiState.trackNotes,
        trackVersionTags = uiState.trackVersionTags,
        onBatchExportRss = { ids ->
            val selected = records.filter { it.id in ids }
            viewModel.openRssDialog("Selected Tracks", selected)
        },
        onOpenComparePair = { a, b -> viewModel.openTrackComparePair(a, b) },
        onSetLibraryViewMode = { mode ->
            viewModel.updateCustomization { it.copy(libraryViewMode = mode) }
        },
        onOpenZenPlayerForRecord = onOpenZenPlayerForRecord,
        modifier = modifier
    )
}

@Composable
internal fun EmptyDetailPanePlaceholder(
    libraryCount: Int = 0,
    totalDurationMs: Long = 0L,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        GroupedCard(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            elevated = true
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
                ) {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val previewPainter = if (androidx.compose.ui.platform.LocalInspectionMode.current) {
                        painterResource(id = R.drawable.img_detail_placeholder_console)
                    } else {
                        null
                    }
                    val req = remember(context) {
                        coil.request.ImageRequest.Builder(context)
                            .data(R.drawable.img_detail_placeholder_console)
                            .crossfade(180)
                            .build()
                    }
                    coil.compose.AsyncImage(
                        model = req,
                        contentDescription = "Minimal brushed aluminum audio console knobs",
                        placeholder = previewPainter,
                        error = previewPainter,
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
                                        c.background.copy(alpha = if (c.isDark) 0.42f else 0.10f)
                                    )
                                )
                            )
                    )
                }
                Text(
                    text = "Select an Audio Track",
                    style = StudioType.title,
                    color = c.label,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Choose any track from your library to play, trim audio, sync lyrics, or export bundles.",
                    style = StudioType.subhead,
                    color = c.labelSecondary,
                    textAlign = TextAlign.Center
                )
                if (libraryCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(Studio.pill)
                            .background(c.accentSoft)
                            .border(0.75.dp, c.accent.copy(alpha = 0.30f), Studio.pill)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "$libraryCount track${if (libraryCount == 1) "" else "s"} • ${AudioRepository.formatDuration(totalDurationMs)} total",
                            style = StudioType.mono,
                            color = c.accent
                        )
                    }
                }
            }
        }
    }
}
