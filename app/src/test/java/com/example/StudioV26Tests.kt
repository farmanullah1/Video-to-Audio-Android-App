package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.AudioEntity
import com.example.domain.QuickMasterPreset
import com.example.domain.RingtoneClipMath
import com.example.domain.StudioCustomizationConfig
import com.example.domain.WorkspaceProfile
import com.example.ui.library.QuickMasterRingtoneCard
import com.example.ui.settings.SettingsVisualThemeGalleryCard
import com.example.ui.theme.StudioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StudioV26Tests {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun quickMasterPresetsProduceExpectedEffects() {
        val podcastFx = QuickMasterPreset.CLEAN_PODCAST.toEffects()
        assertTrue(podcastFx.normalizeLoudness)
        assertTrue(podcastFx.noiseReduction)
        assertTrue(podcastFx.trimSilence)
        assertTrue(podcastFx.vocalEnhancer)
        assertTrue(podcastFx.compressDynamics)
        assertEquals(1, QuickMasterPreset.CLEAN_PODCAST.channelsOverride)

        val musicFx = QuickMasterPreset.PUNCHY_MUSIC.toEffects()
        assertTrue(musicFx.bassBoostStrength > 0)
        assertEquals(-14.0, musicFx.targetLufs, 0.01)

        val ringFx = QuickMasterPreset.RINGTONE_READY.toEffects(fadeInMs = 600L, fadeOutMs = 1200L)
        assertEquals(600L, ringFx.fadeInMs)
        assertEquals(1200L, ringFx.fadeOutMs)
        assertEquals(-13.0, ringFx.targetLufs, 0.01)
    }

    @Test
    fun ringtoneClipMathClampsSafely() {
        // Normal range
        assertEquals(10_000L to 40_000L, RingtoneClipMath.clampRange(10_000L, 30, 120_000L))
        // Start near end pulls back safely
        assertEquals(90_000L to 120_000L, RingtoneClipMath.clampRange(115_000L, 30, 120_000L))
        // Negative start clamps to zero
        assertEquals(0L to 15_000L, RingtoneClipMath.clampRange(-5_000L, 15, 60_000L))
        // Clip longer than short track uses full track
        assertEquals(0L to 8_000L, RingtoneClipMath.clampRange(4_000L, 30, 8_000L))
        // Formatting
        assertEquals("0:05", RingtoneClipMath.formatMs(5_000L))
        assertEquals("2:05", RingtoneClipMath.formatMs(125_000L))
    }

    @Test
    fun visualThemeGalleryAndQuickMasterRingtoneCallbacksWork() {
        var appliedProfile: WorkspaceProfile? = null
        var toggledPro = false
        var masteredPreset: QuickMasterPreset? = null
        var ringtoneCall: Triple<Long, Long, Boolean>? = null

        val record = AudioEntity(
            id = 42L,
            title = "Studio Take",
            artist = "Creator",
            album = "Demos",
            genre = "Podcast",
            year = "2026",
            albumArtUri = null,
            originalFileName = "take.mp4",
            outputFileName = "take.m4a",
            filePath = "/tmp/take.m4a",
            uriString = "file:///tmp/take.m4a",
            format = "m4a",
            bitrateKbps = 192,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 90_000L,
            fileSizeBytes = 1024L,
            waveformPoints = "0.2,0.5,0.8,0.4"
        )

        composeRule.setContent {
            StudioTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    SettingsVisualThemeGalleryCard(
                        config = StudioCustomizationConfig(),
                        customProfiles = emptyList(),
                        proControlsExpanded = false,
                        onApplyProfile = { appliedProfile = it },
                        onToggleProControls = { toggledPro = true }
                    )
                    QuickMasterRingtoneCard(
                        record = record,
                        currentPositionMs = 20_000L,
                        isBusy = false,
                        onRunQuickMaster = { masteredPreset = it },
                        onCreateRingtoneClip = { startMs, endMs, _, setRing ->
                            ringtoneCall = Triple(startMs, endMs, setRing)
                        }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("settings_toggle_pro_controls_btn").performScrollTo().performClick()
        assertTrue(toggledPro)

        composeRule.onNodeWithTag("theme_gallery_card_builtin_oled_producer").performScrollTo().performClick()
        assertNotNull(appliedProfile)
        assertEquals("builtin_oled_producer", appliedProfile?.id)

        composeRule.onNodeWithTag("quick_master_preset_punchy_music").performScrollTo().performClick()
        composeRule.onNodeWithTag("run_quick_master_btn").performScrollTo().performClick()
        assertEquals(QuickMasterPreset.PUNCHY_MUSIC, masteredPreset)

        composeRule.onNodeWithTag("toggle_ringtone_maker_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("ringtone_len_15s").performScrollTo().performClick()
        composeRule.onNodeWithTag("ringtone_use_playhead_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("ringtone_create_set_btn").performScrollTo().performClick()
        assertEquals(Triple(20_000L, 35_000L, true), ringtoneCall)
    }
}
