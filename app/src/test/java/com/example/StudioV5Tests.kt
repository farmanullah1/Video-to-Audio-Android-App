package com.example

import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.domain.AccentColorUtils
import com.example.domain.AudiogramBrandTemplate
import com.example.domain.AudiogramTemplateCodec
import com.example.domain.CustomEqPreset
import com.example.domain.CustomEqPresetCodec
import com.example.domain.ExportFolderSanitizer
import com.example.domain.PeakHoldTracker
import com.example.domain.TrackCardBadge
import com.example.dsp.ChapterMarker
import com.example.dsp.EqFilterType
import com.example.dsp.EqualizerState
import com.example.export.AudiogramAspect
import com.example.export.AudiogramBackgroundMode
import com.example.export.AudiogramFontStyle
import com.example.export.AudiogramStyleConfig
import com.example.export.AudiogramTheme
import com.example.text.ShowNotesBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudioV5Tests {

    @Test
    fun accentColorUtils_parseFormatAndContrast() {
        assertEquals(0xFFFF5500L, AccentColorUtils.parseHexColor("#ff5500"))
        assertEquals(0xFF00A8E8L, AccentColorUtils.parseHexColor("00a8e8"))
        assertNull(AccentColorUtils.parseHexColor("#12345"))
        assertNull(AccentColorUtils.parseHexColor("GGGGGG"))
        assertEquals("#00A8E8", AccentColorUtils.formatHexColor(0xFF00A8E8L))

        assertTrue(AccentColorUtils.relativeLuminance(0xFFFFFFFFL) > 0.99)
        assertTrue(AccentColorUtils.relativeLuminance(0xFF000000L) < 0.01)

        // Bright yellow accent picks dark ink; deep indigo picks white ink
        assertEquals(0xFF0B0B0FL, AccentColorUtils.computeOnAccentArgb(0xFFFFEB3BL))
        assertEquals(0xFFFFFFFFL, AccentColorUtils.computeOnAccentArgb(0xFF1E1B4BL))

        val original = 0xFF2E86ABL
        val (h, s, l) = AccentColorUtils.argbToHsl(original)
        val roundTripped = AccentColorUtils.hslToArgb(h, s, l)
        assertEquals(AccentColorUtils.formatHexColor(original), AccentColorUtils.formatHexColor(roundTripped))
    }

    @Test
    fun exportFolderSanitizer_preventsTraversalAndResolvesTokens() {
        val cleaned = ExportFolderSanitizer.sanitizeTemplate("..\\../My*Folder/{{artist}}/{{album}}/extra/deep")
        assertFalse(cleaned.contains(".."))
        assertFalse(cleaned.contains("\\"))
        assertFalse(cleaned.contains("*"))
        assertTrue(cleaned.split("/").size <= 3)

        val resolved = ExportFolderSanitizer.resolveRelativeSubfolder(
            baseDirectory = "Music",
            template = "Studio/{{artist}}/{{format}}",
            artist = "Unknown Artist",
            format = "m4a"
        )
        assertEquals("Music/Studio/M4A", resolved)

        val withArtist = ExportFolderSanitizer.resolveRelativeSubfolder(
            baseDirectory = "Music",
            template = "{{artist}}/{{genre}}",
            artist = "Aura",
            genre = "Lo-Fi",
            format = "mp3"
        )
        assertEquals("Music/Aura/Lo-Fi", withArtist)

        val emptyFallback = ExportFolderSanitizer.resolveRelativeSubfolder(
            baseDirectory = "Movies",
            template = "../../   ",
            fallbackFolder = "VideoToAudio"
        )
        assertEquals("Movies/VideoToAudio", emptyFallback)
    }

    @Test
    fun peakHoldTracker_capturesHoldsFallsAndResets() {
        val tracker = PeakHoldTracker(4)
        val high = floatArrayOf(0.9f, 0.4f, 0.2f, 0.0f)
        tracker.update(high, dtSec = 0.016f, holdDurationSec = 0.25f, fallRatePerSec = 1.0f)
        assertEquals(0.9f, tracker.peakAt(0), 0.001f)

        // Still within hold window
        val low = floatArrayOf(0.1f, 0.1f, 0.1f, 0.1f)
        tracker.update(low, dtSec = 0.15f, holdDurationSec = 0.25f, fallRatePerSec = 1.0f)
        assertEquals(0.9f, tracker.peakAt(0), 0.001f)

        // Past hold window: falls at fallRatePerSec
        tracker.update(low, dtSec = 0.15f, holdDurationSec = 0.25f, fallRatePerSec = 1.0f)
        tracker.update(low, dtSec = 0.20f, holdDurationSec = 0.25f, fallRatePerSec = 1.0f)
        assertTrue(tracker.peakAt(0) < 0.9f && tracker.peakAt(0) >= 0.1f)

        tracker.reset()
        assertEquals(0f, tracker.peakAt(0), 0.001f)
    }

    @Test
    fun showNotesBuilder_buildFromTemplateHandlesTokensAndBlanks() {
        val record = AudioEntity(
            id = 1L,
            title = "Studio Session",
            artist = "Aura",
            album = "Night Tapes",
            originalFileName = "session.mp4",
            outputFileName = "session.m4a",
            filePath = "/tmp/session.m4a",
            uriString = "file:///tmp/session.m4a",
            format = "m4a",
            bitrateKbps = 192,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 125_000L,
            fileSizeBytes = 1024L,
            smartTags = "podcast,live",
            aiSummary = "Short summary."
        )
        val custom = "# {{title}}\n\n{{tags}}\n\n{{summary}}\n\n{{chapters}}\n\n{{bookmarks}}"
        val rendered = ShowNotesBuilder.buildFromTemplate(
            template = custom,
            record = record,
            chapters = listOf(ChapterMarker(index = 1, startMs = 0L, endMs = 30_000L, title = "Intro")),
            bookmarks = emptyList<BookmarkEntity>()
        )
        assertTrue(rendered.contains("# Studio Session"))
        assertTrue(rendered.contains("#podcast #live"))
        assertTrue(rendered.contains("Short summary."))
        assertTrue(rendered.contains("`00:00` Intro"))
        assertFalse(rendered.contains("{{bookmarks}}"))
        assertFalse(rendered.contains("\n\n\n"))

        val fallback = ShowNotesBuilder.buildFromTemplate("", record)
        assertTrue(fallback.contains("# Studio Session"))
        assertTrue(fallback.contains("**Host/Artist:** Aura"))
    }

    @Test
    fun audiogramTemplateCodec_roundTripDowngradesPhotoAndDeduplicatesIds() {
        val photoTpl = AudiogramBrandTemplate(
            id = "dup-id",
            name = "Brand One",
            aspect = AudiogramAspect.PORTRAIT_9_16,
            includeCaptions = true,
            styleConfig = AudiogramStyleConfig(
                theme = AudiogramTheme.STUDIO_VINYL,
                fontStyle = AudiogramFontStyle.SERIF,
                showWatermark = true,
                watermarkText = "@aura",
                backgroundMode = AudiogramBackgroundMode.CUSTOM_PHOTO,
                backgroundImagePath = "/cache/ephemeral.jpg"
            )
        )
        val dupTpl = AudiogramBrandTemplate(id = "dup-id", name = "Brand Two")

        val json = AudiogramTemplateCodec.encode(listOf(photoTpl, dupTpl))
        val decoded = AudiogramTemplateCodec.decode(json)

        assertEquals(2, decoded.size)
        assertEquals("Brand One", decoded[0].name)
        assertEquals(AudiogramAspect.PORTRAIT_9_16, decoded[0].aspect)
        assertEquals(AudiogramFontStyle.SERIF, decoded[0].styleConfig.fontStyle)
        assertEquals(AudiogramBackgroundMode.COVER_BLUR, decoded[0].styleConfig.backgroundMode)
        assertNull(decoded[0].styleConfig.backgroundImagePath)
        assertNotEquals(decoded[0].id, decoded[1].id)

        assertTrue(AudiogramTemplateCodec.decode("""{"schemaVersion":99,"templates":[]}""").isEmpty())
    }

    @Test
    fun customEqPresetCodec_roundTripClampsAndDeduplicates() {
        val p1 = CustomEqPreset(
            id = "eq-1",
            name = "Warm Vocal",
            bandLevels = listOf(40, -20, 2, 4, 1),
            bandQFactors = listOf(0.05f, 1.4f, 50f, 1.0f, 2.0f),
            bandFilterTypes = listOf(
                EqFilterType.LOW_SHELF,
                EqFilterType.PEAKING,
                EqFilterType.PEAKING,
                EqFilterType.PEAKING,
                EqFilterType.HIGH_SHELF
            ),
            bassBoostStrength = 1500,
            vocalEnhancer = true
        )
        val p2 = CustomEqPreset(id = "eq-1", name = "Duplicate ID")

        val json = CustomEqPresetCodec.encode(listOf(p1, p2))
        val decoded = CustomEqPresetCodec.decode(json)

        assertEquals(2, decoded.size)
        assertEquals(12, decoded[0].bandLevels[0])
        assertEquals(-12, decoded[0].bandLevels[1])
        assertEquals(EqualizerState.MIN_Q_FACTOR, decoded[0].bandQFactors[0], 0.001f)
        assertEquals(EqualizerState.MAX_Q_FACTOR, decoded[0].bandQFactors[2], 0.001f)
        assertEquals(1000, decoded[0].bassBoostStrength)
        assertEquals(EqFilterType.LOW_SHELF, decoded[0].bandFilterTypes[0])
        assertEquals(EqFilterType.HIGH_SHELF, decoded[0].bandFilterTypes[4])
        assertNotEquals(decoded[0].id, decoded[1].id)

        val badFilterJson = """{"schemaVersion":1,"presets":[{"id":"x","name":"Safe","bandFilterTypes":["NO_SUCH"]}]}"""
        assertEquals(EqFilterType.PEAKING, CustomEqPresetCodec.decode(badFilterJson).single().bandFilterTypes[0])
    }

    @Test
    fun trackCardBadge_encodeDecodeRoundTrip() {
        assertEquals(TrackCardBadge.DEFAULT_SET, TrackCardBadge.decode(null))
        assertTrue(TrackCardBadge.decode("").isEmpty())
        val subset = setOf(TrackCardBadge.FORMAT, TrackCardBadge.DURATION, TrackCardBadge.SIZE)
        val encoded = TrackCardBadge.encode(subset)
        assertEquals(subset, TrackCardBadge.decode(encoded))
    }
}
