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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.naming.NamingEngine
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

data class GlobalConversionOptions(
    val preset: Preset = Preset.MUSIC,
    val format: OutputFormat = OutputFormat.MP3,
    val bitrateKbps: Int = 192,
    val sampleRateHz: Int = 44100,
    val channels: Int = 2,
    val namingTemplate: String = NamingEngine.DEFAULT_TEMPLATE,
    val gainMultiplier: Float = 1.0f,
    val normalizeLoudness: Boolean = true,
    val fadeInOut: Boolean = false,
    val transcribe: Boolean = false,
    val lyrics: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OptionsSheet(
    initialOptions: GlobalConversionOptions,
    onSave: (GlobalConversionOptions) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var preset by remember { mutableStateOf(initialOptions.preset) }
    var format by remember { mutableStateOf(initialOptions.format) }
    var bitrateKbps by remember { mutableIntStateOf(initialOptions.bitrateKbps) }
    var sampleRateHz by remember { mutableIntStateOf(initialOptions.sampleRateHz) }
    var channels by remember { mutableIntStateOf(initialOptions.channels) }
    var namingTemplate by remember { mutableStateOf(initialOptions.namingTemplate) }
    var gainMultiplier by remember { mutableFloatStateOf(initialOptions.gainMultiplier) }
    var normalizeLoudness by remember { mutableStateOf(initialOptions.normalizeLoudness) }
    var fadeInOut by remember { mutableStateOf(initialOptions.fadeInOut) }
    var transcribe by remember { mutableStateOf(initialOptions.transcribe) }
    var lyrics by remember { mutableStateOf(initialOptions.lyrics) }

    fun applyPreset(p: Preset) {
        preset = p
        when (p) {
            Preset.MUSIC -> {
                format = OutputFormat.M4A
                bitrateKbps = 192
                sampleRateHz = 44100
                channels = 2
            }
            Preset.VOICE -> {
                format = OutputFormat.M4A
                bitrateKbps = 64
                sampleRateHz = 44100
                channels = 1
            }
            Preset.PODCAST -> {
                format = OutputFormat.MP3
                bitrateKbps = 96
                sampleRateHz = 44100
                channels = 1
            }
            Preset.RINGTONE -> {
                format = OutputFormat.M4A
                bitrateKbps = 128
                sampleRateHz = 44100
                channels = 2
            }
            Preset.ORIGINAL -> {
                format = OutputFormat.ORIGINAL
                channels = 2
            }
            Preset.LOSSLESS -> {
                format = OutputFormat.WAV
                sampleRateHz = 48000
                channels = 2
            }
        }
    }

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
                    Text(text = "Conversion Options", style = StudioType.title, color = c.label)
                    Text(text = "Global presets & studio audio settings", style = StudioType.footnote, color = c.labelSecondary)
                }
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            // Quick Presets
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "ONE-TAP PRESET", style = StudioType.caption, color = c.labelSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Preset.values().forEach { p ->
                            val active = p == preset
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.6.dp, if (active) c.accent else c.separator, RoundedCornerShape(12.dp))
                                    .clickable { applyPreset(p) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                                    .testTag("preset_${p.name}")
                            ) {
                                Text(
                                    text = p.label,
                                    style = StudioType.subhead,
                                    color = if (active) Color.White else c.label
                                )
                            }
                        }
                    }
                    Text(text = preset.description, style = StudioType.footnote, color = c.labelSecondary)
                }
            }

            // Format Selection
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "OUTPUT FORMAT", style = StudioType.caption, color = c.labelSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutputFormat.values().forEach { fmt ->
                            val active = fmt == format
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.6.dp, if (active) c.accent else c.separator, RoundedCornerShape(12.dp))
                                    .clickable { format = fmt }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("format_${fmt.name}")
                            ) {
                                Text(
                                    text = fmt.label,
                                    style = StudioType.subhead,
                                    color = if (active) Color.White else c.label
                                )
                            }
                        }
                    }
                }
            }

            // Bitrate & Channels (if format supports bitrate)
            if (format.hasBitrate) {
                GroupedCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "TARGET BITRATE", style = StudioType.caption, color = c.labelSecondary)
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
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) c.accent else c.surfaceElevated)
                                        .border(0.6.dp, if (active) c.accent else c.separator, RoundedCornerShape(10.dp))
                                    .clickable { bitrateKbps = br }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "$br k",
                                        style = StudioType.caption,
                                        color = if (active) Color.White else c.label
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Channels & Sample Rate
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "CHANNELS & AUDIO SPECS", style = StudioType.caption, color = c.labelSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1 to "Mono (1ch)", 2 to "Stereo (2ch)").forEach { (ch, label) ->
                            val active = ch == channels
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.6.dp, if (active) c.accent else c.separator, RoundedCornerShape(10.dp))
                                    .clickable { channels = ch }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = StudioType.subhead,
                                    color = if (active) Color.White else c.label
                                )
                            }
                        }
                    }
                }
            }

            // Audio Boost & Fade
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "VOLUME GAIN", style = StudioType.caption, color = c.labelSecondary)
                        Text(
                            text = "${(gainMultiplier * 100).toInt()}%",
                            style = StudioType.mono,
                            color = c.accent
                        )
                    }
                    Slider(
                        value = gainMultiplier,
                        onValueChange = { gainMultiplier = it },
                        valueRange = 0.5f..3.0f,
                        steps = 5,
                        colors = SliderDefaults.colors(
                            thumbColor = c.accent,
                            activeTrackColor = c.accent,
                            inactiveTrackColor = c.separator
                        )
                    )
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = "EBU R128 Normalization", style = StudioType.body, color = c.label)
                            Text(text = "Broadcast loudness leveling (-14 LUFS)", style = StudioType.caption, color = c.labelSecondary)
                        }
                        Switch(
                            checked = normalizeLoudness,
                            onCheckedChange = { normalizeLoudness = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent)
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = "Fade In / Out", style = StudioType.body, color = c.label)
                            Text(text = "2s smooth boundary transitions", style = StudioType.caption, color = c.labelSecondary)
                        }
                        Switch(
                            checked = fadeInOut,
                            onCheckedChange = { fadeInOut = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent)
                        )
                    }
                }
            }

            // Text Suite
            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = "Speech Transcription", style = StudioType.body, color = c.label)
                            Text(text = "Generate SRT / VTT transcripts", style = StudioType.caption, color = c.labelSecondary)
                        }
                        Switch(
                            checked = transcribe,
                            onCheckedChange = { transcribe = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent)
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(text = "Synced Lyrics Editor", style = StudioType.body, color = c.label)
                            Text(text = "Tap-to-sync LRC format", style = StudioType.caption, color = c.labelSecondary)
                        }
                        Switch(
                            checked = lyrics,
                            onCheckedChange = { lyrics = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = c.accent)
                        )
                    }
                }
            }

            // Apply Button
            PrimaryButton(
                text = "Apply Options",
                onClick = {
                    onSave(
                        GlobalConversionOptions(
                            preset = preset,
                            format = format,
                            bitrateKbps = bitrateKbps,
                            sampleRateHz = sampleRateHz,
                            channels = channels,
                            namingTemplate = namingTemplate,
                            gainMultiplier = gainMultiplier,
                            normalizeLoudness = normalizeLoudness,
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
