package com.example

import com.example.cloud.CloudBookmark
import com.example.cloud.CloudPlaylist
import com.example.cloud.CloudTrack
import com.example.cloud.CloudUserProfile
import com.example.cloud.sanitizeFirestoreId
import com.example.data.AudioEntity
import com.example.data.PlaylistEntity
import com.example.data.PlaylistWithTracks
import com.example.dsp.VoiceoverDuckingSpec
import com.example.export.AudiogramAspect
import com.example.ui.theme.StudioAccentPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhaseThreeUpgradeUnitTest {

    @Test
    fun sanitizeFirestoreId_normalizesInvalidCharsAndCapsLength() {
        assertEquals("item_default", sanitizeFirestoreId(""))
        assertEquals("trk_123_abc-def", sanitizeFirestoreId("trk/123.abc-def"))
        val oversized = "a".repeat(200)
        assertEquals(128, sanitizeFirestoreId(oversized).length)
    }

    @Test
    fun cloudModels_matchFirestoreRulesKeysAndBounds() {
        val uid = "user_abc_123"
        val profile = CloudUserProfile(
            displayName = "   ",
            accentTheme = "CRIMSON",
            dynamicArtworkTint = false,
            defaultFormat = "MP3",
            defaultPreset = "PODCAST"
        )
        val profileCreate = profile.toCreateMap(uid)
        assertEquals(
            setOf(
                "userId", "displayName", "accentTheme", "dynamicArtworkTint",
                "defaultFormat", "defaultPreset", "createdAt", "updatedAt"
            ),
            profileCreate.keys
        )
        assertEquals("Studio Creator", profileCreate["displayName"])
        assertEquals(
            setOf("displayName", "accentTheme", "dynamicArtworkTint", "defaultFormat", "defaultPreset", "updatedAt"),
            profile.toUpdateMap().keys
        )

        val track = CloudTrack(
            title = "x".repeat(300),
            bitrateKbps = 99999L,
            sampleRateHz = 999999L,
            channels = 32L,
            durationMs = -50L,
            smartTags = (1..20).map { "tag$it" }
        )
        val trackCreate = track.toCreateMap(uid)
        assertEquals(160, (trackCreate["title"] as String).length)
        assertEquals(10000L, trackCreate["bitrateKbps"])
        assertEquals(384000L, trackCreate["sampleRateHz"])
        assertEquals(16L, trackCreate["channels"])
        assertEquals(0L, trackCreate["durationMs"])
        assertEquals(12, (trackCreate["smartTags"] as List<*>).size)
        assertTrue(track.toUpdateMap().containsKey("updatedAt"))
        assertTrue(!track.toUpdateMap().containsKey("userId"))

        val playlist = CloudPlaylist(
            name = "My Mix",
            trackSyncIds = listOf("trk/1", "trk/1", "trk 2")
        )
        val playlistCreate = playlist.toCreateMap(uid)
        assertEquals(
            setOf("userId", "name", "description", "accentHex", "trackSyncIds", "createdAt", "updatedAt"),
            playlistCreate.keys
        )
        assertEquals(listOf("trk_1", "trk_2"), playlistCreate["trackSyncIds"])

        val bookmark = CloudBookmark(
            trackSyncId = "trk/99",
            positionMs = -10L,
            label = "Hook"
        )
        val bmCreate = bookmark.toCreateMap(uid)
        assertEquals("trk_99", bmCreate["trackSyncId"])
        assertEquals(0L, bmCreate["positionMs"])
    }

    @Test
    fun entities_parseSmartTagsEffectiveSyncIdsAndPlaylistDuration() {
        val trackA = AudioEntity(
            id = 7L,
            title = "Track A",
            originalFileName = "a.mp4",
            outputFileName = "a.m4a",
            filePath = "/tmp/a.m4a",
            uriString = "file:///tmp/a.m4a",
            format = "m4a",
            bitrateKbps = 192,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 45_000L,
            fileSizeBytes = 1024L,
            timestamp = 1000L,
            smartTags = "podcast, speech, Podcast, tech "
        )
        assertEquals(listOf("podcast", "speech", "Podcast", "tech"), trackA.smartTagList)
        assertEquals("trk_7_1000", trackA.effectiveSyncId())

        val trackB = trackA.copy(id = 8L, durationMs = 55_000L, syncId = "custom_sync_id")
        assertEquals("custom_sync_id", trackB.effectiveSyncId())

        val playlist = PlaylistWithTracks(
            playlist = PlaylistEntity(id = 3L, name = "Focus", createdAtMs = 5000L),
            tracks = listOf(trackA, trackB)
        )
        assertEquals("pl_3_5000", playlist.playlist.effectiveSyncId())
        assertEquals(100_000L, playlist.totalDurationMs)
    }

    @Test
    fun themePalettesAndAudiogramAspects_haveValidConfigurations() {
        assertEquals(5, StudioAccentPalette.entries.size)
        for (palette in StudioAccentPalette.entries) {
            assertNotEquals(palette.resolveColor(false), palette.resolveColor(true))
        }
        assertEquals(720, AudiogramAspect.SQUARE_1_1.width)
        assertEquals(720, AudiogramAspect.SQUARE_1_1.height)
        assertEquals(720, AudiogramAspect.PORTRAIT_9_16.width)
        assertEquals(1280, AudiogramAspect.PORTRAIT_9_16.height)
        assertEquals(1280, AudiogramAspect.LANDSCAPE_16_9.width)
        assertEquals(720, AudiogramAspect.LANDSCAPE_16_9.height)

        val spec = VoiceoverDuckingSpec(
            voiceoverFile = File("voice.wav"),
            musicBedFile = File("bed.wav"),
            outFile = File("out.m4a")
        )
        assertTrue(spec.duckDepthDb < 0f)
        assertTrue(spec.loopBedToMatchVoice)
    }
}
