package com.example.ui.convert

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.engine.ProbedCapabilities
import com.example.engine.EngineRouter
import com.example.naming.NamingEngine
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioSwitch
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

@Composable
internal fun ItemTrackSelectorCard(
    probe: MediaProbe,
    selectedTrackIndex: Int,
    onSelectTrack: (Int) -> Unit
) {
    val c = Studio.colors
    GroupedCard {
        Text(
            text = "AUDIO TRACK",
            style = StudioType.sectionLabel,
            color = c.labelSecondary,
            modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp)
        )
        probe.audioTracks.forEachIndexed { i, track ->
            val active = track.index == selectedTrackIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onSelectTrack(track.index) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Track ${track.index + 1} • ${track.language ?: "und"} • ${track.codec ?: "audio"}",
                    style = StudioType.body,
                    color = if (active) c.accent else c.label
                )
                if (active) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(c.accent)
                    )
                }
            }
            if (i < probe.audioTracks.lastIndex) Hairline()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItemOutputFormatCard(
    format: OutputFormat,
    bitrateKbps: Int,
    estimatedBytes: Long,
    caps: ProbedCapabilities,
    onFormatChange: (OutputFormat) -> Unit,
    onBitrateChange: (Int) -> Unit
) {
    val c = Studio.colors
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "ITEM OUTPUT FORMAT", style = StudioType.sectionLabel, color = c.labelSecondary)
                Text(
                    text = "Est. ~${AudioRepository.formatFileSize(estimatedBytes)}",
                    style = StudioType.mono,
                    color = c.accent
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutputFormat.entries.forEach { fmt ->
                    val active = fmt == format
                    val isFallback = EngineRouter.isFallbackToM4a(fmt, caps)
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                            .clickable { onFormatChange(fmt) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isFallback) "${fmt.label}*" else fmt.label,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Studio.onAccent else c.label
                        )
                    }
                }
            }
            if (EngineRouter.isFallbackToM4a(format, caps)) {
                Text(
                    text = "*Device lacks native ${format.name} encoder — outputs M4A (AAC).",
                    style = StudioType.caption,
                    color = c.warning
                )
            }
            if (format.hasBitrate) {
                Hairline()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "TARGET BITRATE", style = StudioType.sectionLabel, color = c.labelSecondary)
                    Text(text = "$bitrateKbps kbps", style = StudioType.mono, color = c.accent)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(64, 96, 128, 192, 256, 320).forEach { br ->
                        val active = br == bitrateKbps
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .then(
                                    if (active) {
                                        Modifier
                                            .clip(Studio.pill)
                                            .background(c.accent)
                                            .border(0.75.dp, c.accent, Studio.pill)
                                    } else {
                                        Modifier.glass(Studio.pill)
                                    }
                                )
                                .clickable { onBitrateChange(br) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$br k",
                                style = StudioType.mono,
                                color = if (active) Studio.onAccent else c.label
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ItemTrimRangeCard(
    sliderRange: ClosedFloatingPointRange<Float>,
    maxDuration: Float,
    onRangeChange: (ClosedFloatingPointRange<Float>) -> Unit,
    onReset: () -> Unit
) {
    val c = Studio.colors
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
                Text(text = "TRIM RANGE", style = StudioType.sectionLabel, color = c.labelSecondary)
                val trimmedDuration = (sliderRange.endInclusive - sliderRange.start).toLong()
                Text(
                    text = AudioRepository.formatDuration(trimmedDuration),
                    style = StudioType.mono,
                    color = c.accent
                )
            }

            RangeSlider(
                value = sliderRange,
                onValueChange = onRangeChange,
                valueRange = 0f..maxDuration,
                colors = SliderDefaults.colors(
                    thumbColor = c.accent,
                    activeTrackColor = c.accent,
                    inactiveTrackColor = c.separator
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text(text = "Start", style = StudioType.caption, color = c.labelSecondary)
                    Text(text = AudioRepository.formatDuration(sliderRange.start.toLong()), style = StudioType.mono, color = c.label)
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .clickable { onReset() }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "Reset Trim", style = StudioType.caption, color = c.accent, fontWeight = FontWeight.SemiBold)
                }
                Column(
                    modifier = Modifier.padding(start = 8.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(text = "End", style = StudioType.caption, color = c.labelSecondary)
                    Text(text = AudioRepository.formatDuration(sliderRange.endInclusive.toLong()), style = StudioType.mono, color = c.label)
                }
            }
        }
    }
}

