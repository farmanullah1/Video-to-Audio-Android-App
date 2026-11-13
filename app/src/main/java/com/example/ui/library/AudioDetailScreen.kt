package com.example.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.components.WaveformScrubber
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import java.io.File

enum class DetailTab(val label: String) {
    PLAYER("Player"),
    TRIM("Trim & Chapters"),
    TEXT("Text & Lyrics"),
    INFO("Info & Export")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudioDetailScreen(
    record: AudioEntity,
    isPlaying: Boolean,
    playbackProgress: Float,
    currentPositionMs: Long,
    playbackSpeed: Float,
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
    onExportToRingtone: () -> Unit,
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
        // Navigation Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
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
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenSleepTimer) {
                    Icon(imageVector = Icons.Default.Bedtime, contentDescription = "Sleep Timer", tint = c.labelSecondary)
                }
                IconButton(onClick = onOpenEqualizer) {
                    Icon(imageVector = Icons.Default.Tune, contentDescription = "Equalizer", tint = c.accent)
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

        // Sub-tabs segment
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Studio.screenPadding, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DetailTab.values().forEach { tab ->
                val selected = tab == activeTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(Studio.pill)
                        .background(if (selected) c.accent else c.surface)
                        .border(0.6.dp, if (selected) c.accent else c.separator, Studio.pill)
                        .clickable { activeTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = StudioType.caption,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else c.label
                    )
                }
            }
        }

        // Content
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Studio.screenPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp)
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

                    // Karaoke Synchronized Lyrics Display directly in Player
                    if (record.lyricsText.isNotBlank()) {
                        item {
                            KaraokeLyricsView(
                                lyricsText = record.lyricsText,
                                currentPositionMs = currentPositionMs,
                                onSeekToTime = { timeMs ->
                                    val fraction = if (record.durationMs > 0) timeMs.toFloat() / record.durationMs.toFloat() else 0f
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
                            onUpdateMetadata = onUpdateMetadata,
                            onSetRingtone = onSetRingtone,
                            onTranscodeFormat = onTranscodeFormat,
                            onShareZipBundle = onShareZipBundle,
                            onStartWifiShare = onStartWifiShare,
                            onExportToMusic = onExportToMusic,
                            onExportToRingtone = onExportToRingtone,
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
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Animated Audio Spectrum Visualizer
            SpectrumVisualizer(isPlaying = isPlaying)

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = record.title, style = StudioType.title, color = c.label, textAlign = TextAlign.Center)
                Text(text = "${record.artist} • ${if (record.album.isNotBlank()) record.album else record.genre}", style = StudioType.subhead, color = c.labelSecondary)
                Text(
                    text = "${record.format.uppercase()} • ${record.bitrateKbps} kbps • ${record.sampleRateHz / 1000} kHz",
                    style = StudioType.footnote,
                    color = c.accent
                )
            }

            // Interactive Waveform Scrubber with Touch Detents and Haptics
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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

            // Playback Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onSkip(-10_000L) }) {
                    Icon(imageVector = Icons.Default.FastRewind, contentDescription = "Rewind 10s", tint = c.label)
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
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(onClick = { onSkip(10_000L) }) {
                    Icon(imageVector = Icons.Default.FastForward, contentDescription = "Forward 10s", tint = c.label)
                }
            }

            // Speed Control & Equalizer Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                        val active = playbackSpeed == speed
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) c.accent else c.surfaceElevated)
                                .border(0.6.dp, if (active) c.accent else c.separator, RoundedCornerShape(8.dp))
                                .clickable { onSpeedChange(speed) }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "${speed}x",
                                style = StudioType.caption,
                                color = if (active) Color.White else c.label
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(Studio.pill)
                        .background(c.accent.copy(alpha = 0.12f))
                        .clickable { onOpenEqualizer() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(imageVector = Icons.Default.GraphicEq, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                    Text(text = "EQ / DSP", style = StudioType.caption, color = c.accent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun TrimAndChaptersSection(
    record: AudioEntity,
    onSeek: (Float) -> Unit,
    onTrimAndSave: (startMs: Long, endMs: Long) -> Unit
) {
    val c = Studio.colors
    val maxDuration = record.durationMs.toFloat().coerceAtLeast(1000f)
    var sliderRange by remember(record.durationMs) { mutableStateOf(0f..maxDuration) }

    val chapters = remember(record.durationMs) {
        SilenceDetector.detectChapters(File(record.filePath), record.durationMs)
    }

    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(text = "PRECISION AUDIO CUTTER", style = StudioType.caption, color = c.labelSecondary)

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
                text = "Save Trimmed File",
                onClick = {
                    onTrimAndSave(sliderRange.start.toLong(), sliderRange.endInclusive.toLong())
                }
            )
        }
    }

    // Smart Chapter Markers Detected
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = "SMART CHAPTER MILESTONES", style = StudioType.caption, color = c.labelSecondary)
            chapters.forEachIndexed { i, chapter ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val fraction = (chapter.startMs.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
                            onSeek(fraction)
                        }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Bookmark, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                        Text(text = chapter.title, style = StudioType.body, color = c.label)
                    }
                    Text(
                        text = "${AudioRepository.formatDuration(chapter.startMs)} - ${AudioRepository.formatDuration(chapter.endMs)}",
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                }
                if (i < chapters.lastIndex) Hairline()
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
                Text(text = "TIMED TRANSCRIPT", style = StudioType.caption, color = c.labelSecondary)
                Text(
                    text = "Save",
                    style = StudioType.subhead,
                    color = c.accent,
                    modifier = Modifier.clickable { onUpdateTranscript(transcript) }
                )
            }
            OutlinedTextField(
                value = transcript,
                onValueChange = { transcript = it },
                placeholder = { Text("No transcript available. Paste SRT or speech transcript lines here.") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = c.label,
                    unfocusedTextColor = c.label,
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.separator
                )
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
                Column {
                    Text(text = "SYNCED LYRICS (LRC)", style = StudioType.caption, color = c.labelSecondary)
                    Text(text = "Tap-to-Sync stamps current time onto next line", style = StudioType.footnote, color = c.labelSecondary)
                }
                Text(
                    text = "Save",
                    style = StudioType.subhead,
                    color = c.accent,
                    modifier = Modifier.clickable { onUpdateLyrics(lyrics) }
                )
            }

            // Tap-to-Sync Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Studio.pill)
                    .background(c.accent.copy(alpha = 0.15f))
                    .clickable {
                        val currentMs = currentPositionMs
                        val formattedTag = LrcCodec.formatTimestamp(currentMs)
                        val lines = lyrics.lines().toMutableList()
                        val unSyncedIndex = lines.indexOfFirst { !it.trim().startsWith("[") && it.isNotBlank() }
                        if (unSyncedIndex != -1) {
                            lines[unSyncedIndex] = "$formattedTag ${lines[unSyncedIndex].trim()}"
                            lyrics = lines.joinToString("\n")
                            onUpdateLyrics(lyrics)
                        } else {
                            lyrics += "\n$formattedTag New Lyric"
                            onUpdateLyrics(lyrics)
                        }
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(imageVector = Icons.Default.Sync, contentDescription = null, tint = c.accent)
                    Text(
                        text = "Tap to Sync Line @ ${AudioRepository.formatDuration(currentPositionMs)}",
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
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = c.label,
                    unfocusedTextColor = c.label,
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.separator
                )
            )
        }
    }
}

