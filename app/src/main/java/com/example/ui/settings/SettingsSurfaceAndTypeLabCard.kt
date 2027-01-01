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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.domain.AccentColorUtils
import com.example.domain.CustomizationSection
import com.example.domain.MonoNumberStyle
import com.example.domain.SettingsCardRegistry
import com.example.domain.StudioBodyWeightOption
import com.example.domain.StudioCustomizationConfig
import com.example.domain.StudioFontWeightOption
import com.example.domain.SurfacePreset
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioSwitch
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import kotlin.math.roundToInt

private val SCREEN_ACCENT_SWATCHES = listOf(
    0xFFFFBE1AL, 0xFF0A84FFL, 0xFF06B6D4L, 0xFF30D158L, 0xFFF43F5EL, 0xFFA855F7L
)

private val DARK_BG_SWATCHES = listOf(0xFF000000L, 0xFF0A0E17L, 0xFF111114L, 0xFF16110EL, 0xFF0E1412L)
private val LIGHT_BG_SWATCHES = listOf(0xFFF5F6F8L, 0xFFFFFFFFL, 0xFFFBF8F1L, 0xFFF2F6FAL, 0xFFF6F2F8L)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsSurfaceAndTypeLabCard(
    config: StudioCustomizationConfig,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit,
    onResetSection: (CustomizationSection) -> Unit,
    isPinned: Boolean = false,
    onTogglePin: () -> Unit = {}
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    val isDark = c.isDark

    GroupedCard(modifier = Modifier.testTag("settings_surface_lab_card")) {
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.ColorLens, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("SURFACE, COLORS & TYPE LAB"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsCardPinButton(
                        cardId = SettingsCardRegistry.CARD_SURFACE_LAB,
                        isPinned = isPinned,
                        onToggle = onTogglePin
                    )
                    TextAction(
                        text = "Reset",
                        onClick = {
                            haptics.confirm()
                            onResetSection(CustomizationSection.VISUAL)
                        },
                        modifier = Modifier.testTag("reset_surface_lab_btn")
                    )
                }
            }

            Text("Surface Preset", style = StudioType.body, color = c.label)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SurfacePreset.entries.forEach { preset ->
                    SelectablePill(
                        label = preset.label,
                        selected = config.surfacePreset == preset,
                        testTag = "surface_preset_${preset.name.lowercase()}",
                        onClick = {
                            haptics.confirm()
                            onUpdateCustomization { preset.applyTo(it) }
                        }
                    )
                }
            }

            Hairline()

            Text(if (isDark) "Dark Mode Canvas & Card Hex" else "Light Mode Canvas & Card Hex", style = StudioType.body, color = c.label)
            HexOverrideRow(
                label = if (isDark) "Dark Background" else "Light Background",
                currentHex = if (isDark) config.customDarkBackgroundHex else config.customLightBackgroundHex,
                swatches = if (isDark) DARK_BG_SWATCHES else LIGHT_BG_SWATCHES,
                testTagPrefix = "bg_hex",
                onSelectHex = { hex ->
                    onUpdateCustomization { prev ->
                        if (isDark) prev.copy(customDarkBackgroundHex = hex) else prev.copy(customLightBackgroundHex = hex)
                    }
                }
            )
            HexOverrideRow(
                label = if (isDark) "Dark Card Surface" else "Light Card Surface",
                currentHex = if (isDark) config.customDarkCardHex else config.customLightCardHex,
                swatches = if (isDark) listOf(0xFF141418L, 0xFF1C1C22L, 0xFF111827L, 0xFF1F1612L) else listOf(0xFFFFFFFFL, 0xFFF0F2F5L, 0xFFFDF8EEL, 0xFFEFF6FFL),
                testTagPrefix = "card_hex",
                onSelectHex = { hex ->
                    onUpdateCustomization { prev ->
                        if (isDark) prev.copy(customDarkCardHex = hex) else prev.copy(customLightCardHex = hex)
                    }
                }
            )

            Hairline()

            Text("Per-Screen Accent Overrides", style = StudioType.body, color = c.label)
            Text("Optional accent color for each tab. Clear to follow global accent.", style = StudioType.caption, color = c.labelSecondary)
            listOf("CONVERT" to "Convert / Studio", "LIBRARY" to "Library", "SETTINGS" to "Settings").forEach { (key, label) ->
                val activeHex = config.perScreenAccentHex[key]
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(label, style = StudioType.subhead, color = c.label)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        SCREEN_ACCENT_SWATCHES.forEach { hex ->
                            val selected = activeHex == hex
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) {
                                        haptics.tick()
                                        onUpdateCustomization { prev ->
                                            val next = prev.perScreenAccentHex.toMutableMap()
                                            if (selected) next.remove(key) else next[key] = hex
                                            prev.copy(perScreenAccentHex = next)
                                        }
                                    }
                                    .testTag("screen_accent_${key.lowercase()}_${hex.toString(16)}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (selected) 2.dp else 0.75.dp,
                                            color = if (selected) c.label else Color.White.copy(alpha = 0.28f),
                                            shape = CircleShape
                                        )
                                )
                            }
                        }
                        if (activeHex != null) {
                            IconButton(
                                onClick = {
                                    onUpdateCustomization { prev ->
                                        prev.copy(perScreenAccentHex = prev.perScreenAccentHex - key)
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Clear $label accent", tint = c.labelSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            Hairline()

            Text("Depth & Shape Sliders", style = StudioType.body, color = c.label)
            CustomLabSlider(
                label = "Blur Strength",
                value = config.clampedBlurStrength,
                range = 0f..1.8f,
                displayText = "${(config.clampedBlurStrength * 100f).roundToInt()}%",
                testTag = "blur_strength_slider",
                onChange = { v -> onUpdateCustomization { it.copy(blurStrengthMultiplier = v) } }
            )
            CustomLabSlider(
                label = "Shadow Depth",
                value = config.clampedShadowIntensity,
                range = 0f..1.8f,
                displayText = "${(config.clampedShadowIntensity * 100f).roundToInt()}%",
                testTag = "shadow_depth_slider",
                onChange = { v -> onUpdateCustomization { it.copy(shadowIntensityMultiplier = v) } }
            )
            CustomLabSlider(
                label = "Corner Radius Scale",
                value = config.clampedCornerRadiusScale,
                range = 0.4f..1.5f,
                displayText = "${(config.clampedCornerRadiusScale * 100f).roundToInt()}%",
                testTag = "corner_scale_slider",
                onChange = { v -> onUpdateCustomization { it.copy(globalCornerRadiusScale = v) } }
            )

            Hairline()

            Text("Heading Weight", style = StudioType.body, color = c.label)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioFontWeightOption.entries.forEach { opt ->
                    SelectablePill(
                        label = opt.label,
                        selected = config.headingFontWeight == opt,
                        testTag = "heading_weight_${opt.name.lowercase()}",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(headingFontWeight = opt) }
                        }
                    )
                }
            }

            Text("Body Weight & Numbers", style = StudioType.body, color = c.label)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioBodyWeightOption.entries.forEach { opt ->
                    SelectablePill(
                        label = "Body: ${opt.label}",
                        selected = config.bodyFontWeight == opt,
                        testTag = "body_weight_${opt.name.lowercase()}",
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(bodyFontWeight = opt) }
                        }
                    )
                }
                MonoNumberStyle.entries.forEach { opt ->
                    SelectablePill(
                        label = "Digits: ${opt.label}",
                        selected = config.monoNumberStyle == opt,
                        testTag = "mono_style_${opt.name.lowercase()}",
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(monoNumberStyle = opt) }
                        }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Switch) {
                        haptics.tick()
                        onUpdateCustomization { it.copy(uppercaseSectionLabels = !it.uppercaseSectionLabels) }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Uppercase Section Labels", style = StudioType.body, color = c.label, modifier = Modifier.weight(1f))
                StudioSwitch(
                    checked = config.uppercaseSectionLabels,
                    onCheckedChange = { enabled ->
                        haptics.tick()
                        onUpdateCustomization { it.copy(uppercaseSectionLabels = enabled) }
                    },
                    modifier = Modifier.testTag("uppercase_labels_switch")
                )
            }
        }
    }
}

