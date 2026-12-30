package com.example

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.AudioEntity
import com.example.domain.AmbientSoundscape
import com.example.domain.BatchRenameTransform
import com.example.domain.ChromaticNoteMath
import com.example.domain.CrossfadeCurve
import com.example.domain.CrossfadeDeckMath
import com.example.domain.HeatStripZone
import com.example.domain.LibraryHealthBadgeMath
import com.example.domain.LoudnessHeatStripMath
import com.example.domain.PinnedToolKey
import com.example.domain.PinnedToolsCodec
import com.example.domain.SoundbiteFinder
import com.example.domain.SpotlightIndex
import com.example.dsp.ProceduralSynthMath
import com.example.ui.components.AmbientSoundscapeSheet
import com.example.ui.components.QuickPinsEditorSheet
import com.example.ui.components.ReferenceToneSheet
import com.example.ui.library.AudiogramExportSheet
import com.example.ui.library.LiveCrossfadeDeckSheet
import com.example.ui.library.LoudnessHeatStripBar
import com.example.ui.library.QuoteCardExportSheet
import com.example.ui.library.SoundbiteFinderCard
import com.example.ui.settings.SettingsQuickPinsCard
import com.example.ui.theme.StudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.pow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, qualifiers = "w411dp-h915dp-xxhdpi")
class StudioV23Tests {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack(
        id: Long = 1L,
        title: String = "Morning Coffee [Live] (copy)",
        artist: String = "Maya",
        durationMs: Long = 180_000L,
        sizeBytes: Long = 3_500_000L
    ) = AudioEntity(
        id = id,
        title = title,
        artist = artist,
        album = "Sessions",
        genre = "Jazz",
        originalFileName = "track_$id.mp4",
        outputFileName = "track_$id.m4a",
        filePath = "/tmp/track_$id.m4a",
        uriString = "file:///tmp/track_$id.m4a",
        format = "m4a",
        bitrateKbps = 192,
        sampleRateHz = 48_000,
        channels = 2,
        durationMs = durationMs,
        fileSizeBytes = sizeBytes,
        lyricsText = "[00:00.00]Sunrise over glass\n[00:40.00]Hold this golden chorus hook\n[01:20.00]Drift into the evening rain",
        timestamp = System.currentTimeMillis()
    )

    @Test
    fun crossfadeDeckMath_linearAndEqualPowerGains() {
        val midLinear = CrossfadeDeckMath.computeGains(0.5f, CrossfadeCurve.LINEAR)
        assertEquals(0.5f, midLinear.gainA, 0.001f)
        assertEquals(0.5f, midLinear.gainB, 0.001f)

        val midEq = CrossfadeDeckMath.computeGains(0.5f, CrossfadeCurve.EQUAL_POWER)
        val powerSum = midEq.gainA.toDouble().pow(2) + midEq.gainB.toDouble().pow(2)
        assertEquals(1.0, powerSum, 0.002)

        assertEquals("2.00× len", CrossfadeDeckMath.tempoRatioLabel(60_000L, 120_000L))
    }

    @Test
    fun soundbiteFinder_returnsRankedNonOverlappingHighlights() {
        val wave = MutableList(120) { 0.25f }
        for (i in 20..35) wave[i] = 0.92f
        for (i in 75..90) wave[i] = 0.85f
        val hits = SoundbiteFinder.findHighlights(
            waveform = wave,
            durationMs = 180_000L,
            clipSeconds = 30,
            lyricsText = "[00:40.00]Golden chorus hook",
            maxResults = 3
        )
        assertTrue(hits.isNotEmpty())
        assertEquals(1, hits.first().rank)
        assertTrue(hits.all { it.endMs - it.startMs == 30_000L })
    }

