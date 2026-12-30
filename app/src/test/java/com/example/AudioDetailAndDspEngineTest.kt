package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.example.ai.AiTrackInsights
import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.dsp.ChapterMarker
import com.example.dsp.LoudnessNormalizer
import com.example.dsp.PcmDspProcessor
import com.example.ui.library.AudioDetailScreen
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class AudioDetailAndDspEngineTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleRecord(): AudioEntity = AudioEntity(
        id = 10L,
        title = "Studio Mixdown",
        artist = "Producer",
        album = "Masters",
        genre = "Electronic",
        originalFileName = "mix.mp4",
        outputFileName = "Studio_Mixdown.m4a",
        filePath = "/tmp/nonexistent_sample.m4a",
        uriString = "file:///tmp/nonexistent_sample.m4a",
        format = "m4a",
        bitrateKbps = 192,
        sampleRateHz = 44100,
        channels = 2,
        durationMs = 120_000L,
        fileSizeBytes = 2_048_000L,
        waveformPoints = "0.2,0.7,0.4,0.9,0.5",
        transcriptText = "1\n00:00:01,000 --> 00:00:04,000\nOpening line.",
        lyricsText = "[00:01.00] Opening line",
        aiSummary = "An energetic studio session.",
        smartTags = "synth, master"
    )

    @Test
    fun audioDetailScreen_navigatesAllFourTabsAndDispatchesPrimaryActions() {
        var playToggled = false
        var bookmarkPinned = false
        var splitMarkersAdded = 0
        var aiInsightsApplied = false
        var savedTagsTitle: String? = null
        var compressorToggled = false
        var audiogramTriggered = false

        val record = sampleRecord()
        val insights = AiTrackInsights(
            summary = "Concise AI overview.",
            suggestedTitle = "Studio Mixdown (AI)",
            suggestedArtist = "Producer",
            suggestedGenre = "Electronic",
            smartTags = listOf("synth", "clean"),
            chapters = listOf(
                ChapterMarker(index = 1, startMs = 0L, endMs = 60_000L, title = "Part 1"),
                ChapterMarker(index = 2, startMs = 60_000L, endMs = 120_000L, title = "Part 2")
            )
        )

        composeTestRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT, reduceMotion = true) {
                AudioDetailScreen(
                    record = record,
                    isPlaying = false,
                    isBusy = false,
                    playbackProgress = 0.25f,
                    currentPositionMs = 30_000L,
                    playbackSpeed = 1.0f,
                    bottomClearance = 0.dp,
                    onTogglePlay = { playToggled = true },
                    onSeek = {},
                    onSkip = {},
                    onSpeedChange = {},
                    onToggleFavorite = {},
                    onTrimAndSave = { _, _ -> },
                    onUpdateTranscript = {},
                    onUpdateLyrics = {},
                    onUpdateMetadata = { title, _, _, _, _ -> savedTagsTitle = title },
                    onOpenEqualizer = {},
                    onOpenSleepTimer = {},
                    onSetRingtone = {},
                    onTranscodeFormat = {},
                    onShareZipBundle = {},
                    onStartWifiShare = {},
                    onExportToMusic = {},
                    onShare = {},
                    onBack = {},
                    bookmarks = listOf(
                        BookmarkEntity(id = 1L, recordId = 10L, positionMs = 15_000L, label = "Drop")
                    ),
                    onAddBookmark = { bookmarkPinned = true },
                    onAddSplitMarker = { splitMarkersAdded++ },
                    aiInsights = insights,
                    onApplyAiInsights = { aiInsightsApplied = true },
                    onMasteringCompressChange = { compressorToggled = true },
                    onExportAudiogram = { audiogramTriggered = true }
                )
            }
        }

        // Player Tab
        composeTestRule.onNodeWithTag("player_play_pause", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("add_bookmark_button", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        assertTrue(playToggled)
        assertTrue(bookmarkPinned)
        composeTestRule.onNodeWithTag("detail_content_list").performTouchInput {
            swipeUp(startY = centerY + 120f, endY = centerY - 120f)
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bookmark_chip_1", useUnmergedTree = true)
            .assertIsDisplayed()

        // Trim & Chapters Tab
        composeTestRule.onNodeWithTag("detail_tab_trim", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_split_marker_button", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        assertEquals(1, splitMarkersAdded)

        // Lyrics & Text + AI Tab
        composeTestRule.onNodeWithTag("detail_tab_text", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_transcribe_srt_button", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("apply_ai_insights_button", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        assertTrue(aiInsightsApplied)

        // Export & Tags Tab
        composeTestRule.onNodeWithTag("detail_tab_info", useUnmergedTree = true).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tag_title_input", useUnmergedTree = true)
            .performScrollTo()
            .performTextReplacement("Updated Master")
        composeTestRule.onNodeWithTag("save_tags_button", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        assertEquals("Updated Master", savedTagsTitle)

        composeTestRule.onNodeWithTag("detail_compressor_switch", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        assertTrue(compressorToggled)

        composeTestRule.onNodeWithTag("export_audiogram_button", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        assertTrue(audiogramTriggered)
    }

    @Test
    fun pcmDspProcessor_handlesEqCompressorVocalRemoverAndMixChannels() {
        // Stereo identical center signal (1 kHz) should be strongly attenuated above 180 Hz bass crossover,
        // while hard-panned/out-of-phase stereo sides remain preserved
        val sampleCount = 400
        val stereoCenter = ByteArray(sampleCount * 4)
        val stereoSide = ByteArray(sampleCount * 4)
        val centerBuf = ByteBuffer.wrap(stereoCenter).order(ByteOrder.LITTLE_ENDIAN)
        val sideBuf = ByteBuffer.wrap(stereoSide).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            val sample = (12_000 * kotlin.math.sin(2.0 * Math.PI * 1000.0 * i / 44100.0)).toInt().toShort()
            centerBuf.putShort(sample)
            centerBuf.putShort(sample)
            sideBuf.putShort(sample)
            sideBuf.putShort((-sample.toInt()).toShort())
        }

        val vocalRemoved = PcmDspProcessor.applyStereoVocalRemover(
            pcmBytes = stereoCenter.copyOf(),
            sampleRate = 44100,
            channels = 2,
            state = PcmDspProcessor.VocalRemoverState()
        )
        val removedShorts = ShortArray(sampleCount * 2)
        ByteBuffer.wrap(vocalRemoved).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(removedShorts)
        val centerResidual = removedShorts.maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("Center vocal cancellation residual ($centerResidual) should attenuate >=65% of 12000 peak", centerResidual < 4200)

        val sidePreserved = PcmDspProcessor.applyStereoVocalRemover(
            pcmBytes = stereoSide.copyOf(),
            sampleRate = 44100,
            channels = 2,
            state = PcmDspProcessor.VocalRemoverState()
        )
        val sideShorts = ShortArray(sampleCount * 2)
        ByteBuffer.wrap(sidePreserved).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(sideShorts)
        val sidePeak = sideShorts.maxOf { kotlin.math.abs(it.toInt()) }
        assertTrue("Stereo side signal ($sidePeak) should stay preserved", sidePeak > 11_000)

        // Stereo mixdown to mono preserves average
        val mixedMono = LoudnessNormalizer.mixChannels(stereoCenter, inputChannels = 2, targetChannels = 1)
        assertEquals(sampleCount * 2, mixedMono.size)

        // Biquad EQ + dynamic compressor produce bounded non-zero output
        val eq = PcmDspProcessor.BiquadEqFilterChain(
            sampleRate = 44100,
            bandLevelsDb = listOf(4, 2, 0, 3, -2),
            bassBoostStrength = 500,
            vocalEnhancer = true
        )
        assertTrue(eq.isActive)
        val eqOut = eq.processInPlace(stereoCenter.copyOf(), channels = 2)
        val compressed = PcmDspProcessor.applyDynamicCompressor(
            pcmBytes = eqOut,
            sampleRate = 44100,
            channels = 2,
            state = PcmDspProcessor.SoftKneeCompressorState()
        )
        assertEquals(stereoCenter.size, compressed.size)
        assertFalse(compressed.all { it == 0.toByte() })
    }
}
