package com.example.ui.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ai.AiTrackInsights
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.BookmarkEntity
import com.example.domain.OutputFormat
import com.example.dsp.ChapterMarker
import com.example.dsp.SilenceDetector
import com.example.engine.CapabilityProber
import com.example.text.LrcCodec
import com.example.ui.RepeatMode
import com.example.ui.TextImportTarget
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.KaraokeLyricsView
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SleepTimerChip
import com.example.ui.components.SpectrumVisualizer
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioSwitch
import com.example.ui.components.TextAction
import com.example.ui.components.WaveformScrubber
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import java.io.File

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
    masteringCompress: Boolean = false,
    masteringVocalRemover: Boolean = false,
    onAddBookmark: (String) -> Unit = {},
    onDeleteBookmark: (Long) -> Unit = {},
    onMasteringCompressChange: (Boolean) -> Unit = {},
    onMasteringVocalRemoverChange: (Boolean) -> Unit = {},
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
    onExportAudiogram: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = showBackButton) { onBack() }
    val c = Studio.colors
    var activeTab by remember { mutableStateOf(DetailTab.PLAYER) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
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
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_button")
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
            Text(
                text = record.title,
                style = StudioType.headline,
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (showBackButton) TextAlign.Center else TextAlign.Start,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (sleepTimerRemainingSeconds != null && sleepTimerRemainingSeconds > 0L) {
                    SleepTimerChip(
                        remainingSeconds = sleepTimerRemainingSeconds,
                        onClick = onOpenSleepTimer,
                        modifier = Modifier.testTag("active_sleep_timer_chip")
                    )
                } else {
                    IconButton(
                        onClick = onOpenSleepTimer,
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
                    onClick = onOpenEqualizer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Equalizer",
                        tint = c.accent
                    )
                }
                IconButton(
                    onClick = { onToggleFavorite(!record.favorite) },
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

        if (isBusy) {
            StudioProgress(
                fraction = null,
                modifier = Modifier.padding(horizontal = Studio.screenPadding, vertical = 4.dp)
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Studio.screenPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = bottomClearance + 28.dp)
        ) {
            when (activeTab) {
                DetailTab.PLAYER -> {
                    item {
                        PlayerSection(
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
                            onDeleteBookmark = onDeleteBookmark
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
                        TrimAndChaptersSection(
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
                        TextAndLyricsSection(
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
                }
                DetailTab.INFO -> {
                    item {
                        InfoAndExportSection(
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
                            onUpdateMetadata = onUpdateMetadata,
                            onExportAudiogram = onExportAudiogram,
                            onSetRingtone = onSetRingtone,
                            onTranscodeFormat = onTranscodeFormat,
                            onBakePlaybackEffects = onBakePlaybackEffects,
                            onShareZipBundle = onShareZipBundle,
                            onStartWifiShare = onStartWifiShare,
                            onExportToMusic = onExportToMusic,
                            onShare = onShare
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerSection(
    record: AudioEntity,
    isPlaying: Boolean,
    playbackProgress: Float,
    currentPositionMs: Long,
    playbackSpeed: Float,
    playbackPitch: Float,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    autoPlayNext: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    abLoopStartMs: Long?,
    abLoopEndMs: Long?,
    isAbLoopEnabled: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSkip: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleAutoPlayNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onOpenEqualizer: () -> Unit,
    onSetAbLoopStart: () -> Unit,
    onSetAbLoopEnd: () -> Unit,
    onToggleAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
    spectrumBands: List<Float>,
    bookmarks: List<BookmarkEntity>,
    onAddBookmark: (String) -> Unit,
    onDeleteBookmark: (Long) -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    var showBookmarkNoteDialog by remember { mutableStateOf(false) }
    var bookmarkNoteInput by remember { mutableStateOf("") }

    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                c.accent.copy(alpha = if (c.isDark) 0.22f else 0.12f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AlbumCoverArt(
                        albumArtUri = record.albumArtUri,
                        title = record.title,
                        size = 96.dp,
                        cornerRadius = 22.dp
                    )
                    SpectrumVisualizer(
                        isPlaying = isPlaying,
                        bands = spectrumBands
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = record.title,
                    style = StudioType.title,
                    color = c.label,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${record.artist} • ${record.album.ifBlank { record.genre }}",
                    style = StudioType.subhead,
                    color = c.labelSecondary,
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${record.format.uppercase()} • ${record.bitrateKbps} kbps • ${record.sampleRateHz / 1000} kHz",
                        style = StudioType.mono,
                        color = c.accent
                    )
                }
            }

            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WaveformScrubber(
                    waveform = record.waveformList,
                    progress = playbackProgress,
                    durationMs = record.durationMs,
                    onSeek = onSeek
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = AudioRepository.formatDuration(currentPositionMs),
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                    Text(
                        text = AudioRepository.formatDuration(record.durationMs),
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onSkipPrevious,
                    enabled = canSkipPrevious,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_skip_previous")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous Track",
                        tint = if (canSkipPrevious) c.label else c.labelTertiary,
                        modifier = Modifier.size(26.dp)
                    )
                }

                IconButton(
                    onClick = { onSkip(-10_000L) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FastRewind,
                        contentDescription = "Rewind 10s",
                        tint = c.label,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(c.accent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onTogglePlay()
                        }
                        .testTag("player_play_pause"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = { onSkip(10_000L) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = "Forward 10s",
                        tint = c.label,
                        modifier = Modifier.size(26.dp)
                    )
                }

                IconButton(
                    onClick = onSkipNext,
                    enabled = canSkipNext,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("player_skip_next")
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next Track",
                        tint = if (canSkipNext) c.label else c.labelTertiary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "SPEED",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary,
                        modifier = Modifier.width(44.dp)
                    )
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)) { speed ->
                            val active = playbackSpeed == speed
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .semantics {
                                        role = Role.RadioButton
                                        contentDescription = "Playback speed ${speed}x"
                                        stateDescription = if (active) "Selected" else "Not selected"
                                    }
                                    .clickable { onSpeedChange(speed) }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${speed}x",
                                    style = StudioType.mono,
                                    color = if (active) Color.White else c.label
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "PITCH",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary,
                        modifier = Modifier.width(44.dp)
                    )
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(listOf(0.8f, 0.9f, 1.0f, 1.1f, 1.25f)) { pitch ->
                            val active = playbackPitch == pitch
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .semantics {
                                        role = Role.RadioButton
                                        contentDescription = "Playback pitch ${pitch}x"
                                        stateDescription = if (active) "Selected" else "Not selected"
                                    }
                                    .clickable { onPitchChange(pitch) }
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                                    .testTag("pitch_chip_$pitch"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${pitch}x",
                                    style = StudioType.mono,
                                    color = if (active) Color.White else c.label
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (isShuffleEnabled) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (isShuffleEnabled) c.accent else c.separator, Studio.pill)
                            .semantics(mergeDescendants = true) {
                                role = Role.Switch
                                contentDescription = "Shuffle playback"
                                stateDescription = if (isShuffleEnabled) "On" else "Off"
                            }
                            .clickable { onToggleShuffle() }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("player_shuffle_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = null,
                            tint = if (isShuffleEnabled) Color.White else c.labelSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Shuffle",
                            style = StudioType.caption,
                            color = if (isShuffleEnabled) Color.White else c.labelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    val repeatActive = repeatMode != RepeatMode.OFF
                    val repeatText = when (repeatMode) {
                        RepeatMode.OFF -> "Off"
                        RepeatMode.ALL -> "All"
                        RepeatMode.ONE -> "One"
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (repeatActive) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (repeatActive) c.accent else c.separator, Studio.pill)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Repeat mode"
                                stateDescription = repeatText
                            }
                            .clickable { onCycleRepeat() }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("player_repeat_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = null,
                            tint = if (repeatActive) Color.White else c.labelSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = repeatText,
                            style = StudioType.caption,
                            color = if (repeatActive) Color.White else c.labelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (autoPlayNext) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (autoPlayNext) c.accent else c.separator, Studio.pill)
                            .semantics(mergeDescendants = true) {
                                role = Role.Switch
                                contentDescription = "Auto-play next track"
                                stateDescription = if (autoPlayNext) "On" else "Off"
                            }
                            .clickable { onToggleAutoPlayNext() }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("auto_play_next_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Auto",
                            style = StudioType.caption,
                            color = if (autoPlayNext) Color.White else c.labelSecondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.surfaceElevated)
                            .border(0.75.dp, c.separator, Studio.pill)
                            .clickable { onOpenQueue() }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("player_queue_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = "Open Playback Queue",
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.accentSoft)
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = "Open Equalizer"
                            }
                            .clickable { onOpenEqualizer() }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "EQ",
                            style = StudioType.caption,
                            color = c.accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // A–B Loop Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "A–B",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary,
                        modifier = Modifier.width(34.dp)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (abLoopStartMs != null) c.accentSoft else c.surfaceElevated)
                            .border(0.75.dp, if (abLoopStartMs != null) c.accent else c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetAbLoopStart()
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("ab_set_a"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = abLoopStartMs?.let { "A ${AudioRepository.formatDuration(it)}" } ?: "Set A",
                            style = StudioType.mono,
                            color = if (abLoopStartMs != null) c.accent else c.label
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (abLoopEndMs != null) c.accentSoft else c.surfaceElevated)
                            .border(0.75.dp, if (abLoopEndMs != null) c.accent else c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetAbLoopEnd()
                            }
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("ab_set_b"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = abLoopEndMs?.let { "B ${AudioRepository.formatDuration(it)}" } ?: "Set B",
                            style = StudioType.mono,
                            color = if (abLoopEndMs != null) c.accent else c.label
                        )
                    }
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (isAbLoopEnabled) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (isAbLoopEnabled) c.accent else c.separator, Studio.pill)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleAbLoop()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("ab_loop_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Loop,
                            contentDescription = "Toggle A-B Loop",
                            tint = if (isAbLoopEnabled) Color.White else c.labelSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Loop",
                            style = StudioType.caption,
                            color = if (isAbLoopEnabled) Color.White else c.labelSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (abLoopStartMs != null || abLoopEndMs != null) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onClearAbLoop()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("ab_clear")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear A-B Loop",
                                tint = c.labelSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Timestamped Bookmarks Strip
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (bookmarks.isEmpty()) "BOOKMARKS" else "BOOKMARKS (${bookmarks.size})",
                            style = StudioType.sectionLabel,
                            color = c.labelSecondary
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.surfaceElevated)
                                    .border(0.75.dp, c.separator, Studio.pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        bookmarkNoteInput = ""
                                        showBookmarkNoteDialog = true
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("add_bookmark_note_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Add bookmark with note",
                                    tint = c.labelSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Note",
                                    style = StudioType.caption,
                                    color = c.label,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.accentSoft)
                                    .border(0.75.dp, c.accent.copy(alpha = 0.3f), Studio.pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onAddBookmark("")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("add_bookmark_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bookmark,
                                    contentDescription = "Pin timestamp bookmark",
                                    tint = c.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "+ Pin @ ${AudioRepository.formatDuration(currentPositionMs)}",
                                    style = StudioType.caption,
                                    color = c.accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (bookmarks.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(bookmarks, key = { it.id }) { bm ->
                                val timeText = AudioRepository.formatDuration(bm.positionMs)
                                val chipLabel = if (bm.label.isNotBlank() && !bm.label.startsWith("Pin @")) {
                                    "$timeText · ${bm.label}"
                                } else {
                                    timeText
                                }
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(Studio.pill)
                                        .background(c.surfaceElevated)
                                        .border(0.75.dp, c.separator, Studio.pill)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val frac = if (record.durationMs > 0L) {
                                                (bm.positionMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
                                            } else 0f
                                            onSeek(frac)
                                        }
                                        .padding(start = 10.dp, top = 4.dp, end = 4.dp, bottom = 4.dp)
                                        .testTag("bookmark_chip_${bm.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bookmark,
                                        contentDescription = null,
                                        tint = c.accent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = chipLabel,
                                        style = StudioType.mono,
                                        color = c.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onDeleteBookmark(bm.id)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("delete_bookmark_${bm.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Delete bookmark",
                                            tint = c.labelSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBookmarkNoteDialog) {
        AlertDialog(
            onDismissRequest = { showBookmarkNoteDialog = false },
            containerColor = c.surfaceElevated,
            title = {
                Text(
                    text = "Pin Bookmark @ ${AudioRepository.formatDuration(currentPositionMs)}",
                    style = StudioType.title,
                    color = c.label
                )
            },
            text = {
                OutlinedTextField(
                    value = bookmarkNoteInput,
                    onValueChange = { if (it.length <= 40) bookmarkNoteInput = it },
                    label = { Text("Optional Note") },
                    placeholder = { Text("e.g. Intro hook, Key quote") },
                    singleLine = true,
                    colors = studioTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bookmark_note_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAddBookmark(bookmarkNoteInput.trim())
                        showBookmarkNoteDialog = false
                    },
                    modifier = Modifier.testTag("confirm_bookmark_note_button")
                ) {
                    Text("Pin Bookmark", color = c.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBookmarkNoteDialog = false }) {
                    Text("Cancel", color = c.labelSecondary)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TrimAndChaptersSection(
    record: AudioEntity,
    isBusy: Boolean,
    playbackProgress: Float,
    currentPositionMs: Long,
    isTrimPreviewPlaying: Boolean,
    manualSplitMarkersMs: List<Long>,
    bookmarks: List<BookmarkEntity>,
    onSeek: (Float) -> Unit,
    onToggleTrimPreview: (startMs: Long, endMs: Long) -> Unit,
    onTrimAndSave: (startMs: Long, endMs: Long) -> Unit,
    onAddSplitMarker: (Long) -> Unit,
    onRemoveSplitMarker: (Long) -> Unit,
    onClearSplitMarkers: () -> Unit,
    onSplitChapters: (List<ChapterMarker>) -> Unit,
    onExportChaptersCue: (List<ChapterMarker>) -> Unit,
    onExportChaptersSrt: (List<ChapterMarker>) -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val maxDuration = record.durationMs.toFloat().coerceAtLeast(1000f)
    var sliderRange by remember(record.id, record.durationMs) { mutableStateOf(0f..maxDuration) }

    var detectedChapters by remember(record.id, record.durationMs) {
        mutableStateOf(SilenceDetector.detectChapters(File(record.filePath), record.durationMs))
    }
    var isScanningSilence by remember(record.id) { mutableStateOf(false) }

    LaunchedEffect(record.id, record.filePath, record.durationMs) {
        isScanningSilence = true
        detectedChapters = SilenceDetector.detectSilenceChapters(File(record.filePath), record.durationMs)
        isScanningSilence = false
    }

    val effectiveChapters = remember(detectedChapters, manualSplitMarkersMs, record.durationMs) {
        if (manualSplitMarkersMs.isNotEmpty() && record.durationMs > 0L) {
            val points = (listOf(0L) + manualSplitMarkersMs.filter { it in 1L until record.durationMs }.sorted() + listOf(record.durationMs)).distinct()
            points.zipWithNext().mapIndexed { idx, (start, end) ->
                ChapterMarker(
                    index = idx + 1,
                    startMs = start,
                    endMs = end,
                    title = "Part ${idx + 1}"
                )
            }
        } else {
            detectedChapters
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        GroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(text = "PRECISION AUDIO CUTTER", style = StudioType.sectionLabel, color = c.labelSecondary)

                WaveformScrubber(
                    waveform = record.waveformList,
                    progress = playbackProgress,
                    durationMs = record.durationMs,
                    trimStartFraction = sliderRange.start / maxDuration,
                    trimEndFraction = sliderRange.endInclusive / maxDuration,
                    onSeek = onSeek
                )

                RangeSlider(
                    value = sliderRange,
                    onValueChange = { sliderRange = it },
                    valueRange = 0f..maxDuration,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.separator
                    )
                )

                if (bookmarks.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(bookmarks, key = { it.id }) { bm ->
                            val timeStr = AudioRepository.formatDuration(bm.positionMs)
                            val label = if (bm.label.isNotBlank() && !bm.label.startsWith("Pin @")) {
                                "$timeStr · ${bm.label}"
                            } else {
                                timeStr
                            }
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.accentSoft)
                                    .border(0.75.dp, c.accent.copy(alpha = 0.25f), Studio.pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val frac = if (record.durationMs > 0L) {
                                            (bm.positionMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
                                        } else 0f
                                        onSeek(frac)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("trim_bookmark_chip_${bm.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bookmark,
                                    contentDescription = "Seek to bookmark",
                                    tint = c.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = label,
                                    style = StudioType.mono,
                                    color = c.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(text = "Start", style = StudioType.caption, color = c.labelSecondary)
                        Text(text = AudioRepository.formatDuration(sliderRange.start.toLong()), style = StudioType.mono, color = c.label)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "Length", style = StudioType.caption, color = c.labelSecondary)
                        Text(
                            text = AudioRepository.formatDuration((sliderRange.endInclusive - sliderRange.start).toLong()),
                            style = StudioType.mono,
                            color = c.accent
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(text = "End", style = StudioType.caption, color = c.labelSecondary)
                        Text(text = AudioRepository.formatDuration(sliderRange.endInclusive.toLong()), style = StudioType.mono, color = c.label)
                    }
                }

                SecondaryButton(
                    text = if (isTrimPreviewPlaying) "Stop Range Preview" else "Preview Selection Loop",
                    icon = if (isTrimPreviewPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                    enabled = !isBusy && (sliderRange.endInclusive - sliderRange.start >= 500f),
                    onClick = {
                        onToggleTrimPreview(sliderRange.start.toLong(), sliderRange.endInclusive.toLong())
                    },
                    modifier = Modifier.testTag("trim_preview_button")
                )

                PrimaryButton(
                    text = if (isBusy) "Saving Trimmed Clip..." else "Save Trimmed Clip",
                    enabled = !isBusy && (sliderRange.endInclusive - sliderRange.start >= 500f),
                    onClick = {
                        onTrimAndSave(sliderRange.start.toLong(), sliderRange.endInclusive.toLong())
                    }
                )
            }
        }

        GroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (manualSplitMarkersMs.isNotEmpty()) {
                            "MANUAL SPLIT SEGMENTS (${effectiveChapters.size})"
                        } else {
                            "CHAPTER MILESTONES (${effectiveChapters.size})"
                        },
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary
                    )
                    if (isScanningSilence) {
                        Text(
                            text = "Scanning pauses...",
                            style = StudioType.caption,
                            color = c.accent
                        )
                    } else if (manualSplitMarkersMs.isNotEmpty()) {
                        TextAction(text = "Clear Markers", onClick = onClearSplitMarkers)
                    }
                }

                val targetPosForMarker = if (currentPositionMs in 500L..(record.durationMs - 500L)) {
                    currentPositionMs
                } else {
                    (playbackProgress * record.durationMs).toLong().coerceIn(0L, record.durationMs)
                }

                SmallTextToolButton(
                    icon = Icons.Default.Add,
                    label = "+ Split Marker @ ${AudioRepository.formatDuration(targetPosForMarker)}",
                    enabled = !isBusy && record.durationMs >= 1500L,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAddSplitMarker(targetPosForMarker)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_split_marker_button")
                )

                if (manualSplitMarkersMs.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        manualSplitMarkersMs.forEach { markerMs ->
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.accentSoft)
                                    .clickable { onRemoveSplitMarker(markerMs) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = AudioRepository.formatDuration(markerMs),
                                    style = StudioType.mono,
                                    color = c.accent
                                )
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove marker",
                                    tint = c.accent,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                effectiveChapters.forEachIndexed { i, chapter ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                val fraction = if (record.durationMs > 0) {
                                    (chapter.startMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                onSeek(fraction)
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Bookmark, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                            Text(text = chapter.title, style = StudioType.body, color = c.label)
                        }
                        Text(
                            text = "${AudioRepository.formatDuration(chapter.startMs)} – ${AudioRepository.formatDuration(chapter.endMs)}",
                            style = StudioType.mono,
                            color = c.labelSecondary
                        )
                    }
                    if (i < effectiveChapters.lastIndex) Hairline()
                }

                if (effectiveChapters.size >= 2) {
                    PrimaryButton(
                        text = if (isBusy) "Splitting Chapters..." else "Split into ${effectiveChapters.size} Tracks",
                        icon = Icons.Default.ContentCut,
                        enabled = !isBusy,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSplitChapters(effectiveChapters)
                        },
                        modifier = Modifier.testTag("split_tracks_button")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmallTextToolButton(
                        icon = Icons.Default.Download,
                        label = "Export .CUE",
                        enabled = effectiveChapters.isNotEmpty(),
                        onClick = { onExportChaptersCue(effectiveChapters) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_chapters_cue_button")
                    )
                    SmallTextToolButton(
                        icon = Icons.Default.Download,
                        label = "Export .SRT",
                        enabled = effectiveChapters.isNotEmpty(),
                        onClick = { onExportChaptersSrt(effectiveChapters) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_chapters_srt_button")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextAndLyricsSection(
    record: AudioEntity,
    isBusy: Boolean,
    currentPositionMs: Long,
    aiBusyTrackId: Long?,
    aiStreamingTranscript: String?,
    aiStatusMessage: String?,
    aiErrorMessage: String?,
    aiInsights: AiTrackInsights?,
    onStartAiTranscription: () -> Unit,
    onGenerateAiSyncedLrc: () -> Unit,
    onAnalyzeAiInsights: () -> Unit,
    onApplyAiInsights: (AiTrackInsights) -> Unit,
    onCancelAiJob: () -> Unit,
    onUpdateTranscript: (String) -> Unit,
    onUpdateLyrics: (String) -> Unit,
    onImportText: (TextImportTarget) -> Unit,
    onExportLyrics: (String) -> Unit,
    onExportTranscript: (String) -> Unit,
    onGenerateSpeechCues: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    var transcript by remember(record.id, record.transcriptText) { mutableStateOf(record.transcriptText) }
    var lyrics by remember(record.id, record.lyricsText) { mutableStateOf(record.lyricsText) }

    val fieldColors = studioTextFieldColors()
    val isAiRunningForThisTrack = aiBusyTrackId == record.id
    val isAnyAiBusy = aiBusyTrackId != null

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "AI STUDIO INTELLIGENCE",
                            style = StudioType.sectionLabel,
                            color = c.labelSecondary
                        )
                    }
                    if (isAiRunningForThisTrack) {
                        TextAction(
                            text = "Cancel",
                            danger = true,
                            onClick = onCancelAiJob,
                            modifier = Modifier.testTag("cancel_ai_job_button")
                        )
                    }
                }

                if (isAiRunningForThisTrack) {
                    StudioProgress(fraction = null)
                    Text(
                        text = aiStatusMessage ?: "Processing audio with AI...",
                        style = StudioType.footnote,
                        color = c.accent
                    )
                    if (!aiStreamingTranscript.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp, max = 140.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surfaceElevated)
                                .border(0.75.dp, c.separator, RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = aiStreamingTranscript.takeLast(500),
                                style = StudioType.mono,
                                color = c.label
                            )
                        }
                    }
                }

                if (!aiErrorMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.danger.copy(alpha = 0.1f))
                            .border(0.75.dp, c.danger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = aiErrorMessage,
                            style = StudioType.footnote,
                            color = c.danger
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmallTextToolButton(
                        icon = Icons.Default.AutoAwesome,
                        label = "AI Transcribe (.SRT)",
                        enabled = !isBusy && !isAnyAiBusy,
                        onClick = onStartAiTranscription,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_transcribe_srt_button")
                    )
                    SmallTextToolButton(
                        icon = Icons.Default.Sync,
                        label = "AI Sync Lyrics (.LRC)",
                        enabled = !isBusy && !isAnyAiBusy,
                        onClick = onGenerateAiSyncedLrc,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_sync_lrc_button")
                    )
                }

                SmallTextToolButton(
                    icon = Icons.Default.AutoFixHigh,
                    label = "Analyze Summary, Smart Tags & Chapters",
                    enabled = !isBusy && !isAnyAiBusy,
                    onClick = onAnalyzeAiInsights,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_analyze_insights_button")
                )

                val displaySummary = aiInsights?.summary?.takeIf { it.isNotBlank() } ?: record.aiSummary
                val displayTags = aiInsights?.smartTags?.takeIf { it.isNotEmpty() } ?: record.smartTagList
                if (displaySummary.isNotBlank() || displayTags.isNotEmpty()) {
                    Hairline()
                    if (displaySummary.isNotBlank()) {
                        Text(
                            text = displaySummary,
                            style = StudioType.footnote,
                            color = c.label
                        )
                    }
                    if (displayTags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            displayTags.forEach { tag ->
                                Box(
                                    modifier = Modifier
                                        .clip(Studio.pill)
                                        .background(c.accentSoft)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "#$tag",
                                        style = StudioType.caption,
                                        color = c.accent,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                    if (aiInsights != null) {
                        SecondaryButton(
                            text = "Apply AI Title, Tags & ${aiInsights.chapters.size} Chapters",
                            icon = Icons.Default.AutoAwesome,
                            onClick = { onApplyAiInsights(aiInsights) },
                            modifier = Modifier.testTag("apply_ai_insights_button")
                        )
                    }
                }
            }
        }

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
                    Text(text = "TIMED TRANSCRIPT", style = StudioType.sectionLabel, color = c.labelSecondary)
                    TextAction(text = "Save", onClick = { onUpdateTranscript(transcript) })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmallTextToolButton(
                        icon = Icons.Default.FileUpload,
                        label = "Import .SRT/.TXT",
                        onClick = { onImportText(TextImportTarget.TRANSCRIPT) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_transcript_button")
                    )
                    SmallTextToolButton(
                        icon = Icons.Default.Download,
                        label = "Export .SRT",
                        enabled = transcript.isNotBlank(),
                        onClick = { onExportTranscript(transcript) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_transcript_button")
                    )
                }
                SmallTextToolButton(
                    icon = Icons.Default.GraphicEq,
                    label = if (isBusy) "Detecting Speech Cues..." else "Auto-Generate Speech Cues (.SRT)",
                    enabled = !isBusy,
                    onClick = onGenerateSpeechCues,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("generate_speech_cues_button")
                )
                OutlinedTextField(
                    value = transcript,
                    onValueChange = { transcript = it },
                    placeholder = { Text("Paste SRT or speech transcript lines here.") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    colors = fieldColors
                )
            }
        }

        GroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "SYNCED LYRICS (LRC)", style = StudioType.sectionLabel, color = c.labelSecondary)
                        Text(text = "Tap below to stamp current time", style = StudioType.footnote, color = c.labelSecondary)
                    }
                    TextAction(text = "Save", onClick = { onUpdateLyrics(lyrics) })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmallTextToolButton(
                        icon = Icons.Default.FileUpload,
                        label = "Import .LRC/.TXT",
                        onClick = { onImportText(TextImportTarget.LYRICS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_lyrics_button")
                    )
                    SmallTextToolButton(
                        icon = Icons.Default.Download,
                        label = "Export .LRC",
                        enabled = lyrics.isNotBlank(),
                        onClick = { onExportLyrics(lyrics) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_lyrics_button")
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .border(0.75.dp, c.accent.copy(alpha = 0.35f), Studio.pill)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val formattedTag = LrcCodec.formatTimestamp(currentPositionMs)
                            val lines = lyrics.lines().toMutableList()
                            val unSyncedIndex = lines.indexOfFirst { !it.trim().startsWith("[") && it.isNotBlank() }
                            if (unSyncedIndex != -1) {
                                lines[unSyncedIndex] = "$formattedTag ${lines[unSyncedIndex].trim()}"
                                lyrics = lines.joinToString("\n")
                            } else {
                                lyrics = if (lyrics.isBlank()) "$formattedTag Lyric line" else "$lyrics\n$formattedTag Lyric line"
                            }
                            onUpdateLyrics(lyrics)
                        }
                        .padding(vertical = 12.dp, horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Sync, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Tap to Sync @ ${AudioRepository.formatDuration(currentPositionMs)}",
                            style = StudioType.headline,
                            color = c.accent
                        )
                    }
                }

                OutlinedTextField(
                    value = lyrics,
                    onValueChange = { lyrics = it },
                    placeholder = { Text("[00:12.30] Example synced lyric line\n[00:18.50] Next line...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    colors = fieldColors
                )
            }
        }
    }
}

@Composable
private fun SmallTextToolButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(Studio.pill)
            .background(c.surfaceElevated)
            .border(0.75.dp, c.separator, Studio.pill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) c.accent else c.labelTertiary,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = StudioType.caption,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) c.label else c.labelTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoAndExportSection(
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
    onUpdateMetadata: (title: String, artist: String, album: String, genre: String, collectionName: String) -> Unit,
    onExportAudiogram: () -> Unit,
    onSetRingtone: () -> Unit,
    onTranscodeFormat: (OutputFormat) -> Unit,
    onBakePlaybackEffects: () -> Unit,
    onShareZipBundle: () -> Unit,
    onStartWifiShare: () -> Unit,
    onExportToMusic: () -> Unit,
    onShare: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    var title by remember(record.id, record.title) { mutableStateOf(record.title) }
    var artist by remember(record.id, record.artist) { mutableStateOf(record.artist) }
    var album by remember(record.id, record.album) { mutableStateOf(record.album) }
    var genre by remember(record.id, record.genre) { mutableStateOf(record.genre) }
    var collectionName by remember(record.id, record.collectionName) { mutableStateOf(record.collectionName) }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                onUpdateCoverArt(uri)
            }
        }
    )

    val fieldColors = studioTextFieldColors()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        GroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "COVER ARTWORK", style = StudioType.sectionLabel, color = c.labelSecondary)
                    if (!record.albumArtUri.isNullOrBlank()) {
                        TextAction(text = "Reset", onClick = { onUpdateCoverArt(null) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AlbumCoverArt(
                        albumArtUri = record.albumArtUri,
                        title = record.title,
                        size = 64.dp,
                        cornerRadius = 14.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (record.albumArtUri.isNullOrBlank()) "Using Studio Default Cover" else "Custom or Video Cover Active",
                            style = StudioType.subhead,
                            color = c.label
                        )
                        SecondaryButton(
                            text = "Choose Cover Photo",
                            icon = Icons.Default.Image,
                            onClick = {
                                coverPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("choose_cover_photo_button")
                        )
                    }
                }
            }
        }

        GroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "TAG EDITOR", style = StudioType.sectionLabel, color = c.labelSecondary)
                    TextAction(
                        text = "Save Tags",
                        onClick = { onUpdateMetadata(title, artist, album, genre, collectionName) },
                        modifier = Modifier.testTag("save_tags_button")
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artist") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = album,
                        onValueChange = { album = it },
                        label = { Text("Album") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { genre = it },
                        label = { Text("Genre") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = collectionName,
                    onValueChange = { collectionName = it },
                    label = { Text("Collection / Folder") },
                    placeholder = { Text("Optional group (e.g. Podcasts)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collection_tag_input")
                )
            }
        }

        GroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(imageVector = Icons.Default.Transform, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(text = "TRANSCODE & FX RENDER", style = StudioType.sectionLabel, color = c.labelSecondary)
                }
                Text(
                    text = "Current: ${record.format.uppercase()}. Create a re-encoded copy or bake live FX:",
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
                val caps = remember { CapabilityProber.probe() }
                val transcodeTargets = remember(caps) {
                    buildList {
                        add(OutputFormat.M4A)
                        add(OutputFormat.WAV)
                        if (caps.hasMp3) add(OutputFormat.MP3)
                        if (caps.hasFlac) add(OutputFormat.FLAC)
                        if (caps.hasOpus && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            add(OutputFormat.OGG)
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    transcodeTargets
                        .filter { !it.ext.equals(record.format, ignoreCase = true) }
                        .forEach { targetFmt ->
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.surfaceElevated)
                                    .border(0.75.dp, c.separator, Studio.pill)
                                    .clickable(enabled = !isBusy) { onTranscodeFormat(targetFmt) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Convert to ${targetFmt.name}",
                                    style = StudioType.caption,
                                    color = if (isBusy) c.labelTertiary else c.accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                }

                Hairline()

                Text(text = "MASTERING DSP", style = StudioType.sectionLabel, color = c.labelSecondary)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMasteringCompressChange(!masteringCompress)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(text = "Dynamic Range Compressor", style = StudioType.subhead, color = c.label)
                        Text(
                            text = "Soft-knee leveling applied offline when rendering FX copy",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                    StudioSwitch(
                        checked = masteringCompress,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMasteringCompressChange(it)
                        },
                        modifier = Modifier.testTag("detail_compressor_switch")
                    )
                }

                val supportsStereoVocalRemover = record.channels >= 2
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = supportsStereoVocalRemover) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMasteringVocalRemoverChange(!masteringVocalRemover)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Stereo Vocal Remover (Karaoke)",
                            style = StudioType.subhead,
                            color = if (supportsStereoVocalRemover) c.label else c.labelTertiary
                        )
                        Text(
                            text = if (supportsStereoVocalRemover) {
                                "Attenuates centered vocals offline when rendering FX copy"
                            } else {
                                "Requires stereo audio (disabled for mono tracks)"
                            },
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                    StudioSwitch(
                        checked = supportsStereoVocalRemover && masteringVocalRemover,
                        enabled = supportsStereoVocalRemover,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMasteringVocalRemoverChange(it)
                        },
                        modifier = Modifier.testTag("detail_vocal_remover_switch")
                    )
                }

                SecondaryButton(
                    text = if (isBusy) "Rendering FX Copy..." else "Render with Mastering & FX",
                    icon = Icons.Default.AutoFixHigh,
                    enabled = !isBusy && hasActiveFx,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onBakePlaybackEffects()
                    },
                    modifier = Modifier.testTag("bake_fx_button")
                )
                Text(
                    text = if (hasActiveFx) {
                        "Active FX ready to bake: Speed ${playbackSpeed}x • Pitch ${playbackPitch}x" +
                            (if (masteringCompress) " • Compressor" else "") +
                            (if (supportsStereoVocalRemover && masteringVocalRemover) " • Vocal Remover" else "")
                    } else {
                        "Adjust Speed, Pitch, Equalizer, or toggle Mastering DSP above to render an FX copy."
                    },
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }
        }

        if (record.aiSummary.isNotBlank() || record.smartTagList.isNotEmpty()) {
            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(text = "AI SUMMARY & TAGS", style = StudioType.sectionLabel, color = c.labelSecondary)
                    }
                    if (record.aiSummary.isNotBlank()) {
                        Text(text = record.aiSummary, style = StudioType.footnote, color = c.label)
                    }
                    if (record.smartTagList.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            record.smartTagList.forEach { tag ->
                                Box(
                                    modifier = Modifier
                                        .clip(Studio.pill)
                                        .background(c.accentSoft)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "#$tag",
                                        style = StudioType.caption,
                                        color = c.accent,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        GroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = "EXPORT & SHARING", style = StudioType.sectionLabel, color = c.labelSecondary)

                ExportActionTile(
                    icon = Icons.Default.Movie,
                    title = "Export Audiogram Video (MP4)",
                    subtitle = "Hardware H.264 video with artwork & live waveform",
                    onClick = onExportAudiogram,
                    modifier = Modifier.testTag("export_audiogram_button")
                )
                ExportActionTile(
                    icon = Icons.Default.RingVolume,
                    title = "Set as Ringtone / Alert",
                    subtitle = "Register with Android RingtoneManager",
                    onClick = onSetRingtone
                )
                ExportActionTile(
                    icon = Icons.Default.Archive,
                    title = "Export ZIP Bundle",
                    subtitle = "Includes audio + lyrics + SRT transcript",
                    onClick = onShareZipBundle
                )
                ExportActionTile(
                    icon = Icons.Default.Wifi,
                    title = "Wi-Fi Direct Transfer",
                    subtitle = "Download from browser on local network",
                    onClick = onStartWifiShare
                )
                ExportActionTile(
                    icon = Icons.Default.MusicNote,
                    title = "Save to Music Folder",
                    subtitle = "Music/VideoToAudio/${record.artist.ifBlank { "General" }}/",
                    onClick = onExportToMusic
                )

                Spacer(modifier = Modifier.height(4.dp))

                PrimaryButton(
                    text = "Share Audio File",
                    icon = Icons.Default.Share,
                    onClick = onShare
                )
            }
        }
    }
}

@Composable
private fun ExportActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceElevated)
            .border(0.75.dp, c.separator, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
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
            Icon(imageVector = icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = StudioType.subhead, fontWeight = FontWeight.SemiBold, color = c.label)
            Text(text = subtitle, style = StudioType.caption, color = c.labelSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