@Composable
private fun HexOverrideRow(
    label: String,
    currentHex: Long?,
    swatches: List<Long>,
    testTagPrefix: String,
    onSelectHex: (Long?) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    var text by remember(currentHex) {
        mutableStateOf(currentHex?.let { AccentColorUtils.formatHexColor(it) }.orEmpty())
    }
    LaunchedEffect(currentHex) {
        val fmt = currentHex?.let { AccentColorUtils.formatHexColor(it) }.orEmpty()
        if (fmt != text) text = fmt
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = { raw ->
                val trimmed = raw.take(7)
                text = trimmed
                if (trimmed.isBlank()) {
                    onSelectHex(null)
                } else {
                    AccentColorUtils.parseHexColor(trimmed)?.let(onSelectHex)
                }
            },
            label = { Text(label) },
            placeholder = { Text("Theme default") },
            singleLine = true,
            trailingIcon = {
                if (currentHex != null) {
                    IconButton(onClick = { onSelectHex(null) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Reset $label", tint = c.labelSecondary)
                    }
                }
            },
            colors = studioTextFieldColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("${testTagPrefix}_input")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            swatches.forEach { hex ->
                val selected = currentHex == hex
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            haptics.tick()
                            onSelectHex(if (selected) null else hex)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(if (selected) 2.dp else 0.75.dp, if (selected) c.accent else c.separator, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomLabSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    displayText: String,
    testTag: String,
    onChange: (Float) -> Unit
) {
    val c = Studio.colors
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = StudioType.subhead, color = c.label)
            Text(displayText, style = StudioType.mono, color = c.accent)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = c.accent,
                activeTrackColor = c.accent,
                inactiveTrackColor = c.surfaceHighlight
            ),
            modifier = Modifier.fillMaxWidth().testTag(testTag)
        )
    }
}
