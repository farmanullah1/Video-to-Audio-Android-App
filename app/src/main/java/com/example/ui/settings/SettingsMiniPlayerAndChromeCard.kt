package com.example.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.ViewQuilt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.domain.ConvertQuickActionsLayout
import com.example.domain.CustomizationSection
import com.example.domain.LibraryLongPressAction
import com.example.domain.MiniPlayerButtonKey
import com.example.domain.MiniPlayerPosition
import com.example.domain.MiniPlayerStyle
import com.example.domain.SettingsCardRegistry
import com.example.domain.StudioCustomizationConfig
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioSwitch
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsMiniPlayerCard(
    config: StudioCustomizationConfig,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit,
    onResetSection: (CustomizationSection) -> Unit,
    isPinned: Boolean = false,
    onTogglePin: () -> Unit = {}
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()

    GroupedCard(modifier = Modifier.testTag("settings_mini_player_card")) {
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
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("MINI-PLAYER STUDIO"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsCardPinButton(
                        cardId = SettingsCardRegistry.CARD_MINI_PLAYER,
                        isPinned = isPinned,
                        onToggle = onTogglePin
                    )
                    TextAction(
                        text = "Reset",
                        onClick = {
                            haptics.confirm()
                            onResetSection(CustomizationSection.MINI_PLAYER)
                        },
                        modifier = Modifier.testTag("reset_mini_player_btn")
                    )
                }
            }

            Text("Mini-Player Style", style = StudioType.body, color = c.label)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniPlayerStyle.entries.forEach { style ->
                    SelectablePill(
                        label = style.label,
                        selected = config.miniPlayerStyle == style,
                        testTag = "mini_player_style_${style.name.lowercase()}",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(miniPlayerStyle = style) }
                        }
                    )
                }
            }

            Text("Dock Position", style = StudioType.body, color = c.label)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniPlayerPosition.entries.forEach { pos ->
                    SelectablePill(
                        label = pos.label,
                        selected = config.miniPlayerPosition == pos,
                        testTag = "mini_player_pos_${pos.name.lowercase()}",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(miniPlayerPosition = pos) }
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
                        onUpdateCustomization { it.copy(miniPlayerShowSpectrum = !it.miniPlayerShowSpectrum) }
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Live Mini Spectrum", style = StudioType.body, color = c.label)
                    Text("Show bouncing spectrum bar while playing", style = StudioType.caption, color = c.labelSecondary)
                }
                StudioSwitch(
                    checked = config.miniPlayerShowSpectrum,
                    onCheckedChange = { enabled ->
                        haptics.tick()
                        onUpdateCustomization { it.copy(miniPlayerShowSpectrum = enabled) }
                    },
                    modifier = Modifier.testTag("mini_player_spectrum_switch")
                )
            }

            Text("Visible Buttons", style = StudioType.body, color = c.label)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniPlayerButtonKey.entries.forEach { key ->
                    val visible = key !in config.miniPlayerHiddenButtons
                    SelectablePill(
                        label = key.label,
                        selected = visible,
                        testTag = "mini_player_btn_${key.name.lowercase()}",
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { prev ->
                                val next = if (key in prev.miniPlayerHiddenButtons) {
                                    prev.miniPlayerHiddenButtons - key
                                } else {
                                    prev.miniPlayerHiddenButtons + key
                                }
                                prev.copy(miniPlayerHiddenButtons = next)
                            }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreenChromeCard(
    config: StudioCustomizationConfig,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit,
    onResetSection: (CustomizationSection) -> Unit,
    isPinned: Boolean = false,
    onTogglePin: () -> Unit = {}
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()

    GroupedCard(modifier = Modifier.testTag("settings_screen_chrome_card")) {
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
                    Icon(Icons.Default.ViewQuilt, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("SCREENS, HEADERS & GESTURES"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsCardPinButton(
                        cardId = SettingsCardRegistry.CARD_SCREEN_CHROME,
                        isPinned = isPinned,
                        onToggle = onTogglePin
                    )
                    TextAction(
                        text = "Reset",
                        onClick = {
                            haptics.confirm()
                            onResetSection(CustomizationSection.SETTINGS_UI)
                        },
                        modifier = Modifier.testTag("reset_screen_chrome_btn")
                    )
                }
            }

            Text("Custom Screen Headers", style = StudioType.body, color = c.label)
            listOf(
                "CONVERT" to "Studio",
                "LIBRARY" to "Library",
                "SETTINGS" to "Settings"
            ).forEach { (key, fallback) ->
                val value = config.customHeaderTitles[key].orEmpty()
                OutlinedTextField(
                    value = value,
                    onValueChange = { raw ->
                        val clean = raw.take(24)
                        onUpdateCustomization { prev ->
                            val next = prev.customHeaderTitles.toMutableMap()
                            if (clean.isBlank()) next.remove(key) else next[key] = clean
                            prev.copy(customHeaderTitles = next)
                        }
                    },
                    label = { Text("$fallback header title") },
                    placeholder = { Text(fallback) },
                    singleLine = true,
                    trailingIcon = {
                        if (value.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    onUpdateCustomization { prev ->
                                        prev.copy(customHeaderTitles = prev.customHeaderTitles - key)
                                    }
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Reset $fallback header", tint = c.labelSecondary)
                            }
                        }
                    },
                    colors = studioTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("header_title_input_${key.lowercase()}")
                )
            }

            OutlinedTextField(
                value = config.customHomeGreeting,
                onValueChange = { raw ->
                    onUpdateCustomization { it.copy(customHomeGreeting = raw.take(64)) }
                },
                label = { Text("Home greeting / subtitle") },
                placeholder = { Text("On-device audio extraction & mastering") },
                singleLine = true,
                trailingIcon = {
                    if (config.customHomeGreeting.isNotEmpty()) {
                        IconButton(
                            onClick = { onUpdateCustomization { it.copy(customHomeGreeting = "") } },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Reset greeting", tint = c.labelSecondary)
                        }
                    }
                },
                colors = studioTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("home_greeting_input")
            )

            Hairline()

            Text("Quick Pins Bar Layout", style = StudioType.body, color = c.label)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConvertQuickActionsLayout.entries.forEach { layout ->
                    SelectablePill(
                        label = layout.label,
                        selected = config.convertQuickActionsLayout == layout,
                        testTag = "convert_quick_layout_${layout.name.lowercase()}",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(convertQuickActionsLayout = layout) }
                        }
                    )
                }
            }

            Hairline()

            Text("Library Chrome & Grid", style = StudioType.body, color = c.label)
            ChromeSwitchRow(
                label = "Show Header Subtitle",
                checked = config.showLibraryHeaderSubtitle,
                testTag = "library_subtitle_switch",
                onToggle = { enabled -> onUpdateCustomization { it.copy(showLibraryHeaderSubtitle = enabled) } }
            )
            ChromeSwitchRow(
                label = "Show Pinned Favorites Strip",
                checked = config.showLibraryFavoritesStrip,
                testTag = "library_favorites_strip_switch",
                onToggle = { enabled -> onUpdateCustomization { it.copy(showLibraryFavoritesStrip = enabled) } }
            )
            ChromeSwitchRow(
                label = "Show Playlists Filter Chip",
                checked = config.showLibraryPlaylistStrip,
                testTag = "library_playlist_strip_switch",
                onToggle = { enabled -> onUpdateCustomization { it.copy(showLibraryPlaylistStrip = enabled) } }
            )

            Text("Cover Grid Columns", style = StudioType.body, color = c.label)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Auto", 2 to "2", 3 to "3", 4 to "4").forEach { (cols, label) ->
                    SelectablePill(
                        label = label,
                        selected = config.clampedLibraryGridColumns == cols,
                        testTag = "library_grid_cols_$cols",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(libraryGridColumns = cols) }
                        }
                    )
                }
            }

            Hairline()

            Text("Track Long-Press Gesture", style = StudioType.body, color = c.label)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LibraryLongPressAction.entries.forEach { action ->
                    SelectablePill(
                        label = action.label,
                        selected = config.libraryLongPressAction == action,
                        testTag = "library_long_press_${action.name.lowercase()}",
                        onClick = {
                            haptics.tick()
                            onUpdateCustomization { it.copy(libraryLongPressAction = action) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChromeSwitchRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onToggle: (Boolean) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Switch) {
                haptics.tick()
                onToggle(!checked)
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = StudioType.subhead, color = c.label, modifier = Modifier.weight(1f))
        StudioSwitch(
            checked = checked,
            onCheckedChange = {
                haptics.tick()
                onToggle(it)
            },
            modifier = Modifier.testTag(testTag)
        )
    }
}
