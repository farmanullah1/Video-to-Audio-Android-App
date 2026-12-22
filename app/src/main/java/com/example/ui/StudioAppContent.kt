package com.example.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.PlaylistWithTracks
import com.example.dsp.ChapterMarker
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.AnimatedPlayingEqualizerBars
import com.example.ui.components.GroupedCard
import com.example.ui.components.SleepTimerChip
import com.example.ui.components.SpectrumVisualizer
import com.example.ui.components.StudioProgress
import com.example.ui.components.Tab
import com.example.ui.library.AudioDetailScreen
import com.example.ui.library.LibraryComputedStats
import com.example.ui.library.LibraryScreen
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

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
    onSafeStartChooser: (Intent, String) -> Unit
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
    val hasActiveFx = kotlin.math.abs(uiState.playbackSpeed - 1.0f) > 0.01f ||
        kotlin.math.abs(uiState.playbackPitch - 1.0f) > 0.01f ||
        uiState.masteringCompress ||
        (uiState.masteringVocalRemover && record.channels >= 2) ||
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
            viewModel.getZipBundleIntent(record) { shareIntent ->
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
        onShowMessage = { viewModel.showToast(it) }
    )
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
        searchFocusSignal = uiState.searchFocusSignal,
        onPlayNext = { record -> viewModel.playNext(record) },
        onAddToQueue = { record -> viewModel.addToPlaybackQueue(record) },
        aiBusyTrackId = uiState.aiBusyTrackId,
        aiQueuedTrackIds = uiState.aiQueuedTrackIds,
        aiStatusMessage = uiState.aiStatusMessage,
        onCancelAi = { viewModel.cancelAiJob() },
        libraryStats = libraryStats,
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
                        .height(168.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(0.75.dp, c.glassStroke, RoundedCornerShape(16.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_detail_placeholder_console),
                        contentDescription = "Studio audio console artwork",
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
                                        c.background.copy(alpha = if (c.isDark) 0.45f else 0.12f)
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

@Composable
internal fun FloatingMiniPlayerPill(
    record: AudioEntity,
    isPlaying: Boolean,
    progress: Float,
    spectrumBands: List<Float>,
    sleepTimerRemainingSeconds: Long?,
    reduceTransparency: Boolean,
    canSkipNext: Boolean = false,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenDetail: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val pillShape = Studio.pill

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Studio.screenPadding, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        val compactPill = maxWidth < 380.dp
        val activeSleepTimerSeconds = sleepTimerRemainingSeconds?.takeIf { it > 0L }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = if (c.isDark) 12.dp else 8.dp,
                    shape = pillShape,
                    spotColor = c.accent.copy(alpha = if (c.isDark) 0.25f else 0.14f)
                )
                .glass(
                    shape = pillShape,
                    opaque = reduceTransparency,
                    accentTint = if (isPlaying) c.accent else null,
                    elevated = true
                )
                .clickable { onOpenDetail() }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AlbumCoverArt(
                        albumArtUri = record.albumArtUri,
                        title = record.title,
                        size = 40.dp,
                        cornerRadius = 11.dp
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    ) {
                        Text(
                            text = record.title,
                            style = StudioType.subhead,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${record.format.uppercase()} • ${record.artist}",
                                style = StudioType.caption,
                                color = c.labelSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (compactPill && activeSleepTimerSeconds != null) {
                                Row(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .background(c.accentSoft)
                                        .border(0.75.dp, c.accent.copy(alpha = 0.35f), CircleShape)
                                        .clickable(onClick = onOpenSleepTimer)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bedtime,
                                        contentDescription = "Active sleep timer",
                                        tint = c.accent,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Text(
                                        text = AudioRepository.formatDuration(activeSleepTimerSeconds * 1000L),
                                        style = StudioType.mono,
                                        color = c.accent
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (!compactPill && activeSleepTimerSeconds != null) {
                        SleepTimerChip(
                            remainingSeconds = activeSleepTimerSeconds,
                            onClick = onOpenSleepTimer
                        )
                    }
                    if (!compactPill) {
                        IconButton(
                            onClick = onOpenQueue,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = "Open Playback Queue",
                                tint = c.labelSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlay()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = c.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (!compactPill && canSkipNext) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSkipNext()
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Next Track",
                                tint = c.label,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss player",
                            tint = c.labelTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (isPlaying) {
                SpectrumVisualizer(
                    isPlaying = true,
                    bands = spectrumBands,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            } else {
                StudioProgress(
                    fraction = progress,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
internal fun TabletTransportBar(
    record: AudioEntity,
    isPlaying: Boolean,
    progress: Float,
    currentPositionMs: Long,
    sleepTimerRemainingSeconds: Long?,
    reduceTransparency: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    onTogglePlay: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenDetail: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(24.dp)
    val activeSleepTimerSeconds = sleepTimerRemainingSeconds?.takeIf { it > 0L }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Studio.screenPadding, vertical = 6.dp)
            .shadow(
                elevation = if (c.isDark) 14.dp else 8.dp,
                shape = shape,
                spotColor = c.accent.copy(alpha = if (c.isDark) 0.25f else 0.14f)
            )
            .glass(
                shape = shape,
                opaque = reduceTransparency,
                accentTint = if (isPlaying) c.accent else null,
                elevated = true
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("tablet_transport_bar"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left: Artwork & Track info (taps open/focus detail)
            Row(
                modifier = Modifier
                    .weight(0.38f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onOpenDetail)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AlbumCoverArt(
                    albumArtUri = record.albumArtUri,
                    title = record.title,
                    size = 42.dp,
                    cornerRadius = 11.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AnimatedPlayingEqualizerBars(
                            isPlaying = isPlaying,
                            tint = c.accent,
                            modifier = Modifier.size(width = 12.dp, height = 12.dp)
                        )
                        Text(
                            text = record.title,
                            style = StudioType.subhead,
                            fontWeight = FontWeight.SemiBold,
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${record.format.uppercase()} • ${record.artist}",
                        style = StudioType.caption,
                        color = c.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Center: Transport buttons + timecode
            Column(
                modifier = Modifier.weight(0.34f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipPrevious()
                        },
                        enabled = canSkipPrevious,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous Track",
                            tint = if (canSkipPrevious) c.label else c.labelTertiary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTogglePlay()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = c.accent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkipNext()
                        },
                        enabled = canSkipNext,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next Track",
                            tint = if (canSkipNext) c.label else c.labelTertiary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = "${AudioRepository.formatDuration(currentPositionMs)} / ${AudioRepository.formatDuration(record.durationMs)}",
                    style = StudioType.mono,
                    color = c.labelSecondary
                )
            }

            // Right: EQ, Queue, Sleep Timer & Dismiss
            Row(
                modifier = Modifier.weight(0.28f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenEqualizer()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Equalizer",
                        tint = c.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenQueue()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = "Open Playback Queue",
                        tint = c.labelSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (activeSleepTimerSeconds != null) {
                    SleepTimerChip(
                        remainingSeconds = activeSleepTimerSeconds,
                        onClick = onOpenSleepTimer
                    )
                } else {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenSleepTimer()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = "Sleep Timer",
                            tint = c.labelSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss player",
                        tint = c.labelTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        StudioProgress(
            fraction = progress,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        val skipHintSec = com.example.ui.theme.LocalStudioCustomization.current.clampedSkipIntervalSec
        Text(
            text = "Space Play/Pause  ·  ←/→ ±${skipHintSec}s  ·  Shift+←/→ Track  ·  L A–B Loop  ·  M Pause  ·  Ctrl+F Search",
            style = StudioType.caption,
            color = c.labelTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 1.dp)
        )
    }
}

