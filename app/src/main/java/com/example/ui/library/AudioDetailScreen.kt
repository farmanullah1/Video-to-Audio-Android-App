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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ai.AiTrackInsights
import com.example.ai.CoverArtStyle
import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.data.CoverHistoryEntry
import com.example.domain.OutputFormat
import com.example.dsp.ChapterMarker
import com.example.dsp.EqualizerState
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
    scrubAuditionEnabled: Boolean = false,
    onToggleScrubAudition: (Boolean) -> Unit = {},
    onScrubAudition: ((Float) -> Unit)? = null,
    onScrubEnd: (() -> Unit)? = null,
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

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBackdrop)
        ) {
            // Unified Top Bar with status-bar breathing gap
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Studio.topHeaderSpacing, start = 8.dp, end = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (showBackButton) {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = c.label
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (showBackButton) Arrangement.Center else Arrangement.Start
                ) {
                    if (isPlaying) {
                        AnimatedPlayingEqualizerBars(
                            isPlaying = true,
                            tint = c.accent,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(width = 14.dp, height = 14.dp)
                                .testTag("detail_playing_bars")
                        )
                    }
                    Text(
                        text = record.title,
                        style = StudioType.headline,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = if (showBackButton) TextAlign.Center else TextAlign.Start
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (sleepTimerRemainingSeconds != null && sleepTimerRemainingSeconds > 0L) {
                        SleepTimerChip(
                            remainingSeconds = sleepTimerRemainingSeconds,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenSleepTimer()
                            },
                            modifier = Modifier.testTag("active_sleep_timer_chip")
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
                                tint = c.labelSecondary
                            )
                        }
                    }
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
                            tint = c.accent
                        )
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFavorite(!record.favorite)
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (record.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (record.favorite) "Remove from Favorites" else "Add to Favorites",
                            tint = if (record.favorite) c.danger else c.labelSecondary
                        )
                    }
                }
            }

            // Horizontally Scrollable Pill Tabs (never wrap or clip)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                contentPadding = PaddingValues(horizontal = Studio.screenPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DetailTab.entries, key = { it.name }) { tab ->
                    StudioFilterChip(
                        label = tab.label,
                        selected = tab == activeTab,
                        onClick = { activeTab = tab },
                        modifier = Modifier.testTag("detail_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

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
                                equalizerState = equalizerState,
                                masteringCompress = masteringCompress,
                                scrubAuditionEnabled = scrubAuditionEnabled,
                                onToggleScrubAudition = onToggleScrubAudition,
                                onScrubAudition = onScrubAudition,
                                onScrubEnd = onScrubEnd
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
                                onAddSplitMarker = onAddSplitMarker,
                                onRemoveSplitMarker = onRemoveSplitMarker,
                                onClearSplitMarkers = onClearSplitMarkers,
                                onSplitChapters = onSplitChapters,
                                onExportChaptersCue = onExportChaptersCue,
                                onExportChaptersSrt = onExportChaptersSrt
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
                                onUpdateTranscript = onUpdateTranscript,
                                onUpdateLyrics = onUpdateLyrics,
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
                                onUpdateTranscript = onUpdateTranscript,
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
                                onUpdateMetadata = onUpdateMetadata,
                                onExportAudiogram = onExportAudiogram,
                                onSetRingtone = onSetRingtone,
                                onTranscodeFormat = onTranscodeFormat,
                                onBakePlaybackEffects = onBakePlaybackEffects,
                                onMasterCleanPodcast = onMasterCleanPodcast,
                                onShareZipBundle = onShareZipBundle,
                                onStartWifiShare = onStartWifiShare,
                                onExportToMusic = onExportToMusic,
                                onShare = onShare,
                                onShowMessage = onShowMessage
                            )
                        }
                    }
                }
            }
        }
    }
}
