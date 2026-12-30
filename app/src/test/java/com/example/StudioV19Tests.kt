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
import com.example.domain.StudioCustomizationConfig
import com.example.ui.RepeatMode
import com.example.ui.library.DetailPlayerSection
import com.example.ui.library.LibraryComputedStats
import com.example.ui.library.LibraryFilter
import com.example.ui.library.LibrarySortOrder
import com.example.ui.library.filterAndSortLibraryRecords
import com.example.ui.settings.SettingsGraphicsEffectsCard
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class StudioV19Tests {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack(
        id: Long = 1L,
        format: String = "FLAC",
        sampleRateHz: Int = 48_000,
        bitrateKbps: Int = 1411,
        waveformPoints: String = "0.2,0.5,0.7,0.4,0.3,0.6,0.8,0.5"
    ) = AudioEntity(
        id = id,
        title = "Amber Session $id",
        originalFileName = "amber_$id.mp4",
        outputFileName = "amber_$id.${format.lowercase()}",
        filePath = "/tmp/amber_$id.${format.lowercase()}",
        uriString = "file:///tmp/amber_$id.${format.lowercase()}",
        format = format,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        channels = 2,
        durationMs = 90_000L,
        fileSizeBytes = 10_000_000L,
        waveformPoints = waveformPoints
    )

    @Test
    fun audioQualityScorer_computesLufsPeakAndRmsReadout() {
        val clean = sampleTrack(id = 1L)
        val hot = sampleTrack(id = 2L, format = "M4A", bitrateKbps = 256, waveformPoints = "0.99,1.0,0.99,0.99,0.5,0.4,0.3,0.2")

        val report = AudioQualityScorer.analyzeTrack(clean)
        assertNotNull(report.peakDbfs)
        assertNotNull(report.rmsDbfs)
        assertNotNull(report.estimatedLufs)
        val readout = report.acousticReadout
        assertNotNull(readout)
        assertTrue(readout!!.contains("LUFS"))
        assertTrue(readout.contains("dBpk"))
        assertTrue(readout.contains("RMS"))

        val summary = AudioQualityScorer.summarizeLibrary(listOf(clean, hot))
        assertEquals(1, summary.peakWarningCount)
        assertEquals(1, summary.losslessCount)
    }

    @Test
    fun libraryComputedStats_countsLosslessAndPeakHotFilters() {
        val lossless = sampleTrack(id = 1L, format = "FLAC", sampleRateHz = 96_000)
        val hotLossy = sampleTrack(id = 2L, format = "M4A", bitrateKbps = 256, waveformPoints = "0.99,1.0,0.99,0.99,0.4,0.3,0.2,0.1")
        val tracks = listOf(lossless, hotLossy)

        val stats = LibraryComputedStats.compute(tracks, emptyList())
        assertEquals(1, stats.filterCounts[LibraryFilter.LOSSLESS])
        assertEquals(1, stats.filterCounts[LibraryFilter.PEAK_HOT])

        val losslessOnly = filterAndSortLibraryRecords(
            records = tracks,
            searchQuery = "",
            selectedFilter = LibraryFilter.LOSSLESS,
            selectedFormatFilter = null,
            selectedCollectionFilter = null,
            selectedSmartPlaylist = null,
            sortOrder = LibrarySortOrder.NEWEST,
            duplicateIds = emptySet(),
            recentCutoffMs = 0L
        )
        assertEquals(listOf(1L), losslessOnly.map { it.id })

        val hotOnly = filterAndSortLibraryRecords(
            records = tracks,
            searchQuery = "",
            selectedFilter = LibraryFilter.PEAK_HOT,
            selectedFormatFilter = null,
            selectedCollectionFilter = null,
            selectedSmartPlaylist = null,
            sortOrder = LibrarySortOrder.NEWEST,
            duplicateIds = emptySet(),
            recentCutoffMs = 0L
        )
        assertEquals(listOf(2L), hotOnly.map { it.id })
    }

    @Test
    fun detailPlayerSection_rendersAcousticReadoutAndAbFxToggle() {
        val track = sampleTrack(id = 21L)
        var bypassToggled = 0
        composeRule.setContent {
            StudioTheme(mode = AppearanceMode.DARK, accentPalette = StudioAccentPalette.AMBER) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DetailPlayerSection(
                        record = track,
                        isPlaying = false,
                        playbackProgress = 0.25f,
                        currentPositionMs = 22_500L,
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
                        onDeleteBookmark = {},
                        hasActiveFx = true,
                        masteringBypassActive = false,
                        onToggleMasteringBypass = { bypassToggled++ }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("detail_acoustic_readout").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail_ab_fx_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("A/B: FX On").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_ab_fx_toggle").performClick()
        assertEquals(1, bypassToggled)
    }

    @Test
    fun detailPlayerSection_simpleModeHidesSecondaryTelemetryAndKeepsAbToggle() {
        val track = sampleTrack(id = 22L)
        composeRule.setContent {
            StudioTheme(
                mode = AppearanceMode.LIGHT,
                accentPalette = StudioAccentPalette.AMBER,
                customization = StudioCustomizationConfig(simpleMode = true)
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DetailPlayerSection(
                        record = track,
                        isPlaying = false,
                        playbackProgress = 0.25f,
                        currentPositionMs = 22_500L,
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
                        onDeleteBookmark = {},
                        hasActiveFx = true,
                        masteringBypassActive = true
                    )
                }
            }
        }
        composeRule.onNodeWithTag("detail_acoustic_readout").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_crest_pill").assertDoesNotExist()
        composeRule.onNodeWithTag("detail_ab_fx_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("A/B: Dry").assertIsDisplayed()
    }

    @Test
    fun settingsGraphicsEffectsCard_togglesSimpleModeSwitch() {
        var config = StudioCustomizationConfig(simpleMode = false)
        composeRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT, accentPalette = StudioAccentPalette.AMBER) {
                SettingsGraphicsEffectsCard(
                    config = config,
                    onUpdateCustomization = { transform -> config = transform(config) }
                )
            }
        }
        composeRule.onNodeWithTag("settings_simple_mode_switch").performClick()
        assertTrue(config.simpleMode)
    }
}
