package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.domain.AudiogramChapterTimeline
import com.example.domain.BpmStability
import com.example.domain.CreatorInsightsAggregator
import com.example.domain.ExportHistoryCodec
import com.example.domain.ExportHistoryEntry
import com.example.domain.ExportHistoryKind
import com.example.domain.GainEnvelopePreset
import com.example.domain.GainEnvelopePresets
import com.example.domain.MonoSafetyState
import com.example.domain.PhraseLoopCodec
import com.example.domain.PhraseLoopStateMachine
import com.example.domain.SavedPhraseLoop
import com.example.domain.ScrubberPreviewHelper
import com.example.domain.StereoScopeMath
import com.example.domain.TapBpmEstimator
import com.example.domain.ZenDeckStyle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.performScrollTo
import com.example.ui.library.InteractiveGainEnvelopeCard
import com.example.ui.library.PracticeLoopAndBpmCard
import com.example.ui.library.StereoGoniometerPanel
import com.example.ui.library.ZenTurntablePlayerOverlay
import com.example.ui.settings.CreatorInsightsCard
import com.example.ui.settings.ExportHistoryCard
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
class StudioV22Tests {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleTrack(
        id: Long = 1L,
        title: String = "Late Night Tape",
        format: String = "m4a",
        sizeBytes: Long = 2_000_000L,
        timestampMs: Long = System.currentTimeMillis()
    ) = AudioEntity(
        id = id,
        title = title,
        artist = "Maya",
        album = "Sessions",
        genre = "Jazz",
        originalFileName = "tape_$id.mp4",
        outputFileName = "tape_$id.$format",
        filePath = "/tmp/tape_$id.$format",
        uriString = "file:///tmp/tape_$id.$format",
        format = format,
        bitrateKbps = 192,
        sampleRateHz = 48_000,
        channels = 2,
        durationMs = 120_000L,
        fileSizeBytes = sizeBytes,
        lyricsText = "[00:00.00]Opening verse\n[00:15.00]Golden chorus hook",
        timestamp = timestampMs
    )

    @Test
    fun phraseLoopCodec_andStateMachine_rampTempoAndPause() {
        val loop = SavedPhraseLoop(
            id = "lp_1",
            recordId = 10L,
            label = "Chorus",
            startMs = 10_000L,
            endMs = 18_000L,
            shadowPauseSec = 2.0f,
            rampTempo = true,
            startSpeed = 0.75f,
            targetSpeed = 1.0f
        )
        val decoded = PhraseLoopCodec.decode(PhraseLoopCodec.encode(listOf(loop)))
        assertEquals(1, decoded.size)
        assertEquals("Chorus", decoded[0].label)
        assertEquals(2000L, PhraseLoopStateMachine.shadowPauseDurationMs(decoded[0]))
        assertEquals(0.75f, PhraseLoopStateMachine.speedForCycle(loop, 0), 0.01f)
        assertEquals(1.0f, PhraseLoopStateMachine.speedForCycle(loop, 4), 0.01f)
        assertTrue(PhraseLoopStateMachine.shouldTriggerLoopEnd(17_950L, loop))
    }

    @Test
    fun tapBpmEstimator_computesTightMedianAndResetsAfterPause() {
        val base = 100_000L
        var taps = emptyList<Long>()
        // 120 BPM = 500ms intervals
        for (i in 0..4) {
            taps = TapBpmEstimator.registerTap(taps, base + i * 500L)
        }
        val snap = TapBpmEstimator.analyze(taps)
        assertEquals(120, snap.bpm)
        assertEquals(BpmStability.TIGHT, snap.stability)

        val reset = TapBpmEstimator.registerTap(taps, base + 10_000L)
        assertEquals(1, reset.size)
    }

    @Test
    fun stereoScopeMath_andGainPresets_returnValidRanges() {
        assertEquals(MonoSafetyState.SAFE, StereoScopeMath.classifyMonoSafety(0.8f))
        assertEquals(MonoSafetyState.WIDE, StereoScopeMath.classifyMonoSafety(0.2f))
        assertEquals(MonoSafetyState.PHASE_RISK, StereoScopeMath.classifyMonoSafety(-0.3f))

        val pts = StereoScopeMath.projectPoints(listOf(0.2f, 0.7f, 0.5f), balance = 0.1f, phaseCorrelation = 0.6f, maxPoints = 48)
        assertEquals(48, pts.size)
        assertTrue(pts.all { it.x in -1f..1f && it.y in -1f..1f })

        val dip = GainEnvelopePresets.build(GainEnvelopePreset.SMOOTH_DIP, 60_000L)
        assertTrue(dip.hasActiveEnvelope)
        assertTrue(dip.keyframes.any { it.clampedDb <= -10f })
    }

