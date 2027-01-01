package com.example.ui.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import com.example.ai.AiTrackInsights
import com.example.ai.CoverArtStyle
import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.data.CoverHistoryEntry
import com.example.domain.EditHistoryStack
import com.example.domain.EditSnapshot
import com.example.domain.OutputFormat
import com.example.dsp.ChapterMarker
import com.example.dsp.ClarityDynamicsState
import com.example.dsp.EqualizerState
import com.example.dsp.GainEnvelopeConfig
import com.example.ui.RepeatMode
import com.example.ui.TextImportTarget
import com.example.ui.components.AnimatedPlayingEqualizerBars
import com.example.ui.components.Hairline
import com.example.ui.components.KaraokeLyricsView
import com.example.ui.components.SleepTimerChip
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioProgress
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

enum class DetailTab(val label: String) {
    PLAYER("Player"),
    TRIM("Trim & Chapters"),
    TEXT("Lyrics & Text"),
    INFO("Export & Tags")
}

@Composable
fun AudioDetailScreen(
    record: AudioEntity,
    isPlaying: Boolean,
    isBusy: Boolean,
    playbackProgress: Float,
    currentPositionMs: Long,
    playbackSpeed: Float,
    bottomClearance: Dp,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSkip: (Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onToggleFavorite: (Boolean) -> Unit,
    onTrimAndSave: (startMs: Long, endMs: Long) -> Unit,
    onUpdateTranscript: (String) -> Unit,
    onUpdateLyrics: (String) -> Unit,
    onUpdateMetadata: (title: String, artist: String, album: String, genre: String, collectionName: String) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onSetRingtone: () -> Unit,
    onTranscodeFormat: (OutputFormat) -> Unit,
    onShareZipBundle: () -> Unit,
    onStartWifiShare: () -> Unit,
    onExportToMusic: () -> Unit,
    onShare: () -> Unit,
    onBack: () -> Unit,
    sleepTimerRemainingSeconds: Long? = null,
    showBackButton: Boolean = true,
    canSkipPrevious: Boolean = false,
    canSkipNext: Boolean = false,
    autoPlayNext: Boolean = true,
    isTrimPreviewPlaying: Boolean = false,
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onToggleAutoPlayNext: () -> Unit = {},
    onToggleTrimPreview: (startMs: Long, endMs: Long) -> Unit = { _, _ -> },
    onUpdateCoverArt: (Uri?) -> Unit = {},
    onImportText: (TextImportTarget) -> Unit = {},
    onExportLyrics: (String) -> Unit = {},
    onExportTranscript: (String) -> Unit = {},
    playbackPitch: Float = 1.0f,
    isShuffleEnabled: Boolean = false,
    repeatMode: RepeatMode = RepeatMode.OFF,
    onPitchChange: (Float) -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    abLoopStartMs: Long? = null,
    abLoopEndMs: Long? = null,
    isAbLoopEnabled: Boolean = false,
    onSetAbLoopStart: () -> Unit = {},
    onSetAbLoopEnd: () -> Unit = {},
    onToggleAbLoop: () -> Unit = {},
    onClearAbLoop: () -> Unit = {},
    manualSplitMarkersMs: List<Long> = emptyList(),
    onAddSplitMarker: (Long) -> Unit = {},
    onRemoveSplitMarker: (Long) -> Unit = {},
    onClearSplitMarkers: () -> Unit = {},
    onSplitChapters: (List<ChapterMarker>) -> Unit = {},
    onExportChaptersCue: (List<ChapterMarker>) -> Unit = {},
    onExportChaptersSrt: (List<ChapterMarker>) -> Unit = {},
    onGenerateSpeechCues: () -> Unit = {},
    onBakePlaybackEffects: () -> Unit = {},
    hasActiveFx: Boolean = false,
    spectrumBands: List<Float> = emptyList(),
    bookmarks: List<BookmarkEntity> = emptyList(),
    equalizerState: EqualizerState = EqualizerState(),
    masteringCompress: Boolean = false,
    masteringVocalRemover: Boolean = false,
    onAddBookmark: (String) -> Unit = {},
    onDeleteBookmark: (Long) -> Unit = {},
    onMasteringCompressChange: (Boolean) -> Unit = {},
    onMasteringVocalRemoverChange: (Boolean) -> Unit = {},
    onMasterCleanPodcast: () -> Unit = {},
    onRunQuickMaster: (com.example.domain.QuickMasterPreset) -> Unit = {},
    onCreateRingtoneClip: (startMs: Long, endMs: Long, applyFade: Boolean, setAsRingtone: Boolean) -> Unit = { _, _, _, _ -> },
    aiBusyTrackId: Long? = null,
    aiStreamingTranscript: String? = null,
    aiStatusMessage: String? = null,
    aiErrorMessage: String? = null,
    aiInsights: AiTrackInsights? = null,
    onStartAiTranscription: () -> Unit = {},
    onGenerateAiSyncedLrc: () -> Unit = {},
    onAnalyzeAiInsights: () -> Unit = {},
    onApplyAiInsights: (AiTrackInsights) -> Unit = {},
    onCancelAiJob: () -> Unit = {},
    aiCoverBusyTrackId: Long? = null,
    aiCoverErrorMessage: String? = null,
    coverHistory: List<CoverHistoryEntry> = emptyList(),
    onSelectCoverHistory: (CoverHistoryEntry) -> Unit = {},
    onDeleteCoverHistory: (CoverHistoryEntry) -> Unit = {},
    onGenerateAiCoverArt: (style: CoverArtStyle, customPrompt: String, useProModel: Boolean, remixExisting: Boolean) -> Unit = { _, _, _, _ -> },
    onCancelAiCoverJob: () -> Unit = {},
    onExportAudiogram: () -> Unit = {},
    onOpenAudiogramForRange: ((Long, Long) -> Unit)? = null,
    scrubAuditionEnabled: Boolean = false,
    onToggleScrubAudition: (Boolean) -> Unit = {},
    onScrubAudition: ((Float) -> Unit)? = null,
    onScrubEnd: (() -> Unit)? = null,
    gainEnvelope: GainEnvelopeConfig = GainEnvelopeConfig(),
    onUpdateGainEnvelope: (GainEnvelopeConfig) -> Unit = {},
    masteringBypassActive: Boolean = false,
    onToggleMasteringBypass: () -> Unit = {},
    clarityDynamics: ClarityDynamicsState = ClarityDynamicsState(),
    onEmbedChaptersInMp3: (List<ChapterMarker>) -> Unit = {},
    chapterTitles: Map<Long, String> = emptyMap(),
    onRenameChapter: (markerMs: Long, title: String) -> Unit = { _, _ -> },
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
    savedPhraseLoops: List<com.example.domain.SavedPhraseLoop> = emptyList(),
    onSavePhraseLoop: (com.example.domain.SavedPhraseLoop) -> Unit = {},
    onDeletePhraseLoop: (String) -> Unit = {},
    onApplyPracticeLoop: (startMs: Long, endMs: Long, speed: Float) -> Unit = { _, _, _ -> },
    onPausePlayback: () -> Unit = {},
    onResumePlayback: () -> Unit = {},
    onOpenZenPlayer: (() -> Unit)? = null,
    onOpenQuoteCard: (() -> Unit)? = null,
    onAuditionSoundbite: (Long, Long) -> Unit = { s, _ ->
        val dur = record.durationMs.coerceAtLeast(1L)
        onSeek((s.toFloat() / dur.toFloat()).coerceIn(0f, 1f))
    },
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = showBackButton) { onBack() }
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val reduceTransparency = LocalReduceTransparency.current
    val haptic = LocalHapticFeedback.current
    var activeTab by remember { mutableStateOf(DetailTab.PLAYER) }
    val listState = rememberLazyListState()
    val isHeaderScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 10
        }
    }
    val headerBackdrop by animateColorAsState(
        targetValue = when {
            !isHeaderScrolled -> Color.Transparent
            reduceTransparency -> c.surface
            else -> c.glass.copy(alpha = if (c.isDark) 0.78f else 0.88f)
        },
        animationSpec = tween(if (reduceMotion) 0 else 180),
        label = "detail_header_bg"
    )

    // Whole-track non-destructive Undo/Redo history across trim, envelope, chapters, tags, and text
    val editHistory = remember(record.id) { EditHistoryStack() }
    var historyVersion by remember(record.id) { mutableIntStateOf(0) }
    var trimStartMs by remember(record.id, record.durationMs) { mutableLongStateOf(0L) }
    var trimEndMs by remember(record.id, record.durationMs) { mutableLongStateOf(record.durationMs.coerceAtLeast(0L)) }
    var lastTrimCommittedMs by remember(record.id) { mutableLongStateOf(0L) }
    var lastTrimCommittedEndMs by remember(record.id, record.durationMs) { mutableLongStateOf(record.durationMs.coerceAtLeast(0L)) }

    fun snapshotFor(
        label: String,
        tStart: Long = trimStartMs,
        tEnd: Long = trimEndMs,
        env: GainEnvelopeConfig = gainEnvelope,
        markers: List<Long> = manualSplitMarkersMs,
        title: String = record.title,
        artist: String = record.artist,
        album: String = record.album,
        genre: String = record.genre,
        collection: String = record.collectionName,
        transcript: String = record.transcriptText,
        lyrics: String = record.lyricsText
    ) = EditSnapshot(
        actionLabel = label,
        trimStartMs = tStart,
        trimEndMs = tEnd,
        envelope = env,
        chapterMarkersMs = markers.sorted(),
        title = title,
        artist = artist,
        album = album,
        genre = genre,
        collection = collection,
        transcriptText = transcript,
        lyricsText = lyrics
    )

    LaunchedEffect(record.id) {
        trimStartMs = 0L
        trimEndMs = record.durationMs.coerceAtLeast(0L)
        lastTrimCommittedMs = 0L
        lastTrimCommittedEndMs = trimEndMs
        editHistory.reset(snapshotFor("Initial", tStart = 0L, tEnd = trimEndMs))
        historyVersion++
    }

    fun pushEdit(next: EditSnapshot) {
        editHistory.push(next)
        historyVersion++
    }

    fun applySnapshot(snap: EditSnapshot) {
        val dur = record.durationMs.coerceAtLeast(0L)
        trimStartMs = snap.trimStartMs.coerceIn(0L, dur)
        trimEndMs = snap.trimEndMs.coerceIn(trimStartMs, dur)
        lastTrimCommittedMs = trimStartMs
        lastTrimCommittedEndMs = trimEndMs
        if (snap.envelope != gainEnvelope) onUpdateGainEnvelope(snap.envelope)
        if (snap.chapterMarkersMs != manualSplitMarkersMs.sorted()) {
            onClearSplitMarkers()
            snap.chapterMarkersMs.forEach { onAddSplitMarker(it) }
        }
        if (snap.title != record.title || snap.artist != record.artist ||
            snap.album != record.album || snap.genre != record.genre ||
            snap.collection != record.collectionName
        ) {
            onUpdateMetadata(snap.title, snap.artist, snap.album, snap.genre, snap.collection)
        }
        if (snap.transcriptText != record.transcriptText) onUpdateTranscript(snap.transcriptText)
        if (snap.lyricsText != record.lyricsText) onUpdateLyrics(snap.lyricsText)
    }

    val effectiveChapterMarkers = remember(aiInsights?.chapters, manualSplitMarkersMs, record.durationMs, chapterTitles) {
        val aiChaps = aiInsights?.chapters.orEmpty()
        val base = if (aiChaps.isNotEmpty()) {
            aiChaps
        } else if (manualSplitMarkersMs.isNotEmpty() && record.durationMs > 0L) {
            val pts = (listOf(0L) + manualSplitMarkersMs.filter { it in 1L until record.durationMs }.sorted() + listOf(record.durationMs)).distinct()
            pts.zipWithNext().mapIndexed { idx, (start, end) ->
                ChapterMarker(index = idx + 1, startMs = start, endMs = end, title = "Part ${idx + 1}")
            }
        } else {
            emptyList()
        }
        base.map { ch ->
            val custom = chapterTitles[ch.startMs]
            if (!custom.isNullOrBlank()) ch.copy(title = custom) else ch
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        BlurredArtworkBackdrop(albumArtUri = record.albumArtUri)
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
        DetailHeaderBar(
            record = record,
            isPlaying = isPlaying,
            showBackButton = showBackButton,
            sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
            activeTab = activeTab,
            headerBackdrop = headerBackdrop,
            showEditBar = historyVersion >= 0 && (editHistory.canUndo || editHistory.canRedo),
            canUndo = editHistory.canUndo,
            undoLabel = editHistory.undoLabel,
            canRedo = editHistory.canRedo,
            onBack = onBack,
            onOpenSleepTimer = onOpenSleepTimer,
            onOpenEqualizer = onOpenEqualizer,
            onToggleFavorite = onToggleFavorite,
            onSelectTab = { activeTab = it },
            onUndo = {
                editHistory.undo()?.let { snap ->
                    historyVersion++
                    applySnapshot(snap)
                    onShowMessage("Undid edit")
                }
            },
            onRedo = {
                editHistory.redo()?.let { snap ->
                    historyVersion++
                    applySnapshot(snap)
                    onShowMessage("Redid edit")
                }
            }
        )

        if (isHeaderScrolled) {
            Hairline()
        }

        if (isBusy) {
            StudioProgress(
                fraction = null,
                modifier = Modifier.padding(horizontal = Studio.screenPadding, vertical = 4.dp)
            )
        }

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                if (reduceMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    fadeIn(tween(160)) togetherWith fadeOut(tween(110))
                }
            },
            label = "detail_tab_transition",
            modifier = Modifier.fillMaxSize()
        ) { currentTab ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = Studio.screenPadding)
                    .testTag("detail_content_list"),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = bottomClearance + 28.dp)
            ) {
                when (currentTab) {
                    DetailTab.PLAYER -> {
                        item {
                            DetailPlayerSection(
                                record = record,
                                isPlaying = isPlaying,
                                playbackProgress = playbackProgress,
                                currentPositionMs = currentPositionMs,
                                playbackSpeed = playbackSpeed,
                                playbackPitch = playbackPitch,
                                canSkipPrevious = canSkipPrevious,
                                canSkipNext = canSkipNext,
                                autoPlayNext = autoPlayNext,
                                isShuffleEnabled = isShuffleEnabled,
                                repeatMode = repeatMode,
                                abLoopStartMs = abLoopStartMs,
                                abLoopEndMs = abLoopEndMs,
                                isAbLoopEnabled = isAbLoopEnabled,
                                onTogglePlay = onTogglePlay,
                                onSeek = onSeek,
                                onSkip = onSkip,
                                onSkipPrevious = onSkipPrevious,
                                onSkipNext = onSkipNext,
                                onToggleAutoPlayNext = onToggleAutoPlayNext,
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeat = onCycleRepeat,
                                onOpenQueue = onOpenQueue,
                                onSpeedChange = onSpeedChange,
                                onPitchChange = onPitchChange,
                                onOpenEqualizer = onOpenEqualizer,
                                onSetAbLoopStart = onSetAbLoopStart,
                                onSetAbLoopEnd = onSetAbLoopEnd,
                                onToggleAbLoop = onToggleAbLoop,
                                onClearAbLoop = onClearAbLoop,
                                spectrumBands = spectrumBands,
                                bookmarks = bookmarks,
                                onAddBookmark = onAddBookmark,
                                onDeleteBookmark = onDeleteBookmark,
                                hasActiveFx = hasActiveFx,
                                masteringBypassActive = masteringBypassActive,
                                onToggleMasteringBypass = onToggleMasteringBypass,
                                equalizerState = equalizerState,
                                masteringCompress = masteringCompress,
                                scrubAuditionEnabled = scrubAuditionEnabled,
                                onToggleScrubAudition = onToggleScrubAudition,
                                onScrubAudition = onScrubAudition,
                                onScrubEnd = onScrubEnd,
                                onOpenZenPlayer = onOpenZenPlayer,
                                onShowMessage = onShowMessage
                            )
                        }

                        if (record.lyricsText.isNotBlank()) {
                            item {
                                KaraokeLyricsView(
                                    lyricsText = record.lyricsText,
                                    currentPositionMs = currentPositionMs,
                                    onSeekToTime = { timeMs ->
                                        val fraction = if (record.durationMs > 0) {
                                            timeMs.toFloat() / record.durationMs.toFloat()
                                        } else 0f
                                        onSeek(fraction)
                                    }
                                )
                            }
                        }

                        item {
                            PracticeLoopAndBpmCard(
                                recordId = record.id,
                                durationMs = record.durationMs,
                                currentPositionMs = currentPositionMs,
                                isPlaying = isPlaying,
                                abLoopStartMs = abLoopStartMs,
                                abLoopEndMs = abLoopEndMs,
                                savedLoops = savedPhraseLoops,
                                onSaveLoop = onSavePhraseLoop,
                                onDeleteLoop = onDeletePhraseLoop,
                                onApplyLoop = onApplyPracticeLoop,
                                onClearLoop = onClearAbLoop,
                                onPausePlayback = onPausePlayback,
                                onResumePlayback = onResumePlayback
                            )
                        }

                        item {
                            SoundbiteFinderCard(
                                waveform = record.waveformList,
                                durationMs = record.durationMs,
                                lyricsText = record.lyricsText,
                                transcriptText = record.transcriptText,
                                onAuditionRange = onAuditionSoundbite,
                                onOpenAudiogram = { s, e ->
                                    onOpenAudiogramForRange?.invoke(s, e) ?: onExportAudiogram()
                                }
                            )
                        }

                        if (onOpenQuoteCard != null) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(c.accentSoft)
                                        .clickable { onOpenQuoteCard() }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .testTag("detail_open_quote_card_btn"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "Create Editorial Quote Card PNG",
                                        style = StudioType.subhead,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.accent
                                    )
                                }
                            }
                        }
                    }
                    DetailTab.TRIM -> {
                        item {
                            DetailTrimChaptersSection(
                                record = record,
                                isBusy = isBusy,
                                playbackProgress = playbackProgress,
                                currentPositionMs = currentPositionMs,
                                isTrimPreviewPlaying = isTrimPreviewPlaying,
                                manualSplitMarkersMs = manualSplitMarkersMs,
                                bookmarks = bookmarks,
                                onSeek = onSeek,
                                onToggleTrimPreview = onToggleTrimPreview,
                                onTrimAndSave = onTrimAndSave,
                                onAddSplitMarker = { pos ->
                                    pushEdit(snapshotFor("Add marker", markers = (manualSplitMarkersMs + pos).distinct().sorted()))
                                    onAddSplitMarker(pos)
                                },
                                onRemoveSplitMarker = { pos ->
                                    pushEdit(snapshotFor("Remove marker", markers = manualSplitMarkersMs.filterNot { it == pos }))
                                    onRemoveSplitMarker(pos)
                                },
                                onClearSplitMarkers = {
                                    pushEdit(snapshotFor("Clear markers", markers = emptyList()))
                                    onClearSplitMarkers()
                                },
                                onSplitChapters = onSplitChapters,
                                onExportChaptersCue = onExportChaptersCue,
                                onExportChaptersSrt = onExportChaptersSrt,
                                gainEnvelope = gainEnvelope,
                                onGainEnvelopeChange = { nextEnv ->
                                    pushEdit(snapshotFor("Envelope", env = nextEnv))
                                    onUpdateGainEnvelope(nextEnv)
                                },
                                trimStartMs = trimStartMs,
                                trimEndMs = trimEndMs,
                                onTrimRangeChange = { nextStart, nextEnd ->
                                    val dur = record.durationMs.coerceAtLeast(0L)
                                    val clampedStart = nextStart.coerceIn(0L, dur)
                                    val clampedEnd = nextEnd.coerceIn(clampedStart, dur)
                                    trimStartMs = clampedStart
                                    trimEndMs = clampedEnd
                                    val deltaStart = kotlin.math.abs(clampedStart - lastTrimCommittedMs)
                                    val deltaEnd = kotlin.math.abs(clampedEnd - lastTrimCommittedEndMs)
                                    if (deltaStart >= 100L || deltaEnd >= 100L) {
                                        lastTrimCommittedMs = clampedStart
                                        lastTrimCommittedEndMs = clampedEnd
                                        pushEdit(snapshotFor("Trim", tStart = clampedStart, tEnd = clampedEnd))
                                    }
                                },
                                chapterTitles = chapterTitles,
                                onRenameChapter = onRenameChapter
                            )
                        }
                    }
                    DetailTab.TEXT -> {
                        item {
                            DetailTextAiSection(
                                record = record,
                                isBusy = isBusy,
                                currentPositionMs = currentPositionMs,
                                aiBusyTrackId = aiBusyTrackId,
                                aiStreamingTranscript = aiStreamingTranscript,
                                aiStatusMessage = aiStatusMessage,
                                aiErrorMessage = aiErrorMessage,
                                aiInsights = aiInsights,
                                onStartAiTranscription = onStartAiTranscription,
                                onGenerateAiSyncedLrc = onGenerateAiSyncedLrc,
                                onAnalyzeAiInsights = onAnalyzeAiInsights,
                                onApplyAiInsights = onApplyAiInsights,
                                onCancelAiJob = onCancelAiJob,
                                onUpdateTranscript = { next ->
                                    pushEdit(snapshotFor("Transcript", transcript = next))
                                    onUpdateTranscript(next)
                                },
                                onUpdateLyrics = { next ->
                                    pushEdit(snapshotFor("Lyrics", lyrics = next))
                                    onUpdateLyrics(next)
                                },
                                onImportText = onImportText,
                                onExportLyrics = onExportLyrics,
                                onExportTranscript = onExportTranscript,
                                onGenerateSpeechCues = onGenerateSpeechCues
                            )
                        }
                        item {
                            DetailCueEditorSection(
                                record = record,
                                bookmarks = bookmarks,
                                chapters = aiInsights?.chapters.orEmpty(),
                                isBusy = isBusy,
                                onSeekToMs = { targetMs ->
                                    if (record.durationMs > 0L) {
                                        onSeek((targetMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f))
                                    }
                                },
                                onExportClipSegment = { startMs, endMs ->
                                    onTrimAndSave(startMs, endMs)
                                },
                                onUpdateTranscript = { next ->
                                    pushEdit(snapshotFor("Transcript", transcript = next))
                                    onUpdateTranscript(next)
                                },
                                onExportSrtContent = onExportTranscript
                            )
                        }
                    }
                    DetailTab.INFO -> {
                        item {
                            DetailInfoExportSection(
                                record = record,
                                isBusy = isBusy,
                                hasActiveFx = hasActiveFx,
                                playbackSpeed = playbackSpeed,
                                playbackPitch = playbackPitch,
                                masteringCompress = masteringCompress,
                                masteringVocalRemover = masteringVocalRemover,
                                onMasteringCompressChange = onMasteringCompressChange,
                                onMasteringVocalRemoverChange = onMasteringVocalRemoverChange,
                                onUpdateCoverArt = onUpdateCoverArt,
                                aiCoverBusyTrackId = aiCoverBusyTrackId,
                                aiCoverErrorMessage = aiCoverErrorMessage,
                                coverHistory = coverHistory,
                                onSelectCoverHistory = onSelectCoverHistory,
                                onDeleteCoverHistory = onDeleteCoverHistory,
                                onGenerateAiCoverArt = onGenerateAiCoverArt,
                                onCancelAiCoverJob = onCancelAiCoverJob,
                                onUpdateMetadata = { title, artist, album, genre, col ->
                                    pushEdit(snapshotFor("Tags", title = title, artist = artist, album = album, genre = genre, collection = col))
                                    onUpdateMetadata(title, artist, album, genre, col)
                                },
                                onExportAudiogram = onExportAudiogram,
                                onSetRingtone = onSetRingtone,
                                onTranscodeFormat = onTranscodeFormat,
                                onBakePlaybackEffects = onBakePlaybackEffects,
                                onMasterCleanPodcast = onMasterCleanPodcast,
                                onShareZipBundle = onShareZipBundle,
                                onStartWifiShare = onStartWifiShare,
                                onExportToMusic = onExportToMusic,
                                onShare = onShare,
                                masteringBypassActive = masteringBypassActive,
                                onToggleMasteringBypass = onToggleMasteringBypass,
                                clarityDynamics = clarityDynamics,
                                hasGainEnvelope = gainEnvelope.hasActiveEnvelope,
                                chapters = effectiveChapterMarkers,
                                onEmbedChaptersInMp3 = onEmbedChaptersInMp3,
                                spatialReverb = spatialReverb,
                                onUpdateSpatialReverb = onUpdateSpatialReverb,
                                onExportPodcastRss = onExportPodcastRss,
                                trackNote = trackNote,
                                trackVersionTag = trackVersionTag,
                                onSaveNoteAndTag = onSaveNoteAndTag,
                                vocalRemoverStrength = vocalRemoverStrength,
                                onVocalRemoverStrengthChange = onVocalRemoverStrengthChange,
                                humNotchPreset = humNotchPreset,
                                onHumNotchPresetChange = onHumNotchPresetChange,
                                onRemoveDeadAir = onRemoveDeadAir,
                                onSnapLoopToBpm = onSnapLoopToBpm,
                                currentPositionMs = currentPositionMs,
                                onRunQuickMaster = onRunQuickMaster,
                                onCreateRingtoneClip = onCreateRingtoneClip,
                                onShowMessage = onShowMessage
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
