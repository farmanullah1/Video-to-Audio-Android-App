package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.CustomizationListOps
import com.example.domain.CustomizationSection
import com.example.domain.SettingsCardRegistry
import com.example.domain.SettingsCollapseMode
import com.example.domain.SettingsGroupKey
import com.example.domain.StudioCustomizationConfig
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.TextAction
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics

@Composable
internal fun SettingsCardPinButton(
    cardId: String,
    isPinned: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    IconButton(
        onClick = {
            haptics.tick()
            onToggle()
        },
        modifier = modifier
            .size(48.dp)
            .testTag("pin_settings_card_$cardId")
    ) {
        Icon(
            imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
            contentDescription = if (isPinned) "Unpin card" else "Pin card to top of Settings",
            tint = if (isPinned) c.accent else c.labelTertiary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsOrganizationCard(
    config: StudioCustomizationConfig,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit,
    onResetSection: (CustomizationSection) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    val orderedGroups = remember(config.settingsSectionOrder) {
        SettingsGroupKey.normalizeOrder(config.settingsSectionOrder)
    }

    GroupedCard(modifier = Modifier.testTag("settings_organization_card")) {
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
                    Icon(Icons.Default.Reorder, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("SETTINGS LAYOUT & PINS"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }
                TextAction(
                    text = "Reset",
                    onClick = {
                        haptics.confirm()
                        onResetSection(CustomizationSection.SETTINGS_UI)
                    },
                    modifier = Modifier.testTag("reset_settings_org_btn")
                )
            }

            Text("Default Section Posture", style = StudioType.body, color = c.label)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsCollapseMode.entries.forEach { mode ->
                    SelectablePill(
                        label = mode.label,
                        selected = config.settingsDefaultCollapseMode == mode,
                        testTag = "settings_collapse_mode_${mode.name.lowercase()}",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(settingsDefaultCollapseMode = mode) }
                        }
                    )
                }
            }

            Hairline()

            Text("Settings Section Order", style = StudioType.body, color = c.label)
            orderedGroups.forEachIndexed { idx, group ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.surfaceElevated)
                        .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${idx + 1}. ${group.label}",
                        style = StudioType.subhead,
                        color = c.label,
                        modifier = Modifier.weight(1f)
                    )
                    Row {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { prev ->
                                    prev.copy(settingsSectionOrder = CustomizationListOps.moveUp(orderedGroups, group))
                                }
                            },
                            enabled = idx > 0,
                            modifier = Modifier.size(48.dp).testTag("settings_group_up_${group.name.lowercase()}")
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move ${group.label} up", tint = if (idx > 0) c.label else c.labelTertiary)
                        }
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { prev ->
                                    prev.copy(settingsSectionOrder = CustomizationListOps.moveDown(orderedGroups, group))
                                }
                            },
                            enabled = idx < orderedGroups.lastIndex,
                            modifier = Modifier.size(48.dp).testTag("settings_group_down_${group.name.lowercase()}")
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move ${group.label} down", tint = if (idx < orderedGroups.lastIndex) c.label else c.labelTertiary)
                        }
                    }
                }
            }

            Hairline()

            Text("Pin Quick Favorites", style = StudioType.body, color = c.label)
            Text("Pinned cards appear at the top of Settings for instant access.", style = StudioType.caption, color = c.labelSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val pinnableCards = remember {
                    listOf(
                        SettingsCardRegistry.CARD_APPEARANCE,
                        SettingsCardRegistry.CARD_DEFAULTS,
                        SettingsCardRegistry.CARD_TABS_STUDIO,
                        SettingsCardRegistry.CARD_SURFACE_LAB,
                        SettingsCardRegistry.CARD_MINI_PLAYER,
                        SettingsCardRegistry.CARD_SCREEN_CHROME,
                        SettingsCardRegistry.CARD_PLAYER_EXTRA,
                        SettingsCardRegistry.CARD_PROFILES,
                        SettingsCardRegistry.CARD_ATMOSPHERE,
                        SettingsCardRegistry.CARD_NAMING,
                        SettingsCardRegistry.CARD_QUICK_PINS,
                        SettingsCardRegistry.CARD_STORAGE_DASH,
                        SettingsCardRegistry.CARD_DIAGNOSTICS
                    ).mapNotNull { id -> SettingsCardRegistry.ALL_CARDS.firstOrNull { it.id == id } }
                }
                pinnableCards.forEach { meta ->
                    val pinned = meta.id in config.pinnedSettingsCards
                    SelectablePill(
                        label = meta.title,
                        selected = pinned,
                        testTag = "toggle_pin_chip_${meta.id}",
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { prev ->
                                val next = if (meta.id in prev.pinnedSettingsCards) {
                                    prev.pinnedSettingsCards - meta.id
                                } else {
                                    prev.pinnedSettingsCards + meta.id
                                }
                                prev.copy(pinnedSettingsCards = next)
                            }
                        }
                    )
                }
            }
        }
    }
}
