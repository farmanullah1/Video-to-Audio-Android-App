package com.example.ui.convert

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioRepository
import com.example.domain.AudioTrack
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.naming.NamingEngine
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SettingsRow
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

data class ItemCustomSettings(
    val title: String,
    val artist: String,
    val album: String = "",
    val genre: String = "General",
    val albumArtUri: String? = null,
    val startMs: Long,
    val endMs: Long,
    val selectedTrackIndex: Int,
    val hasCustomSettings: Boolean,
    val format: OutputFormat,
    val bitrateKbps: Int,
    val gainMultiplier: Float,
    val fadeInOut: Boolean,
    val transcribe: Boolean,
    val lyrics: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSheet(
    probe: MediaProbe,
    currentSettings: ItemCustomSettings,
    onSave: (ItemCustomSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val maxDuration = remember(probe.durationMs) {
        probe.durationMs?.toFloat()?.coerceAtLeast(1000f) ?: 60_000f
    }

    var sliderRange by remember(currentSettings) {
        val initialStart = currentSettings.startMs.toFloat()
        val initialEnd = if (currentSettings.endMs > 0) currentSettings.endMs.toFloat() else maxDuration
        mutableStateOf(initialStart..initialEnd)
    }

    var title by remember(currentSettings.title) { mutableStateOf(currentSettings.title) }
    var artist by remember(currentSettings.artist) { mutableStateOf(currentSettings.artist) }
    var album by remember(currentSettings.album) { mutableStateOf(currentSettings.album) }
    var genre by remember(currentSettings.genre) { mutableStateOf(currentSettings.genre) }
    var albumArtUri by remember(currentSettings.albumArtUri) { mutableStateOf(currentSettings.albumArtUri) }

    var trackIndex by remember(currentSettings.selectedTrackIndex) { mutableStateOf(currentSettings.selectedTrackIndex) }
    var customOverride by remember(currentSettings.hasCustomSettings) { mutableStateOf(currentSettings.hasCustomSettings) }
    var format by remember(currentSettings.format) { mutableStateOf(currentSettings.format) }
    var bitrateKbps by remember(currentSettings.bitrateKbps) { mutableStateOf(currentSettings.bitrateKbps) }
    var gainMultiplier by remember(currentSettings.gainMultiplier) { mutableFloatStateOf(currentSettings.gainMultiplier) }
    var fadeInOut by remember(currentSettings.fadeInOut) { mutableStateOf(currentSettings.fadeInOut) }
    var transcribe by remember(currentSettings.transcribe) { mutableStateOf(currentSettings.transcribe) }
    var lyrics by remember(currentSettings.lyrics) { mutableStateOf(currentSettings.lyrics) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                albumArtUri = uri.toString()
            }
        }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surfaceElevated,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(c.separator)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "Edit Item & Metadata", style = StudioType.title, color = c.label)
                    Text(text = probe.displayName, style = StudioType.footnote, color = c.labelSecondary, maxLines = 1)
                }
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            // Audio Track Picker (if > 1 track)
            if (probe.audioTracks.size > 1) {
                GroupedCard {
                    Text(
                        text = "AUDIO TRACK",
                        style = StudioType.caption,
                        color = c.labelSecondary,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
                    )
                    probe.audioTracks.forEachIndexed { i, track ->
                        val active = track.index == trackIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { trackIndex = track.index }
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

            // Waveform Range Trimmer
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
                        Text(text = "TRIM RANGE", style = StudioType.caption, color = c.labelSecondary)
                        val trimmedDuration = (sliderRange.endInclusive - sliderRange.start).toLong()
                        Text(
                            text = AudioRepository.formatDuration(trimmedDuration),
                            style = StudioType.mono,
                            color = c.accent
                        )
                    }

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
                        Text(
                            text = "Reset",
                            style = StudioType.subhead,
                            color = c.accent,
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .clickable { sliderRange = 0f..maxDuration }
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(text = "End", style = StudioType.caption, color = c.labelSecondary)
                            Text(text = AudioRepository.formatDuration(sliderRange.endInclusive.toLong()), style = StudioType.mono, color = c.label)
                        }
                    }
                }
            }

            // Name & Metadata Section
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
                        Text(text = "AUDIO METADATA & TAGS", style = StudioType.caption, color = c.labelSecondary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.accent.copy(alpha = 0.12f))
                                .clickable {
                                    title = NamingEngine.applyTemplate(
                                        template = NamingEngine.DEFAULT_TEMPLATE,
                                        sourceName = probe.displayName,
                                        format = format.ext
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(12.dp))
                            Text(text = "Auto Clean", style = StudioType.caption, color = c.accent)
                        }
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = c.label,
                            unfocusedTextColor = c.label,
                            focusedBorderColor = c.accent,
                            unfocusedBorderColor = c.separator
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = artist,
                        onValueChange = { artist = it },
                        label = { Text("Artist") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = c.label,
                            unfocusedTextColor = c.label,
                            focusedBorderColor = c.accent,
                            unfocusedBorderColor = c.separator
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = album,
                            onValueChange = { album = it },
                            label = { Text("Album") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = c.label,
                                unfocusedTextColor = c.label,
                                focusedBorderColor = c.accent,
                                unfocusedBorderColor = c.separator
                            )
                        )
                        OutlinedTextField(
                            value = genre,
                            onValueChange = { genre = it },
                            label = { Text("Genre") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = c.label,
                                unfocusedTextColor = c.label,
                                focusedBorderColor = c.accent,
                                unfocusedBorderColor = c.separator
                            )
                        )
                    }

                    // Album Art Selector Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(Studio.pill)
                            .background(c.surface)
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Image, contentDescription = null, tint = c.accent)
                            Text(
                                text = if (albumArtUri != null) "Album Artwork Attached" else "Select Album Artwork",
                                style = StudioType.subhead,
                                color = if (albumArtUri != null) c.accent else c.label
                            )
                        }
                        if (albumArtUri != null) {
                            Text(
                                text = "Remove",
                                style = StudioType.caption,
                                color = c.danger,
                                modifier = Modifier.clickable { albumArtUri = null }
                            )
                        }
                    }
                }
            }

            // Text Tasks (Transcription & Lyrics)
            GroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Speech Transcription", style = StudioType.body, color = c.label)
                        Text(text = "Generate offline timed speech segments", style = StudioType.caption, color = c.labelSecondary)
                    }
                    Switch(
                        checked = transcribe,
                        onCheckedChange = { transcribe = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent)
                    )
                }
                Hairline()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "Synced Lyrics Editor", style = StudioType.body, color = c.label)
                        Text(text = "Create tap-to-sync LRC lines", style = StudioType.caption, color = c.labelSecondary)
                    }
                    Switch(
                        checked = lyrics,
                        onCheckedChange = { lyrics = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent)
                    )
                }
            }

            // Primary Apply Button
            PrimaryButton(
                text = "Save Settings",
                onClick = {
                    onSave(
                        ItemCustomSettings(
                            title = title,
                            artist = artist,
                            album = album,
                            genre = genre,
                            albumArtUri = albumArtUri,
                            startMs = sliderRange.start.toLong(),
                            endMs = sliderRange.endInclusive.toLong(),
                            selectedTrackIndex = trackIndex,
                            hasCustomSettings = true,
                            format = format,
                            bitrateKbps = bitrateKbps,
                            gainMultiplier = gainMultiplier,
                            fadeInOut = fadeInOut,
                            transcribe = transcribe,
                            lyrics = lyrics
                        )
                    )
                    onDismiss()
                }
            )
        }
    }
}
