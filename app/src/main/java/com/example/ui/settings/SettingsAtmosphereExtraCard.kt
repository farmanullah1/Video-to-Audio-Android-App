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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AccentColorUtils
import com.example.domain.AmbientBackgroundMood
import com.example.domain.CustomizationSection
import com.example.domain.StudioCustomizationConfig
import com.example.domain.TypographyRhythm
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsAtmosphereExtraCard(
    config: StudioCustomizationConfig,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit,
    onSetSecondaryAccentHex: (Long?) -> Unit,
    onResetSection: (CustomizationSection) -> Unit
) {
    val c = Studio.colors
    val secondary = Studio.secondaryAccent
    val haptics = rememberStudioHaptics()

    var secHexText by remember {
        mutableStateOf(
            config.secondaryAccentHex?.let { AccentColorUtils.formatHexColor(it) } ?: ""
        )
    }
    var secHexError by remember { mutableStateOf(false) }

    LaunchedEffect(config.secondaryAccentHex) {
        secHexText = config.secondaryAccentHex?.let { AccentColorUtils.formatHexColor(it) } ?: ""
        secHexError = false
    }

    GroupedCard(modifier = Modifier.testTag("settings_atmosphere_extra_card")) {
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
                    Icon(Icons.Default.Brush, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("GRADIENT, GLASS & RHYTHM"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }
                TextAction(
                    text = "Reset",
                    onClick = {
                        haptics.confirm()
                        onResetSection(CustomizationSection.VISUAL)
                    },
                    modifier = Modifier.testTag("reset_section_visual")
                )
            }

            // Secondary Gradient Accent
            Text("Dual-Tone Gradient Accent", style = StudioType.body, color = c.label)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.horizontalGradient(listOf(c.accent, secondary)))
                        .border(0.75.dp, c.separator, RoundedCornerShape(14.dp))
                )
                OutlinedTextField(
                    value = secHexText,
                    onValueChange = { raw ->
                        secHexText = raw.take(7)
                        if (raw.isBlank()) {
                            secHexError = false
                            onSetSecondaryAccentHex(null)
                        } else {
                            val parsed = AccentColorUtils.parseHexColor(raw)
                            if (parsed != null) {
                                secHexError = false
                                onSetSecondaryAccentHex(parsed)
                            } else {
                                secHexError = true
                            }
                        }
                    },
                    label = { Text("Secondary Hex (Auto if empty)") },
                    placeholder = { Text("#0A84FF") },
                    singleLine = true,
                    isError = secHexError,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("secondary_accent_hex_input")
                )
            }
            if (config.secondaryAccentHex != null) {
                TextAction(
                    text = "Use Auto-Harmonized Gradient",
                    onClick = {
                        haptics.tick()
                        onSetSecondaryAccentHex(null)
                    },
                    modifier = Modifier.testTag("secondary_accent_auto_button")
                )
            }

            Hairline()

            // Ambient Background Mood
            Text("Ambient Background Mood", style = StudioType.body, color = c.label)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AmbientBackgroundMood.entries.forEach { mood ->
                    val selected = config.backgroundMood == mood
                    val dotA = Color(if (c.isDark) mood.darkPrimaryHex else mood.lightPrimaryHex)
                    val dotB = Color(if (c.isDark) mood.darkSecondaryHex else mood.lightSecondaryHex)
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (selected) c.accentSoft else c.surfaceHighlight)
                            .border(0.75.dp, if (selected) c.accent else c.separator, Studio.pill)
                            .clickable(role = Role.RadioButton) {
                                haptics.tick()
                                onUpdateCustomization { it.copy(backgroundMood = mood) }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("mood_chip_${mood.name.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(dotA, dotB)))
                        )
                        Text(
                            text = mood.label,
                            style = StudioType.caption,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) c.accent else c.label
                        )
                    }
                }
            }

            Hairline()

            // Fine Glass Physics Sliders
            CustomPercentSlider(
                label = "Glass Rim Stroke",
                value = config.clampedGlassBorderIntensity,
                testTag = "glass_border_slider",
                onChange = { v -> onUpdateCustomization { it.copy(glassBorderIntensity = v) } }
            )
            CustomPercentSlider(
                label = "Ambient Glow Intensity",
                value = config.clampedAmbientGlowIntensity,
                testTag = "ambient_glow_slider",
                onChange = { v -> onUpdateCustomization { it.copy(ambientGlowIntensity = v) } }
            )
            CustomPercentSlider(
                label = "Surface Tint Opacity",
                value = config.clampedSurfaceTintOpacity,
                testTag = "surface_tint_slider",
                onChange = { v -> onUpdateCustomization { it.copy(surfaceTintOpacity = v) } }
            )

            Hairline()

            // Typography Rhythm
            Text("Typography Rhythm", style = StudioType.body, color = c.label)
            Text("Controls line height and letter spacing across bundled studio fonts.", style = StudioType.caption, color = c.labelSecondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TypographyRhythm.entries.forEach { rhythm ->
                    val selected = config.typographyRhythm == rhythm
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(if (selected) c.accent else c.surfaceHighlight)
                            .border(0.75.dp, if (selected) c.accent else c.separator, Studio.pill)
                            .clickable(role = Role.RadioButton) {
                                haptics.tick()
                                onUpdateCustomization { it.copy(typographyRhythm = rhythm) }
                            }
                            .testTag("rhythm_chip_${rhythm.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = rhythm.label,
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Studio.onAccent else c.label
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CustomPercentSlider(
    label: String,
    value: Float,
    testTag: String,
    onChange: (Float) -> Unit
) {
    val c = Studio.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = StudioType.subhead, color = c.label)
            Text("${(value * 100f).roundToInt()}%", style = StudioType.mono, color = c.accent)
        }
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = c.accent,
                activeTrackColor = c.accent,
                inactiveTrackColor = c.separator
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