    @Test
    fun exportHistory_creatorInsights_chaptersAndScrubberSnippet() {
        var entries = emptyList<ExportHistoryEntry>()
        for (i in 1..60) {
            entries = ExportHistoryCodec.prepend(
                entries,
                ExportHistoryEntry("ex_$i", i.toLong(), "Track $i", ExportHistoryKind.AUDIO, "M4A", 1_000_000L, 1_700_000_000_000L + i)
            )
        }
        val roundTripped = ExportHistoryCodec.decode(ExportHistoryCodec.encode(entries))
        assertEquals(ExportHistoryCodec.MAX_ENTRIES, roundTripped.size)
        assertEquals("ex_60", roundTripped.first().id)

        val now = System.currentTimeMillis()
        val insights = CreatorInsightsAggregator.compute(
            listOf(sampleTrack(1, format = "m4a", timestampMs = now), sampleTrack(2, format = "wav", timestampMs = now - 86_400_000L)),
            nowMs = now
        )
        assertEquals(2, insights.totalTracks)
        assertEquals(4L, insights.totalMinutes)
        assertTrue(insights.estimatedBytesSaved > 0L)

        val markers = AudiogramChapterTimeline.buildFromBookmarks(
            listOf(
                BookmarkEntity(id = 1L, recordId = 1L, positionMs = 0L, label = "Intro"),
                BookmarkEntity(id = 2L, recordId = 1L, positionMs = 30_000L, label = "Solo")
            )
        )
        val ch = AudiogramChapterTimeline.resolveAt(markers, 35_000L)
        assertEquals("Solo", ch?.activeTitle)
        assertEquals(2, ch?.chapterIndex)

        val snippet = ScrubberPreviewHelper.snippetAt(18_000L, "[00:00.00]Start\n[00:15.00]Chorus line", "")
        assertEquals("Chorus line", snippet)
    }

    @Test
    fun zenDeckSwitcher_switchesToCassetteDeckAndPersistsCallback() {
        var chosenDeck: ZenDeckStyle? = null
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            StudioTheme {
                ZenTurntablePlayerOverlay(
                    record = sampleTrack(),
                    isPlaying = false,
                    playbackProgress = 0.4f,
                    currentPositionMs = 20_000L,
                    spectrumBands = listOf(0.5f, 0.4f, 0.3f, 0.2f),
                    bookmarks = emptyList(),
                    canSkipPrevious = true,
                    canSkipNext = true,
                    onTogglePlay = {},
                    onSeek = {},
                    onSkip = {},
                    onSkipPrevious = {},
                    onSkipNext = {},
                    onSelectDeckStyle = { chosenDeck = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithTag("zen_deck_cassette").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        assertEquals(ZenDeckStyle.CASSETTE, chosenDeck)
        composeRule.onNodeWithTag("zen_cassette_deck").assertIsDisplayed()
    }

    @Test
    fun practiceLoopCard_envelopeGoniometer_andInsightsHistoryRender() {
        var savedLoop: SavedPhraseLoop? = null
        var sharedEntry: ExportHistoryEntry? = null
        val sampleEntry = ExportHistoryEntry("e1", 1L, "Podcast Cut", ExportHistoryKind.AUDIOGRAM, "MP4", 4_200_000L, System.currentTimeMillis())
        composeRule.setContent {
            StudioTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    PracticeLoopAndBpmCard(
                        recordId = 1L,
                        durationMs = 120_000L,
                        currentPositionMs = 5_000L,
                        isPlaying = false,
                        abLoopStartMs = 4_000L,
                        abLoopEndMs = 12_000L,
                        savedLoops = emptyList(),
                        onSaveLoop = { savedLoop = it },
                        onDeleteLoop = {},
                        onApplyLoop = { _, _, _ -> },
                        onClearLoop = {},
                        onPausePlayback = {},
                        onResumePlayback = {}
                    )
                    InteractiveGainEnvelopeCard(
                        waveform = listOf(0.3f, 0.6f, 0.4f, 0.8f),
                        durationMs = 60_000L,
                        envelope = GainEnvelopePresets.build(GainEnvelopePreset.PODCAST_INTRO, 60_000L),
                        onEnvelopeChange = {}
                    )
                    StereoGoniometerPanel(
                        waveform = listOf(0.2f, 0.5f, 0.8f),
                        balance = 0.05f,
                        phaseCorrelation = 0.72f
                    )
                    CreatorInsightsCard(records = listOf(sampleTrack()))
                    ExportHistoryCard(
                        entries = listOf(sampleEntry),
                        onReShare = { sharedEntry = it },
                        onClearHistory = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("practice_save_loop_btn").performScrollTo().performClick()
        assertNotNull(savedLoop)
        composeRule.onNodeWithTag("practice_tap_bpm_pad").performScrollTo().performClick()
        composeRule.onNodeWithTag("stereo_mono_safety_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("creator_insights_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("export_history_share_e1").performScrollTo().performClick()
        assertEquals("e1", sharedEntry?.id)
    }
}
