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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import com.example.domain.CustomizationTabOrder
import com.example.domain.LibraryDefaultSort
import com.example.domain.LibraryDoubleTapAction
import com.example.domain.StudioCustomizationConfig
import com.example.domain.StudioHomeSection
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.StudioSwitch
import com.example.ui.components.TextAction
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsNavAndHomeOrderCard(
    config: StudioCustomizationConfig,
    onUpdateCustomization: ((StudioCustomizationConfig) -> StudioCustomizationConfig) -> Unit,
    onResetSection: (CustomizationSection) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    val tabOrder = remember(config.tabOrderCsv) { CustomizationTabOrder.decode(config.tabOrderCsv) }
    val homeOrder = remember(config.homeSectionOrder) { StudioHomeSection.normalizeOrder(config.homeSectionOrder) }

    GroupedCard(modifier = Modifier.testTag("settings_nav_home_card")) {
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
                    Icon(Icons.Default.DashboardCustomize, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(Studio.formatSectionLabel("TABS, HOME & LIBRARY"), style = Studio.type.sectionLabel, color = c.labelSecondary)
                }
                TextAction(
                    text = "Reset Nav",
                    onClick = {
                        haptics.confirm()
                        onResetSection(CustomizationSection.NAVIGATION)
                    },
                    modifier = Modifier.testTag("reset_section_navigation")
                )
            }

            // Reorderable Bottom Tabs / Navigation Rail
            Text("Bottom Bar & Rail Order", style = StudioType.body, color = c.label)
            tabOrder.forEachIndexed { idx, tabName ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Studio.pill)
                        .background(c.surfaceHighlight)
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${idx + 1}. ${CustomizationTabOrder.labelFor(tabName)}",
                        style = StudioType.subhead,
                        color = c.label
                    )
                    Row {
                        IconButton(
                            enabled = idx > 0,
                            onClick = {
                                haptics.tick()
                                val next = CustomizationListOps.moveUp(tabOrder, tabName)
                                onUpdateCustomization { it.copy(tabOrderCsv = CustomizationTabOrder.encode(next)) }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("tab_move_up_${tabName.lowercase()}")
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move ${CustomizationTabOrder.labelFor(tabName)} up", tint = if (idx > 0) c.label else c.labelTertiary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            enabled = idx < tabOrder.lastIndex,
                            onClick = {
                                haptics.tick()
                                val next = CustomizationListOps.moveDown(tabOrder, tabName)
                                onUpdateCustomization { it.copy(tabOrderCsv = CustomizationTabOrder.encode(next)) }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("tab_move_down_${tabName.lowercase()}")
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move ${CustomizationTabOrder.labelFor(tabName)} down", tint = if (idx < tabOrder.lastIndex) c.label else c.labelTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Hairline()

            // Studio Home Section Order & Visibility
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Studio Home Sections", style = StudioType.body, color = c.label)
                TextAction(
                    text = "Reset Home",
                    onClick = {
                        haptics.confirm()
                        onResetSection(CustomizationSection.HOME)
                    },
                    modifier = Modifier.testTag("reset_section_home")
                )
            }
            homeOrder.forEachIndexed { idx, section ->
                val isHidden = section in config.hiddenHomeSections
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(Studio.pill)
                        .background(c.surfaceHighlight.copy(alpha = if (isHidden) 0.4f else 0.9f))
                        .padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = section.label,
                        style = StudioType.subhead,
                        color = if (isHidden) c.labelTertiary else c.label,
                        modifier = Modifier.weight(1f)
                    )
                    Row {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { cfg ->
                                    cfg.copy(
                                        hiddenHomeSections = CustomizationListOps.toggleHomeSection(
                                            cfg.hiddenHomeSections,
                                            section
                                        )
                                    )
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_toggle_${section.name.lowercase()}")
                        ) {
                            Icon(
                                imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (isHidden) "Show ${section.label}" else "Hide ${section.label}",
                                tint = if (isHidden) c.labelTertiary else c.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            enabled = idx > 0,
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { cfg ->
                                    cfg.copy(homeSectionOrder = CustomizationListOps.moveUp(homeOrder, section))
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move ${section.label} up", tint = if (idx > 0) c.label else c.labelTertiary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            enabled = idx < homeOrder.lastIndex,
                            onClick = {
                                haptics.tick()
                                onUpdateCustomization { cfg ->
                                    cfg.copy(homeSectionOrder = CustomizationListOps.moveDown(homeOrder, section))
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move ${section.label} down", tint = if (idx < homeOrder.lastIndex) c.label else c.labelTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Hairline()

            // Library Extra Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Library Defaults & Gestures", style = StudioType.body, color = c.label)
                TextAction(
                    text = "Reset Library",
                    onClick = {
                        haptics.confirm()
                        onResetSection(CustomizationSection.LIBRARY)
                    },
                    modifier = Modifier.testTag("reset_section_library")
                )
            }

            Text("Default Sort Order", style = StudioType.subhead, color = c.labelSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LibraryDefaultSort.entries.forEach { sort ->
                    SelectablePill(
                        label = sort.label,
                        selected = config.defaultLibrarySort == sort,
                        testTag = "lib_default_sort_${sort.name.lowercase()}"
                    ) {
                        haptics.tick()
                        onUpdateCustomization { it.copy(defaultLibrarySort = sort) }
                    }
                }
            }

            Text("Track Double-Tap Action", style = StudioType.subhead, color = c.labelSecondary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LibraryDoubleTapAction.entries.forEach { action ->
                    SelectablePill(
                        label = action.label,
                        selected = config.libraryDoubleTapAction == action,
                        testTag = "lib_double_tap_${action.name.lowercase()}"
                    ) {
                        haptics.tick()
                        onUpdateCustomization { it.copy(libraryDoubleTapAction = action) }
                    }
                }
            }

            CardToggleRow(
                title = "Show Album Art Thumbnails",
                subtitle = "When off, uses crisp circular play controls",
                checked = config.showLibraryAlbumArt,
                testTag = "lib_show_art_switch"
            ) { v -> onUpdateCustomization { it.copy(showLibraryAlbumArt = v) } }

            CardToggleRow(
                title = "Show Artist Subtitle Line",
                subtitle = "Display artist name below each track title",
                checked = config.showLibraryArtistLine,
                testTag = "lib_show_artist_switch"
            ) { v -> onUpdateCustomization { it.copy(showLibraryArtistLine = v) } }

            CardToggleRow(
                title = "Show Smart Tag Pills",
                subtitle = "Display folder, SRT/LRC, and AI pills on cards",
                checked = config.showLibraryTagPills,
                testTag = "lib_show_tags_switch"
            ) { v -> onUpdateCustomization { it.copy(showLibraryTagPills = v) } }
        }
    }
}

@Composable
private fun CardToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onToggle: (Boolean) -> Unit
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = StudioType.body, color = c.label)
            Text(subtitle, style = StudioType.caption, color = c.labelSecondary)
        }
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
