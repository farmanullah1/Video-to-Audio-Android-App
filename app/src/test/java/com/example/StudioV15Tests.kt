package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.AudioEntity
import com.example.domain.AccentColorUtils
import com.example.domain.StudioCustomizationConfig
import com.example.ui.StudioUiState
import com.example.ui.library.DetailInfoExportSection
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.LightColors
import com.example.ui.theme.OledDarkColors
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV15Tests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun warmAmberGoldTheme_defaultsAreConfiguredForWhiteLightAndOledDark() {
        assertEquals("Warm Amber Gold", StudioAccentPalette.AMBER.label)
        assertEquals(0xFFC67F00L, StudioAccentPalette.AMBER.lightHex)
        assertEquals(0xFFFFBE1AL, StudioAccentPalette.AMBER.darkHex)
        assertEquals(Color.White, LightColors.background)
        assertEquals(Color.Black, OledDarkColors.background)
        assertEquals(Color(0xFFC67F00), LightColors.accent)
        assertEquals(Color(0xFFFFBE1A), OledDarkColors.accent)
        assertTrue(StudioCustomizationConfig().pureOledBlack)
        assertEquals(StudioAccentPalette.AMBER, StudioUiState().accentPalette)
    }

    @Test
    fun warmAmberGold_onAccentInkUsesHighContrastDarkInk() {
        assertEquals(0xFF0B0B0FL, AccentColorUtils.computeOnAccentArgb(StudioAccentPalette.AMBER.darkHex))
        assertEquals(0xFF0B0B0FL, AccentColorUtils.computeOnAccentArgb(StudioAccentPalette.AMBER.lightHex))
    }

    @Test
    fun detailInfoExportSection_collapsibleSectionsStartCollapsedAndExpandOnTap() {
        val sample = AudioEntity(
            id = 42L,
            title = "Amber Session",
            originalFileName = "amber.mp4",
            outputFileName = "amber.m4a",
            filePath = "/tmp/amber.m4a",
            uriString = "file:///tmp/amber.m4a",
            format = "M4A",
            bitrateKbps = 256,
            sampleRateHz = 48000,
            channels = 2,
            durationMs = 12_000L,
            fileSizeBytes = 2048L
        )

        composeRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DetailInfoExportSection(
                        record = sample,
                        isBusy = false,
                        hasActiveFx = false,
                        playbackSpeed = 1f,
                        playbackPitch = 1f,
                        masteringCompress = false,
                        masteringVocalRemover = false,
                        onMasteringCompressChange = {},
                        onMasteringVocalRemoverChange = {},
                        onUpdateCoverArt = {},
                        onUpdateMetadata = { _, _, _, _, _ -> },
                        onExportAudiogram = {},
                        onSetRingtone = {},
                        onTranscodeFormat = {},
                        onBakePlaybackEffects = {},
                        onShareZipBundle = {},
                        onStartWifiShare = {},
                        onExportToMusic = {},
                        onShare = {}
                    )
                }
            }
        }

        // Secondary cards start collapsed for a calmer minimal Detail screen
        composeRule.onNodeWithTag("analysis_scan_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("save_track_note_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("spatial_width_slider").assertDoesNotExist()

        // Tapping Audio Insights expands loudness/analysis/spectrogram cards
        composeRule.onNodeWithTag("detail_expand_insights_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("analysis_scan_btn").performScrollTo().assertIsDisplayed()

        // Tapping Notes & Spec Report expands notes and report cards
        composeRule.onNodeWithTag("detail_expand_notes_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("save_track_note_btn").performScrollTo().assertIsDisplayed()

        // Tapping Spatial Audio & Reverb expands stereo width / reverb card
        composeRule.onNodeWithTag("detail_expand_reverb_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("spatial_width_slider").performScrollTo().assertIsDisplayed()
    }
}
