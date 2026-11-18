package com.example.ui.library

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.domain.OutputFormat
import com.example.dsp.SilenceDetector
import com.example.text.LrcCodec
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.KaraokeLyricsView
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SpectrumVisualizer
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioProgress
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
    onUpdateMetadata: (title: String, artist: String, album: String, genre: String) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onSetRingtone: () -> Unit,
    onTranscodeFormat: (OutputFormat) -> Unit,
    onShareZipBundle: () -> Unit,
    onStartWifiShare: () -> Unit,
    onExportToMusic: () -> Unit,
    onShare: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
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
            Text(
                text = record.title,
                style = StudioType.headline,
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenSleepTimer) {
                    Icon(
                        imageVector = Icons.Default.Bedtime,
                        contentDescription = "Sleep Timer",
                        tint = c.labelSecondary
                    )
                }
                IconButton(onClick = onOpenEqualizer) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Equalizer",
                        tint = c.accent
                    )
                }
                IconButton(onClick = { onToggleFavorite(!record.favorite) }) {
                    Icon(
                        imageVector = if (record.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite",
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
                            onTogglePlay = onTogglePlay,
                            onSeek = onSeek,
                            onSkip = onSkip,
                            onSpeedChange = onSpeedChange,
                            onOpenEqualizer = onOpenEqualizer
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
                            onSeek = onSeek,
                            onTrimAndSave = onTrimAndSave
                        )
                    }
                }
                DetailTab.TEXT -> {
                    item {
                        TextAndLyricsSection(
                            record = record,
                            currentPositionMs = currentPositionMs,
                            onUpdateTranscript = onUpdateTranscript,
                            onUpdateLyrics = onUpdateLyrics
                        )
                    }
                }
                DetailTab.INFO -> {
                    item {
                        InfoAndExportSection(
                            record = record,
                            isBusy = isBusy,
                            onUpdateMetadata = onUpdateMetadata,
                            onSetRingtone = onSetRingtone,
                            onTranscodeFormat = onTranscodeFormat,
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
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSkip: (Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onOpenEqualizer: () -> Unit
) {
    val c = Studio.colors

    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SpectrumVisualizer(isPlaying = isPlaying)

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
                    onClick = { onSkip(-10_000L) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FastRewind,
                        contentDescription = "Rewind 10s",
                        tint = c.label,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(c.accent)
                        .clickable { onTogglePlay() },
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
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)) { speed ->
                        val active = playbackSpeed == speed
                        Box(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(Studio.pill)
                                .background(if (active) c.accent else c.surfaceElevated)
                                .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                .clickable { onSpeedChange(speed) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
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

                Row(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .clickable { onOpenEqualizer() }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "EQ",
                        style = StudioType.caption,
                        color = c.accent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun TrimAndChaptersSection(
    record: AudioEntity,
    isBusy: Boolean,
    playbackProgress: Float,
    onSeek: (Float) -> Unit,
    onTrimAndSave: (startMs: Long, endMs: Long) -> Unit
) {
    val c = Studio.colors
    val maxDuration = record.durationMs.toFloat().coerceAtLeast(1000f)
    var sliderRange by remember(record.durationMs) { mutableStateOf(0f..maxDuration) }

    val chapters = remember(record.durationMs) {
        SilenceDetector.detectChapters(File(record.filePath), record.durationMs)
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
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = "CHAPTER MILESTONES", style = StudioType.sectionLabel, color = c.labelSecondary)
                chapters.forEachIndexed { i, chapter ->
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
                    if (i < chapters.lastIndex) Hairline()
                }
            }
        }
    }
}

@Composable
private fun TextAndLyricsSection(
    record: AudioEntity,
    currentPositionMs: Long,
    onUpdateTranscript: (String) -> Unit,
    onUpdateLyrics: (String) -> Unit
) {
    val c = Studio.colors
    var transcript by remember(record.transcriptText) { mutableStateOf(record.transcriptText) }
    var lyrics by remember(record.lyricsText) { mutableStateOf(record.lyricsText) }

    val fieldColors = studioTextFieldColors()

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
                    Text(text = "TIMED TRANSCRIPT", style = StudioType.sectionLabel, color = c.labelSecondary)
                    TextAction(text = "Save", onClick = { onUpdateTranscript(transcript) })
                }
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

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .border(0.75.dp, c.accent.copy(alpha = 0.35f), Studio.pill)
                        .clickable {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InfoAndExportSection(
    record: AudioEntity,
    isBusy: Boolean,
    onUpdateMetadata: (title: String, artist: String, album: String, genre: String) -> Unit,
    onSetRingtone: () -> Unit,
    onTranscodeFormat: (OutputFormat) -> Unit,
    onShareZipBundle: () -> Unit,
    onStartWifiShare: () -> Unit,
    onExportToMusic: () -> Unit,
    onShare: () -> Unit
) {
    val c = Studio.colors
    var title by remember(record.title) { mutableStateOf(record.title) }
    var artist by remember(record.artist) { mutableStateOf(record.artist) }
    var album by remember(record.album) { mutableStateOf(record.album) }
    var genre by remember(record.genre) { mutableStateOf(record.genre) }

    val fieldColors = studioTextFieldColors()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        GroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "TAG EDITOR", style = StudioType.sectionLabel, color = c.labelSecondary)
                    TextAction(text = "Save Tags", onClick = { onUpdateMetadata(title, artist, album, genre) })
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
            }
        }

        GroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(imageVector = Icons.Default.Transform, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(text = "TRANSCODE FORMAT", style = StudioType.sectionLabel, color = c.labelSecondary)
                }
                Text(
                    text = "Current: ${record.format.uppercase()}. Create a re-encoded copy in another format:",
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(OutputFormat.MP3, OutputFormat.M4A, OutputFormat.WAV)
                        .filter { !it.ext.equals(record.format, ignoreCase = true) }
                        .forEach { targetFmt ->
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(Studio.pill)
                                    .background(c.surfaceElevated)
                                    .border(0.75.dp, c.separator, Studio.pill)
                                    .clickable(enabled = !isBusy) { onTranscodeFormat(targetFmt) }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
    onClick: () -> Unit
) {
    val c = Studio.colors
    Row(
        modifier = Modifier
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