@Composable
private fun InfoAndExportSection(
    record: AudioEntity,
    onUpdateMetadata: (title: String, artist: String, album: String, genre: String) -> Unit,
    onSetRingtone: () -> Unit,
    onTranscodeFormat: (OutputFormat) -> Unit,
    onShareZipBundle: () -> Unit,
    onStartWifiShare: () -> Unit,
    onExportToMusic: () -> Unit,
    onExportToRingtone: () -> Unit,
    onShare: () -> Unit
) {
    val c = Studio.colors
    var title by remember(record.title) { mutableStateOf(record.title) }
    var artist by remember(record.artist) { mutableStateOf(record.artist) }
    var album by remember(record.album) { mutableStateOf(record.album) }
    var genre by remember(record.genre) { mutableStateOf(record.genre) }

    // Tag Editor
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "TAG EDITOR", style = StudioType.caption, color = c.labelSecondary)
                Text(
                    text = "Save Tags",
                    style = StudioType.subhead,
                    color = c.accent,
                    modifier = Modifier.clickable { onUpdateMetadata(title, artist, album, genre) }
                )
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = artist,
                onValueChange = { artist = it },
                label = { Text("Artist") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = album,
                    onValueChange = { album = it },
                    label = { Text("Album") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    label = { Text("Genre") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // On-the-Fly Format Transcoding
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Default.Transform, contentDescription = null, tint = c.accent)
                Text(text = "TRANSCODE AUDIO FORMAT", style = StudioType.caption, color = c.labelSecondary)
            }
            Text(
                text = "Current: ${record.format.uppercase()}. Tap to re-encode and save a copy in another format:",
                style = StudioType.footnote,
                color = c.labelSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(OutputFormat.MP3, OutputFormat.M4A, OutputFormat.WAV).forEach { targetFmt ->
                    if (targetFmt.ext.lowercase() != record.format.lowercase()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(Studio.pill)
                                .background(c.surfaceElevated)
                                .border(0.6.dp, c.separator, Studio.pill)
                                .clickable { onTranscodeFormat(targetFmt) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "To ${targetFmt.name}", style = StudioType.caption, color = c.accent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Cross-Device Export & Sharing Options
    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "ALL-IN-ONE SHARING & SYSTEM SUITE", style = StudioType.caption, color = c.labelSecondary)

            // 1. One-Tap System Ringtone Setter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Studio.pill)
                    .background(c.surfaceElevated)
                    .border(0.6.dp, c.separator, Studio.pill)
                    .clickable { onSetRingtone() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(imageVector = Icons.Default.RingVolume, contentDescription = null, tint = c.accent)
                Column {
                    Text(text = "Set as Phone Ringtone / Alert", style = StudioType.headline, color = c.label)
                    Text(text = "Registers directly with Android RingtoneManager", style = StudioType.caption, color = c.labelSecondary)
                }
            }

            // 2. One-Tap ZIP Archive Bundle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Studio.pill)
                    .background(c.surfaceElevated)
                    .border(0.6.dp, c.separator, Studio.pill)
                    .clickable { onShareZipBundle() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(imageVector = Icons.Default.Archive, contentDescription = null, tint = c.accent)
                Column {
                    Text(text = "Bundle Audio + Lyrics + SRT (ZIP)", style = StudioType.headline, color = c.label)
                    Text(text = "One-tap package for desktop, DAWs, and media players", style = StudioType.caption, color = c.labelSecondary)
                }
            }

            // 3. Local Wi-Fi Direct Transfer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Studio.pill)
                    .background(c.surfaceElevated)
                    .border(0.6.dp, c.separator, Studio.pill)
                    .clickable { onStartWifiShare() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(imageVector = Icons.Default.Wifi, contentDescription = null, tint = c.accent)
                Column {
                    Text(text = "Wi-Fi Direct Transfer", style = StudioType.headline, color = c.label)
                    Text(text = "Download on computer/phone via local web address", style = StudioType.caption, color = c.labelSecondary)
                }
            }

            // 4. MediaStore Music Folder
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Studio.pill)
                    .background(c.surfaceElevated)
                    .border(0.6.dp, c.separator, Studio.pill)
                    .clickable { onExportToMusic() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(imageVector = Icons.Default.MusicNote, contentDescription = null, tint = c.accent)
                Column {
                    Text(text = "Save to Music Folder", style = StudioType.headline, color = c.label)
                    Text(text = "Organized in Music/VideoToAudio/${record.artist}/", style = StudioType.caption, color = c.labelSecondary)
                }
            }

            // 5. Standard Share
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(Studio.pill)
                    .background(c.accent)
                    .clickable { onShare() }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(imageVector = Icons.Default.Share, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "Share Single Audio File", style = StudioType.headline, color = Color.White)
            }
        }
    }
}
