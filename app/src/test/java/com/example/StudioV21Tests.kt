package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.data.PlaylistEntity
import com.example.data.PlaylistWithTracks
import com.example.domain.AudiogramBrandTemplate
import com.example.domain.AudiogramTemplateCodec
import com.example.domain.CuePinCategory
import com.example.domain.HapticFeelProfile
import com.example.domain.LoudnessHeadroomState
import com.example.domain.LoudnessTargetEvaluator
import com.example.domain.MasteringLufsTarget
import com.example.domain.OutputFormat
import com.example.domain.QueueWaveformMath
import com.example.domain.SpotlightIndex
import com.example.domain.StudioCustomizationConfig
import com.example.domain.StudioWorkflowRecipe
import com.example.domain.WaveformCuePinClassifier
import com.example.export.AudiogramAspect
import com.example.export.AudiogramFrameLayout
import com.example.export.AudiogramGrainPattern
import com.example.export.AudiogramStyleConfig
import com.example.ui.components.StudioCommandPaletteSheet
import com.example.ui.convert.EmptyConvertState
import com.example.ui.library.LibraryPinnedFavoritesStrip
import com.example.ui.library.ZenTurntablePlayerOverlay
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
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp-xxhdpi")
class StudioV21Tests {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleRecord(
        id: Long = 1L,
        title: String = "Morning Coffee Cast",
        artist: String = "Elena",
        isFavorite: Boolean = false,
        lyrics: String = "[00:00.00]Welcome back to the studio\n[00:10.00]Enjoy warm amber sound"
    ) = AudioEntity(
        id = id,
        title = title,
        artist = artist,
        album = "Season 2",
        genre = "Podcast",
        originalFileName = "sample_$id.mp4",
        outputFileName = "sample_$id.m4a",
        filePath = "/tmp/sample_$id.m4a",
        uriString = "file:///tmp/sample_$id.m4a",
        format = "m4a",
        bitrateKbps = 192,
        sampleRateHz = 48_000,
        channels = 2,
        durationMs = 120_000L,
        fileSizeBytes = 2_400_000L,
        favorite = isFavorite,
        lyricsText = lyrics,
        timestamp = 1_700_000_000_000L + id
    )

    @Test
    fun loudnessTargetEvaluator_computesDeltaAndClipRisk() {
        val boost = LoudnessTargetEvaluator.evaluate(
            currentLufs = -19.0,
            peakDbfs = -8.0,
            target = MasteringLufsTarget.STREAMING_14
        )
        assertEquals(5.0, boost.deltaDb ?: 0.0, 0.01)
        assertEquals(LoudnessHeadroomState.NEEDS_BOOST, boost.state)

        val clipRisk = LoudnessTargetEvaluator.evaluate(
            currentLufs = -18.0,
            peakDbfs = -1.0,
            target = MasteringLufsTarget.CLUB_9
        )
        assertEquals(LoudnessHeadroomState.CLIP_RISK, clipRisk.state)
        assertEquals("+9.0 dB", clipRisk.formattedDelta)

        val onTarget = LoudnessTargetEvaluator.evaluate(
            currentLufs = -16.2,
            peakDbfs = -3.0,
            target = MasteringLufsTarget.PODCAST_16
        )
        assertEquals(LoudnessHeadroomState.ON_TARGET, onTarget.state)
    }

    @Test
    fun waveformCuePinClassifier_categorizesAndJumps() {
        val bookmarks = listOf(
            BookmarkEntity(id = 1L, recordId = 1L, positionMs = 10_000L, label = "Intro music"),
            BookmarkEntity(id = 2L, recordId = 1L, positionMs = 40_000L, label = "Main hook drop"),
            BookmarkEntity(id = 3L, recordId = 1L, positionMs = 75_000L, label = "Cut cough pause"),
            BookmarkEntity(id = 4L, recordId = 1L, positionMs = 100_000L, label = "Key quote")
        )
        val pins = WaveformCuePinClassifier.buildPins(bookmarks, durationMs = 120_000L)
        assertEquals(CuePinCategory.INTRO, pins[0].category)
        assertEquals(CuePinCategory.HOOK, pins[1].category)
        assertEquals(CuePinCategory.EDIT, pins[2].category)
        assertEquals(CuePinCategory.QUOTE, pins[3].category)

        val prev = WaveformCuePinClassifier.findPreviousCue(bookmarks, currentPositionMs = 50_000L)
        assertEquals(2L, prev?.id)
        val next = WaveformCuePinClassifier.findNextCue(bookmarks, currentPositionMs = 50_000L)
        assertEquals(3L, next?.id)
    }

