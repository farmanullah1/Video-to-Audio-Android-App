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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.engine.CapabilityProber
import com.example.engine.EngineRouter
import com.example.naming.NamingEngine
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

data class GlobalConversionOptions(
    val preset: Preset = Preset.MUSIC,
    val format: OutputFormat = OutputFormat.M4A,
    val bitrateKbps: Int = 192,
    val sampleRateHz: Int = 0, // 0 = Match Source, 22050, 44100, 48000
    val channels: Int = 2,
    val namingTemplate: String = NamingEngine.DEFAULT_TEMPLATE,
    val gainMultiplier: Float = 1.0f,
    val normalizeLoudness: Boolean = true,
    val fadeInOut: Boolean = false,
    val noiseReduction: Boolean = false,
    val trimSilence: Boolean = false,
    val transcribe: Boolean = false,
    val lyrics: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OptionsSheet(
    initialOptions: GlobalConversionOptions,
    onOpenCustomPresets: () -> Unit = {},
    onSave: (GlobalConversionOptions) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val caps = remember { CapabilityProber.probe() }

    var preset by remember { mutableStateOf(initialOptions.preset) }
    var format by remember { mutableStateOf(initialOptions.format) }
    var bitrateKbps by remember { mutableIntStateOf(initialOptions.bitrateKbps) }
    var sampleRateHz by remember { mutableIntStateOf(initialOptions.sampleRateHz) }
    var channels by remember { mutableIntStateOf(initialOptions.channels) }
    val namingTemplate by remember { mutableStateOf(initialOptions.namingTemplate) }
    var gainMultiplier by remember { mutableFloatStateOf(initialOptions.gainMultiplier) }
    var normalizeLoudness by remember { mutableStateOf(initialOptions.normalizeLoudness) }
    var fadeInOut by remember { mutableStateOf(initialOptions.fadeInOut) }
    var noiseReduction by remember { mutableStateOf(initialOptions.noiseReduction) }
    var trimSilence by remember { mutableStateOf(initialOptions.trimSilence) }
    var transcribe by remember { mutableStateOf(initialOptions.transcribe) }
    var lyrics by remember { mutableStateOf(initialOptions.lyrics) }

    fun applyPreset(p: Preset) {
        preset = p
        when (p) {
            Preset.MUSIC -> {
                format = OutputFormat.M4A
                bitrateKbps = 192
                sampleRateHz = 0
                channels = 2
            }
            Preset.VOICE -> {
                format = OutputFormat.M4A
                bitrateKbps = 64
                sampleRateHz = 22050
                channels = 1
                noiseReduction = true
            }
            Preset.PODCAST -> {
                format = if (caps.hasMp3) OutputFormat.MP3 else OutputFormat.M4A
                bitrateKbps = 96
                sampleRateHz = 44100
                channels = 1
                normalizeLoudness = true
            }
            Preset.CLEAN_PODCAST -> {
                format = if (caps.hasMp3) OutputFormat.MP3 else OutputFormat.M4A
                bitrateKbps = 96
                sampleRateHz = 44100
                channels = 1
                normalizeLoudness = true
                noiseReduction = true
                trimSilence = true
            }
            Preset.RINGTONE -> {
                format = OutputFormat.M4A
                bitrateKbps = 128
                sampleRateHz = 44100
                channels = 2
            }
            Preset.ORIGINAL -> {
                format = OutputFormat.ORIGINAL
                sampleRateHz = 0
                channels = 2
            }
            Preset.LOSSLESS -> {
                format = if (caps.hasFlac) OutputFormat.FLAC else OutputFormat.WAV
                sampleRateHz = 48000
                channels = 2
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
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
                    Text(text = "Conversion Options", style = StudioType.title, color = c.label)
                    Text(text = "Presets, format, sample rate & audio DSP", style = StudioType.footnote, color = c.labelSecondary)
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "ONE-TAP PRESET", style = StudioType.sectionLabel, color = c.labelSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Preset.entries.forEach { p ->
                            val active = p == preset
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable { applyPreset(p) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("preset_${p.name}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = p.label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Studio.onAccent else c.label
                                )
                            }
                        }
                    }
                    Text(text = preset.description, style = StudioType.footnote, color = c.labelSecondary)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.surfaceElevated)
                            .border(0.75.dp, c.separator, Studio.pill)
                            .clickable { onOpenCustomPresets() }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("open_custom_presets_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Custom Presets & JSON Templates",
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = c.accent
                        )
                    }
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = "OUTPUT FORMAT", style = StudioType.sectionLabel, color = c.labelSecondary)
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
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("format_${fmt.name}"),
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
                            text = "*No native ${format.name} hardware/software encoder found on this device — saves an honest M4A (AAC) file instead.",
                            style = StudioType.caption,
                            color = c.warning
                        )
                    }
                }
            }

            if (format.hasBitrate) {
                GroupedCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                        .clip(Studio.pill)
                                        .background(if (active) c.accent else c.surfaceElevated)
                                        .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                        .clickable { bitrateKbps = br }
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

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = "SAMPLE RATE & CHANNELS", style = StudioType.sectionLabel, color = c.labelSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            0 to "Source",
                            22050 to "22.05 kHz",
                            44100 to "44.1 kHz",
                            48000 to "48 kHz"
                        ).forEach { (rate, label) ->
                            val active = rate == sampleRateHz
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable { sampleRateHz = rate }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("sample_rate_$rate"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Studio.onAccent else c.label
                                )
                            }
                        }
                    }
                    Hairline()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(1 to "Mono (1ch)", 2 to "Stereo (2ch)").forEach { (ch, label) ->
                            val active = ch == channels
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable { channels = ch }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = StudioType.caption,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) Studio.onAccent else c.label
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                normalizeLoudness = !normalizeLoudness
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "EBU R128 Normalization", style = StudioType.body, color = c.label)
                            Text(text = "Broadcast loudness leveling (-14 LUFS)", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = normalizeLoudness,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                normalizeLoudness = it
                            }
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                noiseReduction = !noiseReduction
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Noise Gate & Clarity Filter", style = StudioType.body, color = c.label)
                            Text(text = "80 Hz rumble cut + quiet floor gating", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = noiseReduction,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                noiseReduction = it
                            },
                            modifier = Modifier.testTag("options_noise_gate_switch")
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                trimSilence = !trimSilence
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Auto-Trim Silence", style = StudioType.body, color = c.label)
                            Text(text = "Strip leading & trailing dead air", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = trimSilence,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                trimSilence = it
                            },
                            modifier = Modifier.testTag("options_trim_silence_switch")
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                fadeInOut = !fadeInOut
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Fade In / Out", style = StudioType.body, color = c.label)
                            Text(text = "2s smooth boundary transitions", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = fadeInOut,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                fadeInOut = it
                            }
                        )
                    }
                }
            }

            GroupedCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                transcribe = !transcribe
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Speech Transcription", style = StudioType.body, color = c.label)
                            Text(text = "Extract subtitles or auto-transcribe with Gemini AI", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = transcribe,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                transcribe = it
                            }
                        )
                    }
                    Hairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lyrics = !lyrics
                            }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(text = "Synced Lyrics Editor", style = StudioType.body, color = c.label)
                            Text(text = "Extract captions or auto-sync LRC via Gemini AI", style = StudioType.caption, color = c.labelSecondary)
                        }
                        StudioSwitch(
                            checked = lyrics,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lyrics = it
                            }
                        )
                    }
                }
            }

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
