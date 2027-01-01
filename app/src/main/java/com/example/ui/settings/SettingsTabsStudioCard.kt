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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.domain.CustomizationSection
import com.example.domain.CustomizationTabMeta
import com.example.domain.CustomizationTabOrder
import com.example.domain.SettingsCardRegistry
import com.example.domain.StudioCustomizationConfig
import com.example.domain.TabBarStyle
import com.example.domain.TabLabelMode
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioSwitch
import com.example.ui.components.TextAction
import com.example.ui.components.resolveTabIcon
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsTabsStudioCard(
    config: StudioCustomizationConfig,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit,
    onResetSection: (CustomizationSection) -> Unit,
    isPinned: Boolean = false,
    onTogglePin: () -> Unit = {}
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()

    GroupedCard(modifier = Modifier.testTag("settings_tabs_studio_card")) {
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
                    Icon(Icons.Default.Navigation, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("TABS & NAVIGATION BAR"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsCardPinButton(
                        cardId = SettingsCardRegistry.CARD_TABS_STUDIO,
                        isPinned = isPinned,
                        onToggle = onTogglePin
                    )
                    TextAction(
                        text = "Reset",
                        onClick = {
                            haptics.confirm()
                            onResetSection(CustomizationSection.TABS)
                        },
                        modifier = Modifier.testTag("reset_tabs_section_btn")
                    )
                }
            }

            Text("Bar Style", style = StudioType.body, color = c.label)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TabBarStyle.entries.forEach { style ->
                    SelectablePill(
                        label = style.label,
                        selected = config.tabBarStyle == style,
                        testTag = "tab_bar_style_${style.name.lowercase()}",
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(tabBarStyle = style) }
                        }
                    )
                }
            }

            Text("Label Mode", style = StudioType.body, color = c.label)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TabLabelMode.entries.forEach { mode ->
                    SelectablePill(
                        label = mode.label,
                        selected = config.tabLabelMode == mode,
                        testTag = "tab_label_mode_${mode.name.lowercase()}",
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(tabLabelMode = mode) }
                        }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Corner Radius • ${if (config.clampedTabBarCornerRadiusDp >= 44f) "Pill" else "${config.clampedTabBarCornerRadiusDp.roundToInt()}dp"}",
                    style = StudioType.body,
                    color = c.label
                )
                Slider(
                    value = config.clampedTabBarCornerRadiusDp,
                    onValueChange = { raw ->
                        onUpdateCustomization { it.copy(tabBarCornerRadiusDp = raw.coerceIn(0f, 50f)) }
                    },
                    valueRange = 0f..50f,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.surfaceHighlight
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("tab_bar_radius_slider")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Switch) {
                        haptics.tick()
                        onUpdateCustomization { it.copy(tabBarGlowEnabled = !it.tabBarGlowEnabled) }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Active Rim & Glow", style = StudioType.body, color = c.label)
                    Text("Accent border & elevation shadow on active tab bar", style = StudioType.caption, color = c.labelSecondary)
                }
                StudioSwitch(
                    checked = config.tabBarGlowEnabled,
                    onCheckedChange = { enabled ->
                        haptics.tick()
                        onUpdateCustomization { it.copy(tabBarGlowEnabled = enabled) }
                    },
                    modifier = Modifier.testTag("tab_bar_glow_switch")
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Switch) {
                        haptics.tick()
                        onUpdateCustomization { it.copy(tabQueueBadgeVisible = !it.tabQueueBadgeVisible) }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Show Queue Count Badge", style = StudioType.body, color = c.label)
                    Text("Numeric badge on Convert tab when items are queued", style = StudioType.caption, color = c.labelSecondary)
                }
                StudioSwitch(
                    checked = config.tabQueueBadgeVisible,
                    onCheckedChange = { enabled ->
                        haptics.tick()
                        onUpdateCustomization { it.copy(tabQueueBadgeVisible = enabled) }
                    },
                    modifier = Modifier.testTag("tab_queue_badge_switch")
                )
            }

            Hairline()

            Text("Rename Tabs & Swap Icons", style = StudioType.body, color = c.label)
            Text("Blank labels automatically fall back to the default name.", style = StudioType.caption, color = c.labelSecondary)

            CustomizationTabOrder.DEFAULT_NAMES.forEach { tabKey ->
                val defaultLabel = CustomizationTabOrder.labelFor(tabKey)
                val customLabel = config.tabLabelOverrides[tabKey].orEmpty()
                val activeIcon = config.tabIconOverrides[tabKey] ?: CustomizationTabMeta.defaultIconKey(tabKey)
                val iconChoices = CustomizationTabMeta.iconsForTab(tabKey)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.surfaceElevated)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customLabel,
                        onValueChange = { next ->
                            val clean = next.take(CustomizationTabMeta.MAX_LABEL_LEN)
                            onUpdateCustomization { prev ->
                                val map = prev.tabLabelOverrides.toMutableMap()
                                if (clean.isBlank()) map.remove(tabKey) else map[tabKey] = clean
                                prev.copy(tabLabelOverrides = map)
                            }
                        },
                        label = { Text("$defaultLabel tab label") },
                        placeholder = { Text(defaultLabel) },
                        singleLine = true,
                        trailingIcon = {
                            if (customLabel.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        onUpdateCustomization { prev ->
                                            prev.copy(tabLabelOverrides = prev.tabLabelOverrides - tabKey)
                                        }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Reset $defaultLabel label", tint = c.labelSecondary)
                                }
                            }
                        },
                        colors = studioTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tab_rename_input_${tabKey.lowercase()}")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        iconChoices.forEach { iconKey ->
                            val selected = activeIcon == iconKey
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) c.accentSoft else c.surface)
                                    .border(
                                        width = if (selected) 1.5.dp else 0.75.dp,
                                        color = if (selected) c.accent else c.separator,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable(role = Role.Button) {
                                        haptics.tick()
                                        onUpdateCustomization { prev ->
                                            prev.copy(tabIconOverrides = prev.tabIconOverrides + (tabKey to iconKey))
                                        }
                                    }
                                    .testTag("tab_icon_${tabKey.lowercase()}_${iconKey.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = resolveTabIcon(iconKey, filled = selected),
                                    contentDescription = "${defaultLabel} icon ${iconKey.label}",
                                    tint = if (selected) c.accent else c.labelSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