    @Test
    fun audiogramFrameLayoutGrainAndTemplates_roundTripCleanly() {
        val style = AudiogramStyleConfig(
            frameLayout = AudiogramFrameLayout.EDITORIAL_SPLIT,
            showFilmGrain = true
        )
        val encoded = AudiogramTemplateCodec.encode(
            listOf(
                AudiogramBrandTemplate(
                    id = "tpl_1",
                    name = "Editorial Film",
                    aspect = AudiogramAspect.SQUARE_1_1,
                    includeCaptions = true,
                    styleConfig = style,
                    createdAtMs = 1000L
                )
            )
        )
        val decoded = AudiogramTemplateCodec.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals(AudiogramFrameLayout.EDITORIAL_SPLIT, decoded[0].styleConfig.frameLayout)
        assertTrue(decoded[0].styleConfig.showFilmGrain)

        val specks = AudiogramGrainPattern.sampleSpecks(count = 64, seed = 7331)
        assertEquals(64, specks.size)
        assertTrue(specks.all { it.xFraction in 0f..1f && it.yFraction in 0f..1f })
    }

    @Test
    fun queueWaveformMathAndSpotlightIndex_returnExpectedItems() {
        val barsA = QueueWaveformMath.derivePreviewBars("clip_a.mp4", 30_000L, 28)
        val barsB = QueueWaveformMath.derivePreviewBars("clip_a.mp4", 30_000L, 28)
        assertEquals(28, barsA.size)
        assertEquals(barsA, barsB)

        val actions = SpotlightIndex.defaultActions(simpleMode = false, isGridView = false)
        val records = listOf(sampleRecord(1L, title = "Synth Jam"), sampleRecord(2L, title = "Deep Talk"))
        val playlists = listOf(PlaylistWithTracks(PlaylistEntity(id = 9L, name = "Focus Mix"), records))
        val hits = SpotlightIndex.filterEntries("synth", actions, records, playlists)
        assertTrue(hits.any { it.title == "Synth Jam" })

        val cfg = StudioCustomizationConfig(hapticFeelProfile = HapticFeelProfile.MECHANICAL)
        assertEquals(HapticFeelProfile.MECHANICAL, cfg.hapticFeelProfile)
    }

    @Test
    fun emptyConvertState_triggersCommandPaletteAndWorkflowRecipe() {
        var paletteOpened = false
        var appliedRecipe: StudioWorkflowRecipe? = null
        composeRule.setContent {
            StudioTheme {
                EmptyConvertState(
                    selectedFormat = OutputFormat.M4A,
                    isProbing = false,
                    isLoadingSample = false,
                    errorBanner = null,
                    bottomClearance = androidx.compose.ui.unit.Dp(0f),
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
                    onOpenCommandPalette = { paletteOpened = true },
                    onApplyWorkflowRecipe = { appliedRecipe = it }
                )
            }
        }
        composeRule.onNodeWithTag("header_command_palette_button").performClick()
        assertTrue(paletteOpened)

        composeRule.onNodeWithTag("studio_recipe_podcast_prep").performScrollTo().performClick()
        assertEquals(StudioWorkflowRecipe.PODCAST_PREP, appliedRecipe)
    }

    @Test
    fun pinnedFavoritesStrip_andZenTurntableOverlay_renderAndRespond() {
        val fav = sampleRecord(42L, title = "Golden Vinyl", isFavorite = true)
        var playedTrack: AudioEntity? = null
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            StudioTheme {
                LibraryPinnedFavoritesStrip(
                    favorites = listOf(fav),
                    currentlyPlayingId = fav.id,
                    isPlaying = true,
                    onSelectRecord = {},
                    onTogglePlay = { playedTrack = it }
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("library_pinned_favorites_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("library_favorite_play_42").performClick()
        assertNotNull(playedTrack)
    }

    @Test
    fun zenTurntableOverlay_showsSyncedLyricAndDismisses() {
        val rec = sampleRecord(7L, title = "Midnight Loop")
        var dismissed = false
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            StudioTheme {
                ZenTurntablePlayerOverlay(
                    record = rec,
                    isPlaying = false,
                    playbackProgress = 0.25f,
                    currentPositionMs = 12_000L,
                    spectrumBands = emptyList(),
                    bookmarks = emptyList(),
                    canSkipPrevious = true,
                    canSkipNext = true,
                    onTogglePlay = {},
                    onSeek = {},
                    onSkip = {},
                    onSkipPrevious = {},
                    onSkipNext = {},
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("zen_turntable_player").assertIsDisplayed()
        composeRule.onNodeWithTag("zen_active_lyric").assertIsDisplayed()
        composeRule.onNodeWithTag("zen_player_close_button").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun commandPaletteSheet_filtersAndExecutesAction() {
        var executedKey: String? = null
        composeRule.setContent {
            StudioTheme {
                StudioCommandPaletteSheet(
                    records = listOf(sampleRecord(1L, title = "Studio Tape")),
                    playlists = emptyList(),
                    simpleMode = false,
                    isGridView = false,
                    onDismiss = {},
                    onExecuteAction = { executedKey = it },
                    onSelectTrack = {},
                    onSelectPlaylist = {}
                )
            }
        }
        composeRule.onNodeWithTag("command_palette_search_input").performTextInput("equalizer")
        composeRule.onNodeWithTag("command_palette_item_act_eq").performClick()
        assertEquals(SpotlightIndex.ACTION_OPEN_EQUALIZER, executedKey)
    }
}