    @Test
    fun loudnessHeatStripMath_classifiesZonesAndClipCount() {
        val zones = LoudnessHeatStripMath.buildZones(listOf(0.1f, 0.4f, 0.8f, 0.96f), buckets = 12)
        assertEquals(12, zones.size)
        assertTrue(LoudnessHeatStripMath.clipCount(zones) >= 1)
        assertEquals(HeatStripZone.QUIET, LoudnessHeatStripMath.classifyAmplitude(0.1f))
        assertEquals(HeatStripZone.OPTIMAL, LoudnessHeatStripMath.classifyAmplitude(0.5f))
        assertEquals(HeatStripZone.HOT, LoudnessHeatStripMath.classifyAmplitude(0.8f))
        assertEquals(HeatStripZone.CLIP_RISK, LoudnessHeatStripMath.classifyAmplitude(0.95f))
    }

    @Test
    fun chromaticNoteMath_andProceduralSynthBuffers() {
        assertEquals(440.0, ChromaticNoteMath.frequencyHz(9, 4, 440f), 0.01)
        assertEquals(432.0, ChromaticNoteMath.frequencyHz(9, 4, 432f), 0.01)
        assertEquals("440.0 Hz", ChromaticNoteMath.formatHz(440.0))

        val silentBuf = ShortArray(256)
        ProceduralSynthMath.fillAmbientBuffer(silentBuf, AmbientSoundscape.OFF, 0.5f, FloatArray(2))
        assertTrue(silentBuf.all { it.toInt() == 0 })

        val rainBuf = ShortArray(512)
        ProceduralSynthMath.fillAmbientBuffer(rainBuf, AmbientSoundscape.RAIN, 0.6f, FloatArray(2))
        assertTrue(rainBuf.any { abs(it.toInt()) > 0 })

        val sineBuf = ShortArray(512)
        ProceduralSynthMath.fillSineToneBuffer(sineBuf, 440.0, 44_100, DoubleArray(1))
        assertTrue(sineBuf.any { abs(it.toInt()) > 1000 })
    }

    @Test
    fun pinnedToolsCodec_healthBadge_andBatchRenameTransform() {
        val encoded = PinnedToolsCodec.encode(
            listOf(PinnedToolKey.MIXER, PinnedToolKey.TUNER, PinnedToolKey.DUCK, PinnedToolKey.RECORD)
        )
        val decoded = PinnedToolsCodec.decode(encoded)
        assertEquals(3, decoded.size)
        assertEquals(PinnedToolKey.MIXER, decoded.first())

        val dupA = sampleTrack(id = 1L, title = "Same Track", durationMs = 60_000L, sizeBytes = 4_000_000L)
        val dupB = sampleTrack(id = 2L, title = "same track", durationMs = 60_400L, sizeBytes = 2_000_000L)
        val summary = LibraryHealthBadgeMath.summarize(listOf(dupA, dupB))
        assertEquals(1, summary.duplicateGroups)
        assertEquals(2_000_000L, summary.estimatedReclaimableBytes)
        assertTrue(summary.needsAttention)

        assertFalse(LibraryHealthBadgeMath.summarize(listOf(dupA)).needsAttention)
        assertEquals("Morning Coffee", BatchRenameTransform.stripBrackets("Morning Coffee [Live] (copy)"))
        assertEquals("01 - Morning Coffee", BatchRenameTransform.applyPrefixNumber(0, "Morning Coffee", 12))

        val actions = SpotlightIndex.defaultActions(simpleMode = false, isGridView = false)
        assertTrue(actions.any { it.actionKey == SpotlightIndex.ACTION_OPEN_SOUNDSCAPE })
        assertTrue(actions.any { it.actionKey == SpotlightIndex.ACTION_OPEN_TONE_TUNER })
        assertTrue(actions.any { it.actionKey == SpotlightIndex.ACTION_OPEN_CROSSFADE_DECK })
    }

