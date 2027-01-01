package com.example.ui.settings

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.CustomizationListOps
import com.example.domain.CustomizationSection
import com.example.domain.StudioCustomizationConfig
import com.example.domain.TransportControlKey
import com.example.domain.WaveformBarThickness
import com.example.domain.WaveformSymmetry
import com.example.domain.ZenDeckStyle
import com.example.domain.ZenTurntableRpm
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioSwitch
import com.example.ui.components.TextAction
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsPlayerCustomExtraCard(
    config: StudioCustomizationConfig,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit,
    onResetSection: (CustomizationSection) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    val speedPresets = CustomizationListOps.normalizeSpeedPresets(config.quickSpeedPresets)
    val orderedTransport = TransportControlKey.normalizeOrder(config.transportControlOrder)

    GroupedCard(modifier = Modifier.testTag("settings_player_extra_card")) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("PLAYER & VISUALIZER PRO"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }
                TextAction(
                    text = "Reset",
                    onClick = {
                        haptics.confirm()
                        onResetSection(CustomizationSection.PLAYER)
                    },
                    modifier = Modifier.testTag("reset_section_player")
                )
            }

            // Waveform Bar Thickness & Symmetry
            Text("Waveform Bar Thickness", style = StudioType.body, color = c.label)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WaveformBarThickness.entries.forEach { t ->
                    val selected = config.waveformBarThickness == t
                    SelectablePill(
                        label = t.label,
                        selected = selected,
                        testTag = "wave_thickness_${t.name.lowercase()}",
                        modifier = Modifier.weight(1f)
                    ) {
                        haptics.tick()
                        onUpdateCustomization { it.copy(waveformBarThickness = t) }
                    }
                }
            }

            Text("Waveform Symmetry", style = StudioType.body, color = c.label)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WaveformSymmetry.entries.forEach { sym ->
                    val selected = config.waveformSymmetry == sym
                    SelectablePill(
                        label = sym.label,
                        selected = selected,
                        testTag = "wave_symmetry_${sym.name.lowercase()}",
                        modifier = Modifier.weight(1f)
                    ) {
                        haptics.tick()
                        onUpdateCustomization { it.copy(waveformSymmetry = sym) }
                    }
                }
            }

            Hairline()

            // Spectrum Bar Count, Sensitivity & Smoothing
            Text("Spectrum Bar Count", style = StudioType.body, color = c.label)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioCustomizationConfig.ALLOWED_SPECTRUM_BAR_COUNTS.forEach { count ->
                    SelectablePill(
                        label = "$count Bars",
                        selected = config.clampedSpectrumBarCount == count,
                        testTag = "spectrum_bars_$count",
                        modifier = Modifier.weight(1f)
                    ) {
                        haptics.tick()
                        onUpdateCustomization { it.copy(spectrumBarCount = count) }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Spectrum Sensitivity", style = StudioType.subhead, color = c.label)
                    Text(String.format(Locale.US, "%.2f×", config.clampedSpectrumSensitivity), style = StudioType.mono, color = c.accent)
                }
                Slider(
                    value = config.clampedSpectrumSensitivity,
                    onValueChange = { v -> onUpdateCustomization { it.copy(spectrumSensitivity = v) } },
                    valueRange = 0.5f..1.8f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.separator),
                    modifier = Modifier.testTag("spectrum_sensitivity_slider")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Spectrum Smoothing", style = StudioType.subhead, color = c.label)
                    Text("${(config.clampedSpectrumSmoothing * 100f).roundToInt()}%", style = StudioType.mono, color = c.accent)
                }
                Slider(
                    value = config.clampedSpectrumSmoothing,
                    onValueChange = { v -> onUpdateCustomization { it.copy(spectrumSmoothing = v) } },
                    valueRange = 0.1f..0.9f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.separator),
                    modifier = Modifier.testTag("spectrum_smoothing_slider")
                )
            }

            Hairline()

            // Quick Speed Presets (4 slots) & Default Speed
            Text("Quick Speed Presets (4 slots)", style = StudioType.body, color = c.label)
            Text("Active: ${speedPresets.joinToString(" · ") { "${it}×" }}", style = StudioType.mono, color = c.accent)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StudioCustomizationConfig.ALLOWED_SPEED_PRESETS.forEach { preset ->
                    val active = speedPresets.any { abs(it - preset) < 0.01f }
                    SelectablePill(
                        label = "${preset}×",
                        selected = active,
                        testTag = "speed_preset_pool_${(preset * 100).roundToInt()}"
                    ) {
                        haptics.tick()
                        onUpdateCustomization { cfg ->
                            cfg.copy(quickSpeedPresets = CustomizationListOps.toggleSpeedPreset(cfg.quickSpeedPresets, preset))
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Default Track Speed", style = StudioType.subhead, color = c.label)
                    Text(String.format(Locale.US, "%.2f×", config.clampedDefaultSpeed), style = StudioType.mono, color = c.accent)
                }
                Slider(
                    value = config.clampedDefaultSpeed,
                    onValueChange = { v ->
                        val snapped = ((v * 20f).roundToInt() / 20f).coerceIn(0.5f, 2.0f)
                        onUpdateCustomization { it.copy(defaultPlaybackSpeed = snapped) }
                    },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.separator),
                    modifier = Modifier.testTag("default_speed_slider")
                )
            }

            Hairline()

            // Transport Controls Order & Visibility
            Text("Player Transport Controls", style = StudioType.body, color = c.label)
            Text("Reorder secondary player pills or hide ones you rarely use.", style = StudioType.caption, color = c.labelSecondary)
            orderedTransport.forEachIndexed { idx, key ->
                val isHidden = key in config.hiddenTransportControls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Studio.pill)
                        .background(c.surfaceHighlight.copy(alpha = if (isHidden) 0.4f else 0.85f))
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = key.label,
                        style = StudioType.subhead,
                        color = if (isHidden) c.labelTertiary else c.label,
                        modifier = Modifier.weight(1f)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { cfg ->
                                    val next = if (isHidden) cfg.hiddenTransportControls - key else cfg.hiddenTransportControls + key
                                    cfg.copy(hiddenTransportControls = next)
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("transport_toggle_${key.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (isHidden) "Show ${key.label}" else "Hide ${key.label}",
                                tint = if (isHidden) c.labelTertiary else c.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            enabled = idx > 0,
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { cfg ->
                                    cfg.copy(transportControlOrder = CustomizationListOps.moveUp(orderedTransport, key))
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move ${key.label} up", tint = if (idx > 0) c.label else c.labelTertiary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            enabled = idx < orderedTransport.lastIndex,
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { cfg ->
                                    cfg.copy(transportControlOrder = CustomizationListOps.moveDown(orderedTransport, key))
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move ${key.label} down", tint = if (idx < orderedTransport.lastIndex) c.label else c.labelTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Hairline()

            // Zen Deck Style, RPM, Lyrics Scale & Accent Ring Glow
            Text("Zen Turntable Deck", style = StudioType.body, color = c.label)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZenDeckStyle.entries.forEach { deck ->
                    SelectablePill(
                        label = deck.label,
                        selected = config.zenDeckStyle == deck,
                        testTag = "zen_deck_pref_${deck.name.lowercase()}",
                        modifier = Modifier.weight(1f)
                    ) {
                        haptics.tick()
                        onUpdateCustomization { it.copy(zenDeckStyle = deck) }
                    }
                }
            }

            Text("Turntable RPM", style = StudioType.body, color = c.label)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ZenTurntableRpm.entries.forEach { rpm ->
                    SelectablePill(
                        label = rpm.label,
                        selected = config.zenTurntableRpm == rpm,
                        testTag = "zen_rpm_${rpm.name.lowercase()}",
                        modifier = Modifier.weight(1f)
                    ) {
                        haptics.tick()
                        onUpdateCustomization { it.copy(zenTurntableRpm = rpm) }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Zen Lyrics Size", style = StudioType.subhead, color = c.label)
                    Text("${(config.clampedZenLyricsScale * 100f).roundToInt()}%", style = StudioType.mono, color = c.accent)
                }
                Slider(
                    value = config.clampedZenLyricsScale,
                    onValueChange = { v -> onUpdateCustomization { it.copy(zenLyricsScale = v) } },
                    valueRange = 0.85f..1.4f,
                    colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.separator),
                    modifier = Modifier.testTag("zen_lyrics_scale_slider")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Zen Accent Ring Glow", style = StudioType.body, color = c.label)
                    Text("Ambient halo behind vinyl & cassette deck", style = StudioType.caption, color = c.labelSecondary)
                }
                StudioSwitch(
                    checked = config.zenAccentRingGlow,
                    onCheckedChange = { checked ->
                        haptics.tick()
                        onUpdateCustomization { it.copy(zenAccentRingGlow = checked) }
                    },
                    modifier = Modifier.testTag("zen_accent_ring_switch")
                )
            }
        }
    }
}

@Composable
internal fun SelectablePill(
    label: String,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = Studio.colors
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(Studio.pill)
            .background(if (selected) c.accent else c.surfaceHighlight)
            .border(0.75.dp, if (selected) c.accent else c.separator, Studio.pill)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = StudioType.caption,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Studio.onAccent else c.label,
            maxLines = 1
        )
    }
}
