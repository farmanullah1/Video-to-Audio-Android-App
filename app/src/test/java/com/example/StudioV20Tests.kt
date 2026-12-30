package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.domain.LibraryViewMode
import com.example.domain.OutputFormat
import com.example.domain.StudioCustomizationConfig
import com.example.domain.WaveformColorTheme
import com.example.export.AudiogramTheme
import com.example.ui.components.heatmapColorForAmplitude
import com.example.ui.convert.EmptyConvertState
import com.example.ui.library.LibraryCoverGridTile
import com.example.ui.library.LibraryScreen
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class StudioV20Tests {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack(
        id: Long = 1L,
        title: String = "Sunlit Master",
        format: String = "FLAC"
    ) = AudioEntity(
        id = id,
        title = title,
        originalFileName = "sunlit_$id.mp4",
        outputFileName = "sunlit_$id.${format.lowercase()}",
        filePath = "/tmp/sunlit_$id.${format.lowercase()}",
        uriString = "file:///tmp/sunlit_$id.${format.lowercase()}",
        format = format,
        bitrateKbps = 1411,
        sampleRateHz = 48_000,
        channels = 2,
        durationMs = 125_000L,
        fileSizeBytes = 14_000_000L,
        waveformPoints = "0.2,0.5,0.8,0.4,0.3,0.9,0.7,0.5"
    )

    @Test
    fun audiogramThemes_includeSunlitPearlAndAmberOled() {
        assertTrue(AudiogramTheme.SUNLIT_PEARL in AudiogramTheme.entries)
        assertTrue(AudiogramTheme.AMBER_OLED in AudiogramTheme.entries)
        assertTrue(AudiogramTheme.SUNLIT_PEARL.isLightSurface)
        assertFalse(AudiogramTheme.AMBER_OLED.isLightSurface)
        assertEquals(0xFF000000.toInt(), AudiogramTheme.AMBER_OLED.bgTopArgb)
    }

    @Test
    fun waveformHeatmap_interpolatesQuietAccentWarningAndDangerStops() {
        assertTrue(WaveformColorTheme.HEATMAP in WaveformColorTheme.entries)
        val quiet = Color(0xFF64748B)
        val accent = Color(0xFFFFBE1A)
        val warning = Color(0xFFF59E0B)
        val danger = Color(0xFFEF4444)

        assertEquals(quiet, heatmapColorForAmplitude(0f, quiet, accent, warning, danger))
        assertEquals(accent, heatmapColorForAmplitude(0.48f, quiet, accent, warning, danger))
        assertEquals(warning, heatmapColorForAmplitude(0.85f, quiet, accent, warning, danger))
        assertEquals(danger, heatmapColorForAmplitude(1.0f, quiet, accent, warning, danger))
        // Negative amplitude mirrors symmetrically
        assertEquals(danger, heatmapColorForAmplitude(-1.0f, quiet, accent, warning, danger))
    }

    @Test
    fun emptyConvertState_showsResumeCardAndExpandsToolsTray() {
        val resume = sampleTrack(id = 42L, title = "Morning Podcast")
        var opened = false
        var played = false

        composeRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT, accentPalette = StudioAccentPalette.AMBER) {
                EmptyConvertState(
                    selectedFormat = OutputFormat.FLAC,
                    isProbing = false,
                    isLoadingSample = false,
                    errorBanner = null,
                    bottomClearance = 80.dp,
                    onboardingDismissed = true,
                    onDismissOnboarding = {},
                    onQuickFormatSelect = {},
                    onOpenOptions = {},
                    onPickVideos = {},
                    onBrowseFiles = {},
                    onLoadSampleVideo = {},
                    onOpenRecorder = {},
                    onOpenVoiceoverDuck = {},
                    onDismissErrorBanner = {},
                    resumeRecord = resume,
                    isResumePlaying = false,
                    resumeProgress = 0.4f,
                    onOpenResumeRecord = { opened = true },
                    onTogglePlayResumeRecord = { played = true }
                )
            }
        }

        composeRule.onNodeWithTag("studio_resume_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("CONTINUE LISTENING").assertIsDisplayed()
        composeRule.onNodeWithText("Morning Podcast").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_resume_play_button").performClick()
        assertTrue(played)
        composeRule.onNodeWithTag("studio_resume_card").performClick()
        assertTrue(opened)

        // Secondary tools start collapsed and expand cleanly on tap
        composeRule.onNodeWithTag("record_audio_button").assertDoesNotExist()
        composeRule.onNodeWithTag("studio_tools_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("record_audio_button").assertExists()
    }

    @Test
    fun libraryScreen_togglesBetweenListAndCoverGridModes() {
        var mode = LibraryViewMode.LIST
        val tracks = listOf(sampleTrack(id = 1L, title = "Track One"), sampleTrack(id = 2L, title = "Track Two"))

        composeRule.setContent {
            StudioTheme(
                mode = AppearanceMode.DARK,
                accentPalette = StudioAccentPalette.AMBER,
                customization = StudioCustomizationConfig(libraryViewMode = mode)
            ) {
                LibraryScreen(
                    records = tracks,
                    currentlyPlayingId = null,
                    isPlaying = false,
                    playbackProgress = 0f,
                    bottomClearance = 80.dp,
                    onSelectRecord = {},
                    onTogglePlay = {},
                    onToggleFavorite = { _, _ -> },
                    onShare = {},
                    onExportToMusic = {},
                    onDelete = {},
                    onBatchFavorite = { _, _ -> },
                    onBatchExportToMusic = {},
                    onBatchDelete = {},
                    onNavigateToConvert = {},
                    onSetLibraryViewMode = { mode = it }
                )
            }
        }

        composeRule.onNodeWithTag("library_view_mode_toggle").assertIsDisplayed().performClick()
        assertEquals(LibraryViewMode.GRID, mode)
    }

    @Test
    fun libraryCoverGridTile_rendersMetadataAndInvokesPlay() {
        val track = sampleTrack(id = 77L, title = "Velvet Take", format = "FLAC")
        var playTapped = false

        composeRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT, accentPalette = StudioAccentPalette.AMBER) {
                LibraryCoverGridTile(
                    record = track,
                    isThisCurrent = false,
                    isThisPlaying = false,
                    playbackProgress = 0f,
                    isSelectionMode = false,
                    isSelected = false,
                    isDetailFocused = false,
                    onCardClick = {},
                    onTogglePlay = { playTapped = true }
                )
            }
        }

        composeRule.onNodeWithTag("library_grid_tile_77").assertIsDisplayed()
        composeRule.onNodeWithText("Velvet Take").assertIsDisplayed()
        composeRule.onNodeWithText("LOSSLESS").assertIsDisplayed()
        composeRule.onNodeWithTag("library_grid_play_77").performClick()
        assertTrue(playTapped)
    }
}
