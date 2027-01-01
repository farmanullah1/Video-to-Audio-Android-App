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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.AccentColorUtils
import com.example.domain.StudioCornerStyle
import com.example.domain.StudioCustomizationConfig
import com.example.domain.StudioFontPairing
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioSwitch
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioDisplayFamily
import com.example.ui.theme.StudioEditorialFamily
import com.example.ui.theme.StudioMonoFamily
import com.example.ui.theme.StudioSansFamily
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsVisualCustomCard(
    config: StudioCustomizationConfig,
    reduceTransparency: Boolean,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit,
    onSetCustomAccentHex: (Long?) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()

    val effectiveAccentArgb = config.customAccentHex ?: (c.accent.toArgb().toLong() and 0xFFFFFFFFL)
    val initialHsl = remember(effectiveAccentArgb) { AccentColorUtils.argbToHsl(effectiveAccentArgb) }

    var hue by remember { mutableFloatStateOf(initialHsl.first) }
    var sat by remember { mutableFloatStateOf(initialHsl.second) }
    var light by remember { mutableFloatStateOf(initialHsl.third) }
    var hexText by remember { mutableStateOf(AccentColorUtils.formatHexColor(effectiveAccentArgb)) }
    var hexError by remember { mutableStateOf(false) }

    LaunchedEffect(config.customAccentHex) {
        val target = config.customAccentHex
        if (target != null) {
            val hsl = AccentColorUtils.argbToHsl(target)
            hue = hsl.first
            sat = hsl.second
            light = hsl.third
            hexText = AccentColorUtils.formatHexColor(target)
            hexError = false
        }
    }

    val previewArgb = AccentColorUtils.hslToArgb(hue, sat, light)
    val previewColor = Color(previewArgb)
    val previewInk = Color(AccentColorUtils.computeOnAccentArgb(previewArgb))

    GroupedCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = Studio.formatSectionLabel("VISUAL PERSONALIZATION"),
                    style = Studio.type.sectionLabel,
                    color = c.labelSecondary
                )
            }

            // Custom Hex & HSL Accent Color Picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Custom Accent Color",
                        style = StudioType.body,
                        color = c.label
                    )
                    Text(
                        text = if (config.customAccentHex != null) {
                            "Custom ${AccentColorUtils.formatHexColor(config.customAccentHex)} active"
                        } else {
                            "Using studio preset palette"
                        },
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                if (config.customAccentHex != null) {
                    TextAction(
                        text = "Reset",
                        onClick = {
                            haptics.tick()
                            onSetCustomAccentHex(null)
                        },
                        modifier = Modifier.testTag("custom_accent_reset_button")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(previewColor)
                        .border(0.75.dp, c.separator, RoundedCornerShape(14.dp))
                        .semantics {
                            contentDescription = "Custom accent swatch ${AccentColorUtils.formatHexColor(previewArgb)}"
                        }
                        .testTag("custom_accent_swatch"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aa",
                        style = StudioType.headline,
                        fontWeight = FontWeight.Bold,
                        color = previewInk
                    )
                }

                OutlinedTextField(
                    value = hexText,
                    onValueChange = { raw ->
                        hexText = raw.take(7)
                        val parsed = AccentColorUtils.parseHexColor(raw)
                        if (parsed != null) {
                            hexError = false
                            val hsl = AccentColorUtils.argbToHsl(parsed)
                            hue = hsl.first
                            sat = hsl.second
                            light = hsl.third
                            onSetCustomAccentHex(parsed)
                        } else {
                            hexError = raw.trim().isNotEmpty()
                        }
                    },
                    label = { Text("Hex (#RRGGBB)") },
                    singleLine = true,
                    isError = hexError,
                    supportingText = if (hexError) {
                        { Text("Enter a valid 6-digit hex color") }
                    } else null,
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("custom_accent_hex_input")
                )
            }

            HslSliderRow(
                label = "Hue",
                valueLabel = "${hue.roundToInt()}°",
                value = hue,
                valueRange = 0f..360f,
                accent = previewColor,
                testTag = "custom_accent_hue_slider",
                onValueChange = { next ->
                    hue = next
                    val argb = AccentColorUtils.hslToArgb(hue, sat, light)
                    hexText = AccentColorUtils.formatHexColor(argb)
                    hexError = false
                },
                onValueChangeFinished = {
                    val argb = AccentColorUtils.hslToArgb(hue, sat, light)
                    onSetCustomAccentHex(argb)
                }
            )
            HslSliderRow(
                label = "Saturation",
                valueLabel = "${(sat * 100f).roundToInt()}%",
                value = sat,
                valueRange = 0f..1f,
                accent = previewColor,
                testTag = "custom_accent_sat_slider",
                onValueChange = { next ->
                    sat = next
                    val argb = AccentColorUtils.hslToArgb(hue, sat, light)
                    hexText = AccentColorUtils.formatHexColor(argb)
                    hexError = false
                },
                onValueChangeFinished = {
                    val argb = AccentColorUtils.hslToArgb(hue, sat, light)
                    onSetCustomAccentHex(argb)
                }
            )
            HslSliderRow(
                label = "Lightness",
                valueLabel = "${(light * 100f).roundToInt()}%",
                value = light,
                valueRange = 0.2f..0.85f,
                accent = previewColor,
                testTag = "custom_accent_light_slider",
                onValueChange = { next ->
                    light = next
                    val argb = AccentColorUtils.hslToArgb(hue, sat, light)
                    hexText = AccentColorUtils.formatHexColor(argb)
                    hexError = false
                },
                onValueChangeFinished = {
                    val argb = AccentColorUtils.hslToArgb(hue, sat, light)
                    onSetCustomAccentHex(argb)
                }
            )

            Hairline()

            // Pure OLED Black Mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        haptics.tick()
                        onUpdateCustomization { it.copy(pureOledBlack = !it.pureOledBlack) }
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(text = "Pure #000000 OLED Black", style = StudioType.body, color = c.label)
                    Text(
                        text = "True pitch-black backdrop in Dark Mode for OLED savings",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                StudioSwitch(
                    checked = config.pureOledBlack,
                    onCheckedChange = { enabled ->
                        haptics.tick()
                        onUpdateCustomization { it.copy(pureOledBlack = enabled) }
                    },
                    modifier = Modifier.testTag("pure_oled_black_switch")
                )
            }

            Hairline()

            // App Font Pairing
            Text(text = Studio.formatSectionLabel("FONT PAIRING"), style = Studio.type.sectionLabel, color = c.labelSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioFontPairing.entries.forEach { pairing ->
                    val active = config.fontPairing == pairing
                    val sampleFamily = when (pairing) {
                        StudioFontPairing.GROTESK -> StudioDisplayFamily
                        StudioFontPairing.EDITORIAL -> StudioEditorialFamily
                        StudioFontPairing.MONO -> StudioMonoFamily
                        StudioFontPairing.CLEAN_SANS -> StudioSansFamily
                    }
                    Column(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, RoundedCornerShape(14.dp))
                            .clickable {
                                haptics.tick()
                                onUpdateCustomization { it.copy(fontPairing = pairing) }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("font_pairing_${pairing.name.lowercase()}"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = pairing.label,
                            fontFamily = sampleFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = if (active) Studio.onAccent else c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = pairing.subtitle,
                            style = StudioType.caption,
                            color = if (active) Studio.onAccent.copy(alpha = 0.85f) else c.labelSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // UI Text Scale
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "UI Text Scale • ${(config.clampedTextScale * 100f).roundToInt()}%",
                        style = StudioType.body,
                        color = c.label
                    )
                    Text(
                        text = "Scale studio typography between 85% and 125%",
                        style = StudioType.caption,
                        color = c.labelSecondary
                    )
                }
                if (kotlin.math.abs(config.clampedTextScale - 1f) > 0.01f) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(textScaleMultiplier = 1f) }
                        },
                        modifier = Modifier.size(48.dp).testTag("text_scale_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset text scale to 100%",
                            tint = c.accent
                        )
                    }
                }
            }
            Slider(
                value = config.clampedTextScale,
                onValueChange = { scale ->
                    val snapped = (scale * 20f).roundToInt() / 20f
                    onUpdateCustomization { it.copy(textScaleMultiplier = snapped) }
                },
                valueRange = StudioCustomizationConfig.MIN_TEXT_SCALE..StudioCustomizationConfig.MAX_TEXT_SCALE,
                colors = SliderDefaults.colors(
                    thumbColor = c.accent,
                    activeTrackColor = c.accent,
                    inactiveTrackColor = c.surfaceHighlight
                ),
                modifier = Modifier.fillMaxWidth().testTag("text_scale_slider")
            )

            Hairline()

            // Glass Intensity
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Glass Translucency • ${(config.clampedGlassIntensity * 100f).roundToInt()}%",
                    style = StudioType.body,
                    color = c.label
                )
                Text(
                    text = if (reduceTransparency) {
                        "Overridden while Reduce Transparency is enabled"
                    } else {
                        "Adjust frost intensity and rim glow on floating surfaces"
                    },
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }
            Slider(
                value = config.clampedGlassIntensity,
                onValueChange = { value ->
                    val snapped = (value * 20f).roundToInt() / 20f
                    onUpdateCustomization { it.copy(glassIntensity = snapped) }
                },
                valueRange = 0f..1f,
                enabled = !reduceTransparency,
                colors = SliderDefaults.colors(
                    thumbColor = c.accent,
                    activeTrackColor = c.accent,
                    inactiveTrackColor = c.surfaceHighlight
                ),
                modifier = Modifier.fillMaxWidth().testTag("glass_intensity_slider")
            )

            Hairline()

            // Corner Style
            Text(text = Studio.formatSectionLabel("CORNER STYLE"), style = Studio.type.sectionLabel, color = c.labelSecondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioCornerStyle.entries.forEach { corner ->
                    val active = config.cornerStyle == corner
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(corner.mediumDp.dp))
                            .background(if (active) c.accent else c.surfaceElevated)
                            .border(0.75.dp, if (active) c.accent else c.separator, RoundedCornerShape(corner.mediumDp.dp))
                            .clickable {
                                haptics.tick()
                                onUpdateCustomization { it.copy(cornerStyle = corner) }
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("corner_style_${corner.name.lowercase()}"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .border(
                                    width = 1.5.dp,
                                    color = if (active) Studio.onAccent else c.labelSecondary,
                                    shape = RoundedCornerShape((corner.smallDp / 2f).dp)
                                )
                        )
                        Text(
                            text = corner.label,
                            style = StudioType.caption,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Studio.onAccent else c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HslSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    testTag: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    val c = Studio.colors
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, style = StudioType.caption, color = c.labelSecondary)
            Text(text = valueLabel, style = StudioType.mono, color = c.label)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = c.surfaceHighlight
            ),
            modifier = Modifier.fillMaxWidth().testTag(testTag)
        )
    }
}