@Composable
internal fun ItemMetadataCard(
    probe: MediaProbe,
    format: OutputFormat,
    title: String,
    artist: String,
    album: String,
    genre: String,
    albumArtUri: String?,
    onTitleChange: (String) -> Unit,
    onArtistChange: (String) -> Unit,
    onAlbumChange: (String) -> Unit,
    onGenreChange: (String) -> Unit,
    onPickCover: () -> Unit,
    onClearCover: () -> Unit
) {
    val c = Studio.colors
    val fieldColors = studioTextFieldColors()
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
                Text(text = "AUDIO METADATA & TAGS", style = StudioType.sectionLabel, color = c.labelSecondary)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .clickable {
                            onTitleChange(
                                NamingEngine.applyTemplate(
                                    template = NamingEngine.DEFAULT_TEMPLATE,
                                    sourceName = probe.displayName,
                                    format = format.ext
                                ).substringBeforeLast(".")
                            )
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(13.dp))
                    Text(text = "Auto Clean", style = StudioType.caption, color = c.accent)
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                label = { Text("Title") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = artist,
                onValueChange = onArtistChange,
                label = { Text("Artist") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = album,
                    onValueChange = onAlbumChange,
                    label = { Text("Album") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = fieldColors
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = onGenreChange,
                    label = { Text("Genre") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = fieldColors
                )
            }

            val previewCoverUri = albumArtUri ?: probe.thumbnailUri
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .glass(Studio.pill)
                    .clickable { onPickCover() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (previewCoverUri != null) {
                        AlbumCoverArt(
                            albumArtUri = previewCoverUri,
                            title = title,
                            size = 34.dp,
                            cornerRadius = 8.dp
                        )
                    } else {
                        Icon(imageVector = Icons.Default.Image, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = when {
                            albumArtUri != null -> "Custom Artwork Attached"
                            probe.thumbnailUri != null -> "Video Frame Cover (Tap to Replace)"
                            else -> "Select Album Artwork"
                        },
                        style = StudioType.subhead,
                        color = if (previewCoverUri != null) c.accent else c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (albumArtUri != null) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .clickable { onClearCover() }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Reset",
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = c.danger
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ItemFxTogglesCard(
    gainMultiplier: Float,
    noiseReduction: Boolean,
    trimSilence: Boolean,
    fadeInOut: Boolean,
    transcribe: Boolean,
    lyrics: Boolean,
    onGainChange: (Float) -> Unit,
    onNoiseReductionChange: (Boolean) -> Unit,
    onTrimSilenceChange: (Boolean) -> Unit,
    onFadeInOutChange: (Boolean) -> Unit,
    onTranscribeChange: (Boolean) -> Unit,
    onLyricsChange: (Boolean) -> Unit
) {
    val c = Studio.colors
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "VOLUME GAIN", style = StudioType.sectionLabel, color = c.labelSecondary)
                Text(
                    text = "${(gainMultiplier * 100).toInt()}%",
                    style = StudioType.mono,
                    color = c.accent
                )
            }
            Slider(
                value = gainMultiplier,
                onValueChange = onGainChange,
                valueRange = 0.5f..3.0f,
                steps = 5,
                colors = SliderDefaults.colors(
                    thumbColor = c.accent,
                    activeTrackColor = c.accent,
                    inactiveTrackColor = c.separator
                )
            )
            Hairline()
            ItemFxSwitchRow(
                title = "Noise Gate & Clarity Filter",
                subtitle = "80 Hz rumble filter + quiet floor gate",
                checked = noiseReduction,
                onCheckedChange = onNoiseReductionChange
            )
            Hairline()
            ItemFxSwitchRow(
                title = "Auto-Trim Silence",
                subtitle = "Strip leading & trailing silence",
                checked = trimSilence,
                onCheckedChange = onTrimSilenceChange
            )
            Hairline()
            ItemFxSwitchRow(
                title = "Fade In / Out",
                subtitle = "Smooth 2s entry and exit",
                checked = fadeInOut,
                onCheckedChange = onFadeInOutChange
            )
            Hairline()
            ItemFxSwitchRow(
                title = "Speech Transcription",
                subtitle = "Extract subtitles or auto-transcribe with Gemini AI",
                checked = transcribe,
                onCheckedChange = onTranscribeChange
            )
            Hairline()
            ItemFxSwitchRow(
                title = "Synced Lyrics Editor",
                subtitle = "Extract captions or auto-sync LRC via Gemini AI",
                checked = lyrics,
                onCheckedChange = onLyricsChange
            )
        }
    }
}

@Composable
private fun ItemFxSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = StudioType.body, color = c.label)
            Text(text = subtitle, style = StudioType.caption, color = c.labelSecondary)
        }
        StudioSwitch(
            checked = checked,
            onCheckedChange = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(it)
            }
        )
    }
}
