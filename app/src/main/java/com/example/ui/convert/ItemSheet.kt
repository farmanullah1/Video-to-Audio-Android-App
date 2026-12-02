package com.example.ui.convert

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioRepository
import com.example.domain.ConversionEstimator
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.engine.CapabilityProber
import com.example.engine.EngineRouter
import com.example.naming.NamingEngine
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioSwitch
import com.example.ui.components.studioTextFieldColors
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
    val noiseReduction: Boolean = false,
    val trimSilence: Boolean = false,
    val transcribe: Boolean,
    val lyrics: Boolean
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemSheet(
    probe: MediaProbe,
    currentSettings: ItemCustomSettings,
    onSave: (ItemCustomSettings) -> Unit,
    onDismiss: () -> Unit,
    globalOptions: GlobalConversionOptions = GlobalConversionOptions()
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val caps = remember { CapabilityProber.probe() }

    val maxDuration = remember(probe.durationMs) {
        probe.durationMs?.toFloat()?.coerceAtLeast(1000f) ?: 60_000f
    }

    var sliderRange by remember(currentSettings) {
        val initialStart = currentSettings.startMs.toFloat().coerceIn(0f, maxDuration)
        val initialEnd = if (currentSettings.endMs > initialStart) {
            currentSettings.endMs.toFloat().coerceIn(initialStart, maxDuration)
        } else {
            maxDuration
        }
        mutableStateOf(initialStart..initialEnd)
    }

    var title by remember(currentSettings.title) { mutableStateOf(currentSettings.title) }
    var artist by remember(currentSettings.artist) { mutableStateOf(currentSettings.artist) }
    var album by remember(currentSettings.album) { mutableStateOf(currentSettings.album) }
    var genre by remember(currentSettings.genre) { mutableStateOf(currentSettings.genre) }
    var albumArtUri by remember(currentSettings.albumArtUri) { mutableStateOf(currentSettings.albumArtUri) }

    var trackIndex by remember(currentSettings.selectedTrackIndex) { mutableIntStateOf(currentSettings.selectedTrackIndex) }
    var format by remember(currentSettings.format) { mutableStateOf(currentSettings.format) }
    val bitrateKbps by remember(currentSettings.bitrateKbps) { mutableIntStateOf(currentSettings.bitrateKbps) }
    val gainMultiplier by remember(currentSettings.gainMultiplier) { mutableFloatStateOf(currentSettings.gainMultiplier) }
    var fadeInOut by remember(currentSettings.fadeInOut) { mutableStateOf(currentSettings.fadeInOut) }
    var noiseReduction by remember(currentSettings.noiseReduction) { mutableStateOf(currentSettings.noiseReduction) }
    var trimSilence by remember(currentSettings.trimSilence) { mutableStateOf(currentSettings.trimSilence) }
    var transcribe by remember(currentSettings.transcribe) { mutableStateOf(currentSettings.transcribe) }
    var lyrics by remember(currentSettings.lyrics) { mutableStateOf(currentSettings.lyrics) }

    val fieldColors = studioTextFieldColors()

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
        shape = Studio.sheetShape,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Edit Item & Metadata", style = StudioType.title, color = c.label)
                    Text(
                        text = probe.displayName,
                        style = StudioType.footnote,
                        color = c.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            if (probe.probeError != null) {
                StudioErrorBanner(
                    title = "Source Audio Issue",
                    message = probe.probeError
                )
            }

            if (probe.audioTracks.size > 1) {
                GroupedCard {
                    Text(
                        text = "AUDIO TRACK",
                        style = StudioType.sectionLabel,
                        color = c.labelSecondary,
                        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp)
                    )
                    probe.audioTracks.forEachIndexed { i, track ->
                        val active = track.index == trackIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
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

            val estimatedItemBytes = remember(
                probe,
                format,
                bitrateKbps,
                sliderRange,
                trackIndex,
                globalOptions
            ) {
                ConversionEstimator.estimateProbeBytes(
                    probe = probe,
                    custom = currentSettings.copy(
                        startMs = sliderRange.start.toLong(),
                        endMs = sliderRange.endInclusive.toLong(),
                        selectedTrackIndex = trackIndex,
                        format = format,
                        bitrateKbps = bitrateKbps
                    ),
                    global = globalOptions
                )
            }
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "ITEM OUTPUT FORMAT", style = StudioType.sectionLabel, color = c.labelSecondary)
                        Text(
                            text = "Est. ~${AudioRepository.formatFileSize(estimatedItemBytes)}",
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
                                    .clickable { format = fmt }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isFallback) "${fmt.label}*" else fmt.label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Color.White else c.label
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = "Start", style = StudioType.caption, color = c.labelSecondary)
                            Text(text = AudioRepository.formatDuration(sliderRange.start.toLong()), style = StudioType.mono, color = c.label)
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .clickable { sliderRange = 0f..maxDuration }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "Reset Trim", style = StudioType.caption, color = c.accent, fontWeight = FontWeight.SemiBold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(text = "End", style = StudioType.caption, color = c.labelSecondary)
                            Text(text = AudioRepository.formatDuration(sliderRange.endInclusive.toLong()), style = StudioType.mono, color = c.label)
                        }
                    }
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
                        Text(text = "AUDIO METADATA & TAGS", style = StudioType.sectionLabel, color = c.labelSecondary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .background(c.accentSoft)
                                .clickable {
                                    title = NamingEngine.applyTemplate(
                                        template = NamingEngine.DEFAULT_TEMPLATE,
                                        sourceName = probe.displayName,
                                        format = format.ext
                                    ).substringBeforeLast(".")
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(13.dp))
                            Text(text = "Auto Clean", style = StudioType.caption, color = c.accent)
                        }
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
                            colors = fieldColors
                        )
                        OutlinedTextField(
                            value = genre,
                            onValueChange = { genre = it },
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
                            .clip(Studio.pill)
                            .background(c.surfaceElevated)
                            .border(0.75.dp, c.separator, Studio.pill)
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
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
                                    .clickable { albumArtUri = null }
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

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Noise Gate & Clarity Filter", style = StudioType.body, color = c.label)
                            Text(text = "80 Hz rumble filter + quiet floor gate", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = noiseReduction,
                            onCheckedChange = { noiseReduction = it }
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Auto-Trim Silence", style = StudioType.body, color = c.label)
                            Text(text = "Strip leading & trailing silence", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = trimSilence,
                            onCheckedChange = { trimSilence = it }
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Fade In / Out", style = StudioType.body, color = c.label)
                            Text(text = "Smooth 2s entry and exit", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = fadeInOut,
                            onCheckedChange = { fadeInOut = it }
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Speech Transcription", style = StudioType.body, color = c.label)
                            Text(text = "Extract subtitles or auto-transcribe with Gemini AI", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = transcribe,
                            onCheckedChange = { transcribe = it }
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Synced Lyrics Editor", style = StudioType.body, color = c.label)
                            Text(text = "Extract captions or auto-sync LRC via Gemini AI", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = lyrics,
                            onCheckedChange = { lyrics = it }
                        )
                    }
                }
            }

            PrimaryButton(
                text = "Save Item Settings",
                onClick = {
                    val safeTitle = title.trim().ifEmpty {
                        probe.displayName.substringBeforeLast(".")
                    }
                    onSave(
                        ItemCustomSettings(
                            title = safeTitle,
                            artist = artist.trim().ifEmpty { "Video to Audio Tool" },
                            album = album.trim(),
                            genre = genre.trim().ifEmpty { "General" },
                            albumArtUri = albumArtUri,
                            startMs = sliderRange.start.toLong(),
                            endMs = sliderRange.endInclusive.toLong(),
                            selectedTrackIndex = trackIndex,
                            hasCustomSettings = true,
                            format = format,
                            bitrateKbps = bitrateKbps,
                            gainMultiplier = gainMultiplier,
                            fadeInOut = fadeInOut,
                            noiseReduction = noiseReduction,
                            trimSilence = trimSilence,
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
