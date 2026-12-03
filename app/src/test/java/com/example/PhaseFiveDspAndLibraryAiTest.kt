package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.dsp.AudioEqualizerHelper
import com.example.dsp.EqualizerState
import com.example.ui.library.LibraryScreen
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class PhaseFiveDspAndLibraryAiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun audioEqualizerHelper_computeEffectiveBandLevels_appliesVocalEnhancerAndClampsBounds() {
        val plain = EqualizerState(
            isEnabled = true,
            bandLevels = listOf(0, 1, 2, 3, 4),
            vocalEnhancer = false
        )
        assertEquals(listOf(0, 1, 2, 3, 4), AudioEqualizerHelper.computeEffectiveBandLevels(plain))

        val vocalBypassed = plain.copy(isEnabled = false, vocalEnhancer = true)
        assertEquals(listOf(0, 1, 2, 3, 4), AudioEqualizerHelper.computeEffectiveBandLevels(vocalBypassed))

        val vocalActive = EqualizerState(
            isEnabled = true,
            bandLevels = listOf(-11, 0, 2, 10, 4),
            vocalEnhancer = true
        )
        assertEquals(listOf(-12, 0, 2, 12, 4), AudioEqualizerHelper.computeEffectiveBandLevels(vocalActive))
    }

    @Test
    fun libraryScreen_displaysInlineAiProgressBannerChipsAndCompletedBadges() {
        var cancelled = false
        val records = listOf(
            AudioEntity(
                id = 1L,
                title = "Active Speech",
                originalFileName = "speech.mp4",
                outputFileName = "Active_Speech.m4a",
                filePath = "/tmp/active.m4a",
                uriString = "file:///tmp/active.m4a",
                format = "m4a",
                bitrateKbps = 128,
                sampleRateHz = 44100,
                channels = 1,
                durationMs = 60_000L,
                fileSizeBytes = 2048L,
                timestamp = 3000L
            ),
            AudioEntity(
                id = 2L,
                title = "Queued Episode",
                originalFileName = "ep.mp4",
                outputFileName = "Queued_Episode.m4a",
                filePath = "/tmp/queued.m4a",
                uriString = "file:///tmp/queued.m4a",
                format = "m4a",
                bitrateKbps = 128,
                sampleRateHz = 44100,
                channels = 2,
                durationMs = 90_000L,
                fileSizeBytes = 4096L,
                timestamp = 2000L
            ),
            AudioEntity(
                id = 3L,
                title = "Finished Track",
                originalFileName = "done.mp4",
                outputFileName = "Finished_Track.m4a",
                filePath = "/tmp/done.m4a",
                uriString = "file:///tmp/done.m4a",
                format = "m4a",
                bitrateKbps = 192,
                sampleRateHz = 44100,
                channels = 2,
                durationMs = 120_000L,
                fileSizeBytes = 8192L,
                timestamp = 1000L,
                transcriptText = "1\n00:00:00,000 --> 00:00:02,000\nDone.",
                lyricsText = "[00:00.00] Done",
                aiSummary = "Complete summary."
            )
        )

        composeTestRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT, reduceMotion = true) {
                LibraryScreen(
                    records = records,
                    currentlyPlayingId = null,
                    isPlaying = false,
                    playbackProgress = 0f,
                    bottomClearance = 0.dp,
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
                    aiBusyTrackId = 1L,
                    aiQueuedTrackIds = setOf(2L),
                    aiStatusMessage = "Transcribing \"Active Speech\" with Gemini AI...",
                    onCancelAi = { cancelled = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("library_ai_banner", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Transcribing \"Active Speech\" with Gemini AI...", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("1 track queued in background", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("library_ai_busy_1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("library_ai_queued_2", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("SRT", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("LRC", useUnmergedTree = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("library_ai_cancel_button", useUnmergedTree = true).performClick()
        assertTrue(cancelled)
    }
}
