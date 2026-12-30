package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.domain.OutputFormat
import com.example.ui.convert.EmptyConvertState
import com.example.ui.library.LibraryTrackCard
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
class StudioV17Tests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun emptyConvertState_showsStudioCapabilitiesSpecStripAndQuickTools() {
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
                    onDismissErrorBanner = {}
                )
            }
        }

        composeRule.onNodeWithText("FORMATS").assertIsDisplayed()
        composeRule.onNodeWithText("FLAC · M4A · WAV").assertIsDisplayed()
        composeRule.onNodeWithText("48 kHz · 24-bit").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_tools_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("record_audio_button").assertExists()
        composeRule.onNodeWithTag("voiceover_duck_button").assertExists()
        composeRule.onNodeWithTag("multi_track_mixer_button").assertExists()
    }

    @Test
    fun libraryTrackCard_showsAccurateSampleRateAndChannelLayoutDetail() {
        val track = AudioEntity(
            id = 7L,
            title = "Pearl Master",
            originalFileName = "pearl.mp4",
            outputFileName = "pearl.flac",
            filePath = "/tmp/pearl.flac",
            uriString = "file:///tmp/pearl.flac",
            format = "FLAC",
            bitrateKbps = 960,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 95_000L,
            fileSizeBytes = 12_500_000L
        )

        composeRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT, accentPalette = StudioAccentPalette.AMBER) {
                LibraryTrackCard(
                    record = track,
                    isThisCurrent = false,
                    isThisPlaying = false,
                    playbackProgress = 0f,
                    isSelectionMode = false,
                    isSelected = false,
                    isDetailFocused = false,
                    aiBusyTrackId = null,
                    aiQueuedTrackIds = emptySet(),
                    onCardClick = {},
                    onSelectionToggle = {},
                    onTogglePlay = {},
                    onToggleFavorite = {},
                    onPlayNext = {},
                    onAddToQueue = {},
                    onShare = {},
                    onExportToMusic = {},
                    onDelete = {}
                )
            }
        }

        composeRule.onNodeWithText("FLAC").assertIsDisplayed()
        composeRule.onNodeWithText("44.1 kHz · Stereo").assertIsDisplayed()
    }
}