    @Test
    fun soundbiteFinderAndHeatStrip_renderAndAudition() {
        var auditionedRange: Pair<Long, Long>? = null
        val track = sampleTrack()

        composeRule.setContent {
            StudioTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    LoudnessHeatStripBar(waveform = listOf(0.2f, 0.5f, 0.85f, 0.96f))
                    SoundbiteFinderCard(
                        waveform = List(60) { 0.45f },
                        durationMs = track.durationMs,
                        lyricsText = track.lyricsText,
                        transcriptText = "",
                        onAuditionRange = { s, e -> auditionedRange = s to e },
                        onOpenAudiogram = { _, _ -> }
                    )
                }
            }
        }
        composeRule.onNodeWithTag("loudness_heat_strip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("soundbite_dur_15s").performScrollTo().performClick()
        composeRule.onNodeWithTag("soundbite_audition_1").performScrollTo().performClick()
        assertTrue(auditionedRange != null)
        assertEquals(15_000L, (auditionedRange!!.second - auditionedRange!!.first))
    }

    @Test
    fun ambientSoundscapeSheet_selectsRain() {
        var selectedSoundscape: AmbientSoundscape? = null
        composeRule.setContent {
            StudioTheme {
                AmbientSoundscapeSheet(
                    selectedSoundscape = AmbientSoundscape.OFF,
                    mixLevel = 0.4f,
                    sleepTimerRemainingSeconds = 120L,
                    onSelectSoundscape = { selectedSoundscape = it },
                    onMixLevelChange = {},
                    onOpenSleepTimer = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("ambient_option_rain").performScrollTo().performClick()
        assertEquals(AmbientSoundscape.RAIN, selectedSoundscape)
    }

    @Test
    fun referenceToneSheet_rendersAndSelectsNote() {
        composeRule.setContent {
            StudioTheme {
                ReferenceToneSheet(onDismiss = {})
            }
        }
        composeRule.onNodeWithTag("tuner_note_C").performScrollTo().performClick()
        composeRule.onNodeWithTag("tuner_play_toggle").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun liveCrossfadeDeckSheet_swapsAndSwitchesCurve() {
        val a = sampleTrack(id = 1L, title = "Track Alpha")
        val b = sampleTrack(id = 2L, title = "Track Beta")
        composeRule.setContent {
            StudioTheme {
                LiveCrossfadeDeckSheet(
                    records = listOf(a, b),
                    initialTrackA = a,
                    initialTrackB = b,
                    onPlayTrack = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("crossfade_swap_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("crossfade_curve_linear").performScrollTo().performClick()
    }

    @Test
    fun quoteCardExportSheet_rendersAndSwitchesThemeAndAspect() {
        val a = sampleTrack(id = 1L, title = "Track Alpha")
        composeRule.setContent {
            StudioTheme {
                QuoteCardExportSheet(
                    record = a,
                    onExportedAndShare = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("quote_card_preview").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quote_theme_editorial_paper").performScrollTo().performClick()
        composeRule.onNodeWithTag("quote_aspect_story_9_16").performScrollTo().performClick()
    }

    @Test
    fun quickPinsEditorSheet_togglesResetsAndSaves() {
        var savedPins: List<PinnedToolKey>? = null
        composeRule.setContent {
            StudioTheme {
                QuickPinsEditorSheet(
                    currentPins = listOf(PinnedToolKey.RECORD),
                    onSavePins = { savedPins = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("pin_option_mixer").performScrollTo().performClick()
        composeRule.onNodeWithTag("quick_pins_reset_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("quick_pins_save_btn").performScrollTo().performClick()
        assertEquals(PinnedToolsCodec.DEFAULT_PINS, savedPins)
    }

    @Test
    fun settingsQuickPinsCard_triggersCustomizeCallback() {
        var clicked = false
        composeRule.setContent {
            StudioTheme {
                SettingsQuickPinsCard(
                    pinnedTools = listOf(PinnedToolKey.RECORD, PinnedToolKey.MIXER),
                    onCustomizeClick = { clicked = true }
                )
            }
        }
        composeRule.onNodeWithTag("settings_customize_pins_btn").performClick()
        assertTrue(clicked)
    }

    @Test
    fun audiogramExportSheet_displaysHighlightRangeBadge() {
        val track = sampleTrack()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            StudioTheme {
                AudiogramExportSheet(
                    record = track,
                    progress = null,
                    exportedFile = null,
                    highlightRangeMs = 15_000L to 45_000L,
                    onGenerate = { _, _, _ -> },
                    onSaveToMovies = {},
                    onShareVideo = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("audiogram_selected_range_badge").assertIsDisplayed()
    }
}
