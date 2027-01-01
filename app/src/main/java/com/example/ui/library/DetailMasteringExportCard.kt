package com.example.ui.library

import android.os.Build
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.domain.AudioQualityScorer
import com.example.domain.LoudnessHeadroomState
import com.example.domain.LoudnessTargetEvaluator
import com.example.domain.MasteringLufsTarget
import com.example.domain.OutputFormat
import com.example.dsp.AudioEqualizerHelper
import com.example.dsp.ChapterMarker
import com.example.dsp.ClarityDynamicsState
import com.example.dsp.DeadAirRemover
import com.example.dsp.HumNotchPreset
import com.example.engine.CapabilityProber
import com.example.text.ShowNotesBuilder
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioFilterChip
import com.example.ui.components.StudioSwitch
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailMasteringExportCard(
    record: AudioEntity,
    isBusy: Boolean,
    hasActiveFx: Boolean,
    playbackSpeed: Float,
    playbackPitch: Float,
    masteringCompress: Boolean,
    masteringVocalRemover: Boolean,
    onMasteringCompressChange: (Boolean) -> Unit,
    onMasteringVocalRemoverChange: (Boolean) -> Unit,
    onTranscodeFormat: (OutputFormat) -> Unit,
    onBakePlaybackEffects: () -> Unit,
    onMasterCleanPodcast: () -> Unit,
    masteringBypassActive: Boolean = false,
    onToggleMasteringBypass: () -> Unit = {},
    clarityDynamics: ClarityDynamicsState = ClarityDynamicsState(),
    hasGainEnvelope: Boolean = false,
    chapters: List<ChapterMarker> = emptyList(),
    onEmbedChaptersInMp3: (List<ChapterMarker>) -> Unit = {},
    vocalRemoverStrength: Float = 0.92f,
    onVocalRemoverStrengthChange: (Float) -> Unit = {},
    humNotchPreset: HumNotchPreset = HumNotchPreset.OFF,
    onHumNotchPresetChange: (HumNotchPreset) -> Unit = {},
    onRemoveDeadAir: () -> Unit = {},
    onShowMessage: (String) -> Unit = {}
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    GroupedCard {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = Icons.Default.Transform, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                Text(text = Studio.formatSectionLabel("TRANSCODE & FX RENDER"), style = StudioType.sectionLabel, color = c.labelSecondary)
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
                    if (caps.hasOpus && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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

            Text(text = Studio.formatSectionLabel("MASTERING DSP"), style = StudioType.sectionLabel, color = c.labelSecondary)

            // Streaming LUFS Target Selector & Live Delta Readout
            var selectedLufsTarget by rememberSaveable(record.id) {
                mutableStateOf(MasteringLufsTarget.STREAMING_14.name)
            }
            val activeLufsTarget = remember(selectedLufsTarget) {
                MasteringLufsTarget.entries.firstOrNull { it.name == selectedLufsTarget }
                    ?: MasteringLufsTarget.STREAMING_14
            }
            val quality = remember(record.id, record.format, record.sampleRateHz, record.bitrateKbps, record.channels, record.waveformPoints) {
                AudioQualityScorer.analyzeTrack(record)
            }
            val lufsEstimate = remember(quality.estimatedLufs, quality.peakDbfs, activeLufsTarget) {
                LoudnessTargetEvaluator.evaluate(quality.estimatedLufs?.toDouble(), quality.peakDbfs?.toDouble(), activeLufsTarget)
            }
            val stateColor = when (lufsEstimate.state) {
                LoudnessHeadroomState.ON_TARGET -> c.success
                LoudnessHeadroomState.NEEDS_BOOST -> c.accent
                LoudnessHeadroomState.HOT_TRIM -> c.warning
                LoudnessHeadroomState.CLIP_RISK -> c.danger
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.surfaceHighlight.copy(alpha = if (c.isDark) 0.55f else 0.72f))
                    .border(0.65.dp, c.glassStroke, RoundedCornerShape(14.dp))
                    .padding(12.dp)
                    .testTag("lufs_target_panel"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LOUDNESS TARGET",
                        style = StudioType.mono,
                        color = c.labelSecondary
                    )
                    Text(
                        text = "${lufsEstimate.formattedDelta} · ${lufsEstimate.state.label}",
                        style = StudioType.mono,
                        fontWeight = FontWeight.SemiBold,
                        color = stateColor,
                        modifier = Modifier.testTag("lufs_delta_readout")
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MasteringLufsTarget.entries.forEach { target ->
                        StudioFilterChip(
                            label = "${target.label} ${target.shortLabel}",
                            selected = target == activeLufsTarget,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedLufsTarget = target.name
                            },
                            modifier = Modifier.testTag("lufs_target_${target.name.lowercase()}")
                        )
                    }
                }
                com.example.ui.components.StudioProgress(
                    fraction = lufsEstimate.headroomFraction,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = activeLufsTarget.summary + (quality.estimatedLufs?.let {
                        String.format(java.util.Locale.US, " · Est. %.1f LUFS", it)
                    } ?: ""),
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }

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
                        text = if (AudioEqualizerHelper.supportsRealtimeDynamics) {
                            "Live soft-knee leveling during playback & offline when baking FX"
                        } else {
                            "Soft-knee leveling applied offline when rendering FX copy"
                        },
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

            if (supportsStereoVocalRemover && masteringVocalRemover) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Vocal Isolation Strength",
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                        Text(
                            text = "${(vocalRemoverStrength * 100f).toInt()}%",
                            style = StudioType.mono,
                            color = c.accent
                        )
                    }
                    Slider(
                        value = vocalRemoverStrength.coerceIn(0.2f, 1.0f),
                        onValueChange = onVocalRemoverStrengthChange,
                        valueRange = 0.2f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = c.accent,
                            activeTrackColor = c.accent,
                            inactiveTrackColor = c.separator
                        ),
                        modifier = Modifier.testTag("detail_vocal_strength_slider")
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "HUM & RUMBLE NOTCH",
                    style = StudioType.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = c.labelSecondary
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HumNotchPreset.entries.forEach { preset ->
                        StudioFilterChip(
                            label = preset.label,
                            selected = preset == humNotchPreset,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onHumNotchPresetChange(preset)
                            },
                            modifier = Modifier.testTag("detail_hum_notch_${preset.name.lowercase()}")
                        )
                    }
                }
                if (humNotchPreset != HumNotchPreset.OFF) {
                    Text(
                        text = humNotchPreset.summary,
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
            }

            // Compact 1-tap A/B Mastering Compare toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (masteringBypassActive) c.warning.copy(alpha = 0.14f) else c.accentSoft)
                    .border(
                        0.75.dp,
                        if (masteringBypassActive) c.warning.copy(alpha = 0.45f) else c.accent.copy(alpha = 0.35f),
                        RoundedCornerShape(12.dp)
                    )
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleMasteringBypass()
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("detail_ab_compare_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                    contentDescription = "Toggle A/B mastering comparison",
                    tint = if (masteringBypassActive) c.warning else c.accent,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (masteringBypassActive) "A/B Compare: Original (Bypassed)" else "A/B Compare: Mastered (Active FX)",
                        style = StudioType.footnote,
                        fontWeight = FontWeight.SemiBold,
                        color = c.label
                    )
                    Text(
                        text = if (masteringBypassActive) "Tap to hear EQ & Compressor applied" else "Tap to audition raw unmastered audio",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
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
                    buildList {
                        add("Speed ${playbackSpeed}x")
                        add("Pitch ${playbackPitch}x")
                        if (masteringCompress) add("Compressor")
                        if (supportsStereoVocalRemover && masteringVocalRemover) add("Vocal Remover ${(vocalRemoverStrength * 100f).toInt()}%")
                        if (humNotchPreset != HumNotchPreset.OFF) add(humNotchPreset.label)
                        if (clarityDynamics.noiseGate.enabled) add("Noise Gate")
                        if (clarityDynamics.deEsser.enabled) add("De-Esser")
                        if (clarityDynamics.vocalClarity.enabled) add("Vocal Clarity")
                        if (hasGainEnvelope) add("Gain Envelope")
                    }.joinToString(prefix = "Active FX ready to bake: ", separator = " • ")
                } else {
                    "Adjust Speed, Pitch, Equalizer, Hum Notch, Clarity DSP, or Gain Envelope to render an FX copy."
                },
                style = StudioType.caption,
                color = c.labelSecondary
            )

            Hairline()

            SecondaryButton(
                text = if (isBusy) "Mastering Clean Podcast..." else "One-Tap Clean Podcast Master",
                icon = Icons.Default.AutoAwesome,
                enabled = !isBusy,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMasterCleanPodcast()
                },
                modifier = Modifier.testTag("master_clean_podcast_button")
            )
            Text(
                text = "Applies mono speech mixdown, 80 Hz rumble cut, silence trim, vocal boost & -16 LUFS compressor.",
                style = StudioType.caption,
                color = c.labelSecondary
            )

            val deadAirEst = remember(record.waveformList, record.durationMs) {
                DeadAirRemover.estimateSavingsFromWaveform(record.waveformList, record.durationMs)
            }
            SecondaryButton(
                text = if (deadAirEst.pauseCount > 0) {
                    val estSec = String.format(java.util.Locale.US, "%.1f", deadAirEst.estimatedRemovedMs / 1000f)
                    "Remove Dead Air (~${estSec}s)"
                } else {
                    "Remove Dead Air Pauses"
                },
                icon = Icons.Default.ContentCut,
                enabled = !isBusy,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRemoveDeadAir()
                },
                modifier = Modifier.testTag("detail_remove_dead_air_btn")
            )
            Text(
                text = if (deadAirEst.pauseCount > 0) {
                    "Detects ~${deadAirEst.pauseCount} long silence gap(s). Compacts pauses to 220 ms naturally."
                } else {
                    "Scans waveform and compacts pauses longer than 700 ms into a clean WAV copy."
                },
                style = StudioType.caption,
                color = c.labelSecondary
            )

            Hairline()

            Text(text = "CREATOR PUBLISHING", style = StudioType.sectionLabel, color = c.labelSecondary)

            SecondaryButton(
                text = "Copy YouTube Chapters",
                icon = Icons.Default.ContentCopy,
                enabled = !isBusy,
                onClick = {
                    val text = ShowNotesBuilder.buildYouTubeTimestampChapters(chapters)
                    clipboard.setText(AnnotatedString(text))
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onShowMessage("Copied YouTube timestamp chapters")
                },
                modifier = Modifier.testTag("copy_youtube_chapters_btn")
            )

            val fmtUpper = record.format.uppercase()
            if (fmtUpper == "MP3" || fmtUpper == "M4A" || fmtUpper == "MP4") {
                SecondaryButton(
                    text = if (chapters.isEmpty()) "Add Chapters to Embed ($fmtUpper)" else "Embed ${chapters.size} Chapters in $fmtUpper",
                    icon = Icons.Default.BookmarkAdd,
                    enabled = !isBusy && chapters.isNotEmpty(),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onEmbedChaptersInMp3(chapters)
                    },
                    modifier = Modifier.testTag("embed_chapters_btn")
                )
            }
        }
    }
}
