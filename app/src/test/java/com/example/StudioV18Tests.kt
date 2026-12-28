package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.AudioEntity
import com.example.domain.AudioQualityScorer
import com.example.domain.AudioQualityTier
import com.example.ui.RepeatMode
import com.example.ui.library.DetailPlayerSection
import com.example.ui.library.LibraryTrackCard
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class StudioV18Tests {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack(
        id: Long = 1L,
        format: String = "FLAC",
        sampleRateHz: Int = 96_000,
        bitrateKbps: Int = 1411,
        channels: Int = 2,
        durationMs: Long = 90_000L,
        waveformCsv: String = "0.2,0.5,0.8,0.4,0.3,0.7,0.9,0.5,0.2,0.6"
    ) = AudioEntity(
        id = id,
        title = "Gold Session",
        originalFileName = "gold.mp4",
        outputFileName = "gold.${format.lowercase()}",
        filePath = "/tmp/gold.${format.lowercase()}",
        uriString = "file:///tmp/gold.${format.lowercase()}",
        format = format,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        channels = channels,
        durationMs = durationMs,
        fileSizeBytes = 10_000_000L,
        waveformPoints = waveformCsv
    )

    @Test
    fun audioQualityScorer_classifiesAllTiersAccurately() {
        assertEquals(AudioQualityTier.HI_RES, AudioQualityScorer.classifyTier("FLAC", 96_000, 2100))
        assertEquals(AudioQualityTier.LOSSLESS, AudioQualityScorer.classifyTier("WAV", 48_000, 1536))
        assertEquals(AudioQualityTier.STUDIO_HQ, AudioQualityScorer.classifyTier("M4A", 48_000, 256))
        assertEquals(AudioQualityTier.STANDARD, AudioQualityScorer.classifyTier("MP3", 44_100, 160))
        assertEquals(AudioQualityTier.COMPACT, AudioQualityScorer.classifyTier("OGG", 44_100, 96))
    }

    @Test
    fun audioQualityScorer_detectsClippingRiskAndCrestFactor() {
        val clean = AudioQualityScorer.analyzeTrack(sampleTrack(sampleRateHz = 44_100))
        assertEquals("44.1 kHz", clean.sampleRateLabel)
        assertEquals("Stereo", clean.channelLabel)
        assertNotNull(clean.crestFactorDb)
        assertFalse(clean.hasPeakWarning)

        val hot = AudioQualityScorer.analyzeTrack(
            sampleTrack(waveformCsv = "0.99,1.0,0.99,0.99,0.5,0.4,0.3,0.2")
        )
        assertTrue(hot.hasPeakWarning)
    }

    @Test
    fun audioQualityScorer_summarizesLibraryTelemetry() {
        val tracks = listOf(
            sampleTrack(id = 1L, format = "FLAC", sampleRateHz = 96_000, bitrateKbps = 2000, durationMs = 60_000L),
            sampleTrack(id = 2L, format = "M4A", sampleRateHz = 48_000, bitrateKbps = 256, durationMs = 125_000L)
        )
        val summary = AudioQualityScorer.summarizeLibrary(tracks)
        assertEquals(2, summary.trackCount)
        assertEquals(1, summary.losslessCount)
        assertEquals(1, summary.hiResCount)
        assertEquals("3m 5s", summary.formattedDuration)
        assertEquals(1128, summary.averageBitrateKbps)
    }

    @Test
    fun libraryTrackCard_rendersLosslessBadgeAndMiniWaveformStrip() {
        val track = sampleTrack(id = 9L, format = "FLAC", sampleRateHz = 48_000)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT, accentPalette = StudioAccentPalette.AMBER) {
                LibraryTrackCard(
                    record = track,
                    isThisCurrent = true,
                    isThisPlaying = true,
                    playbackProgress = 0.45f,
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
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("track_tier_9", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("library_mini_wave_9", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun detailPlayerSection_togglesRemainingDurationAndShowsSpecPills() {
        val track = sampleTrack(id = 12L, format = "FLAC", sampleRateHz = 44_100, durationMs = 90_000L)
        composeRule.setContent {
            StudioTheme(mode = AppearanceMode.DARK, accentPalette = StudioAccentPalette.AMBER) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DetailPlayerSection(
                        record = track,
                        isPlaying = false,
                        playbackProgress = 0.33f,
                        currentPositionMs = 30_000L,
                        playbackSpeed = 1f,
                        playbackPitch = 1f,
                        canSkipPrevious = false,
                        canSkipNext = false,
                        autoPlayNext = true,
                        isShuffleEnabled = false,
                        repeatMode = RepeatMode.OFF,
                        abLoopStartMs = null,
                        abLoopEndMs = null,
                        isAbLoopEnabled = false,
                        onTogglePlay = {},
                        onSeek = {},
                        onSkip = {},
                        onSkipPrevious = {},
                        onSkipNext = {},
                        onToggleAutoPlayNext = {},
                        onToggleShuffle = {},
                        onCycleRepeat = {},
                        onOpenQueue = {},
                        onSpeedChange = {},
                        onPitchChange = {},
                        onOpenEqualizer = {},
                        onSetAbLoopStart = {},
                        onSetAbLoopEnd = {},
                        onToggleAbLoop = {},
                        onClearAbLoop = {},
                        spectrumBands = List(16) { 0.2f },
                        bookmarks = emptyList(),
                        onAddBookmark = {},
                        onDeleteBookmark = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("detail_spec_pill").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail_crest_pill").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("01:30").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail_duration_toggle").performScrollTo().performClick()
        composeRule.onNodeWithText("-01:00").performScrollTo().assertIsDisplayed()
    }
}
