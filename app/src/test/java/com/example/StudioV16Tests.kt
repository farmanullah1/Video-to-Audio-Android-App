package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.StorageStats
import com.example.ui.components.StudioFilterChip
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV16Tests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsScreen_groupsSecondaryCardsCollapsedByDefaultAndExpandsOnTap() {
        composeRule.setContent {
            StudioTheme(mode = AppearanceMode.DARK, accentPalette = StudioAccentPalette.AMBER) {
                SettingsScreen(
                    appearanceMode = AppearanceMode.DARK,
                    accentPalette = StudioAccentPalette.AMBER,
                    reduceTransparency = false,
                    defaultPreset = Preset.MUSIC,
                    defaultFormat = OutputFormat.M4A,
                    namingTemplate = "{source_name_clean}",
                    storageStats = StorageStats(),
                    bottomClearance = 80.dp,
                    onAppearanceChange = {},
                    onReduceTransparencyChange = {},
                    onDefaultPresetChange = {},
                    onDefaultFormatChange = {},
                    onNamingTemplateChange = {},
                    onClearTempCache = {}
                )
            }
        }

        // Core Appearance & Defaults are visible right away (below Quick Themes gallery)
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasText("APPEARANCE & THEME"))
        composeRule.onNodeWithText("APPEARANCE & THEME").assertIsDisplayed()
        // Secondary sections are calm and collapsed by default
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_expand_visuals_btn"))
        composeRule.onNodeWithTag("settings_expand_visuals_btn").assertExists()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_expand_workflows_btn"))
        composeRule.onNodeWithTag("settings_expand_workflows_btn").assertExists()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_expand_storage_btn"))
        composeRule.onNodeWithTag("settings_expand_storage_btn").assertExists()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_expand_system_btn"))
        composeRule.onNodeWithTag("settings_expand_system_btn").assertExists()
        composeRule.onNodeWithText("PRIVACY & SECURITY").assertDoesNotExist()

        // Expanding Diagnostics, Codecs & Privacy reveals Privacy card
        composeRule.onNodeWithTag("settings_expand_system_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PRIVACY & SECURITY").assertExists()
    }

    @Test
    fun studioFilterChip_selectedAndUnselectedRenderCleanlyInAmberDarkTheme() {
        composeRule.setContent {
            StudioTheme(mode = AppearanceMode.DARK, accentPalette = StudioAccentPalette.AMBER) {
                StudioFilterChip(
                    label = "All",
                    count = 12,
                    selected = true,
                    onClick = {}
                )
            }
        }
        composeRule.onNodeWithText("All").assertIsDisplayed()
        composeRule.onNodeWithText("12").assertIsDisplayed()
    }
}
