package com.example.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class StudioFontPairing(val label: String, val subtitle: String) {
    GROTESK("Studio Grotesk", "Space Grotesk + Plus Jakarta Sans"),
    EDITORIAL("Editorial Serif", "Playfair Display + Plus Jakarta Sans"),
    MONO("Technical Mono", "JetBrains Mono + Space Grotesk"),
    CLEAN_SANS("Clean Sans", "Plus Jakarta Sans throughout")
}

enum class StudioCornerStyle(
    val label: String,
    val cardDp: Float,
    val sheetDp: Float,
    val mediumDp: Float,
    val smallDp: Float
) {
    SHARP("Sharp", 10f, 16f, 8f, 6f),
    ROUNDED("Rounded", 22f, 28f, 16f, 12f),
    PILL_SOFT("Soft Pill", 28f, 34f, 22f, 16f)
}

enum class LibraryDensity(val label: String) {
    COMFORTABLE("Comfortable"),
    COMPACT("Compact")
}

enum class LibraryViewMode(val label: String) {
    LIST("List"),
    GRID("Grid")
}

enum class TrackCardBadge(val label: String) {
    FORMAT("Format"),
    DURATION("Duration"),
    TAGS("Tags"),
    TEXT_DOT("Lyrics/SRT"),
    SIZE("File Size"),
    BITRATE("Bitrate"),
    SAMPLE_RATE("Sample Rate"),
    CHANNELS("Channels");

    companion object {
        val DEFAULT_SET: Set<TrackCardBadge> = setOf(FORMAT, DURATION, TAGS, TEXT_DOT, SIZE)

        fun encode(badges: Set<TrackCardBadge>): String =
            badges.joinToString(",") { it.name }

        fun decode(raw: String?): Set<TrackCardBadge> {
            if (raw == null) return DEFAULT_SET
            if (raw.isBlank()) return emptySet()
            return raw.split(",")
                .mapNotNull { name -> entries.firstOrNull { it.name == name.trim() } }
                .toSet()
        }
    }
}

enum class LibrarySwipeAction(val label: String) {
    OFF("Off"),
    FAVORITE("Favorite"),
    PLAY_NEXT("Play Next"),
    SHARE("Share"),
    DELETE("Delete")
}

enum class StartupTabMode(val label: String) {
    CONVERT("Convert"),
    LIBRARY("Library"),
    LAST_USED("Last Used")
}

enum class HapticIntensity(val label: String) {
    OFF("Off"),
    SUBTLE("Subtle"),
    FULL("Full")
}

enum class HapticFeelProfile(val label: String, val subtitle: String) {
    CRISP("Crisp", "Snappy detents"),
    SOFT("Soft", "Gentle taps"),
    MECHANICAL("Mechanical", "Strong click feel")
}

enum class ZenDeckStyle(val label: String, val subtitle: String) {
    VINYL("Vinyl", "Spinning LP disc"),
    CASSETTE("Cassette", "Dual-reel tape deck"),
    MINIMAL_GLASS("Glass", "Clean floating cover")
}

enum class VisualizerStyle(val label: String) {
    BARS("Bars"),
    MIRROR("Mirror"),
    RIBBON("Ribbon"),
    DOTS("Dots"),
    RADIAL("Radial")
}

enum class WaveformStyle(val label: String) {
    BARS("Bars"),
    MIRROR_LINE("Wave Line"),
    STEP("Step"),
    MINIMAL("Minimal")
}

enum class WaveformColorTheme(
    val label: String,
    val startArgb: Long,
    val endArgb: Long
) {
    ACCENT("Accent", 0L, 0L),
    OCEAN("Ocean", 0xFF06B6D4, 0xFF2563EB),
    SUNSET("Sunset", 0xFFF97316, 0xFFEC4899),
    MONO("Mono", 0xFF94A3B8, 0xFFF8FAFC),
    ADAPTIVE("Theme", 0L, 0L),
    HEATMAP("Heatmap", 0xFF94A3B8, 0xFFEF4444)
}

data class StudioCustomizationConfig(
    val customAccentHex: Long? = null,
    val pureOledBlack: Boolean = true,
    val fontPairing: StudioFontPairing = StudioFontPairing.GROTESK,
    val textScaleMultiplier: Float = DEFAULT_TEXT_SCALE,
    val glassIntensity: Float = DEFAULT_GLASS_INTENSITY,
    val cornerStyle: StudioCornerStyle = StudioCornerStyle.ROUNDED,
    val libraryDensity: LibraryDensity = LibraryDensity.COMFORTABLE,
    val visibleCardBadges: Set<TrackCardBadge> = TrackCardBadge.DEFAULT_SET,
    val swipeRightAction: LibrarySwipeAction = LibrarySwipeAction.PLAY_NEXT,
    val swipeLeftAction: LibrarySwipeAction = LibrarySwipeAction.DELETE,
    val startupTabMode: StartupTabMode = StartupTabMode.CONVERT,
    val lastActiveTab: String = "CONVERT",
    val hapticIntensity: HapticIntensity = HapticIntensity.FULL,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.BARS,
    val visualizerPeakHold: Boolean = true,
    val waveformStyle: WaveformStyle = WaveformStyle.BARS,
    val waveformColorTheme: WaveformColorTheme = WaveformColorTheme.ACCENT,
    val skipIntervalSec: Int = DEFAULT_SKIP_INTERVAL_SEC,
    val crossfadeDurationSec: Int = 0,
    val exportMusicFolderTemplate: String = DEFAULT_MUSIC_FOLDER,
    val exportMoviesFolderTemplate: String = DEFAULT_MOVIES_FOLDER,
    val showNotesTemplate: String = "",
    val auroraAmbientEnabled: Boolean = true,
    val playerArtworkStyle: PlayerArtworkStyle = PlayerArtworkStyle.VINYL_DISC,
    val showStereoVuMeter: Boolean = true,
    val glassShimmerEnabled: Boolean = true,
    val simpleMode: Boolean = false,
    val libraryViewMode: LibraryViewMode = LibraryViewMode.LIST,
    val hapticFeelProfile: HapticFeelProfile = HapticFeelProfile.CRISP,
    val zenDeckStyle: ZenDeckStyle = ZenDeckStyle.VINYL,
    val ambientBassGlowEnabled: Boolean = true,
    // v24 Studio Customization Hub
    val secondaryAccentHex: Long? = null,
    val backgroundMood: AmbientBackgroundMood = AmbientBackgroundMood.STUDIO,
    val glassBorderIntensity: Float = DEFAULT_GLASS_BORDER_INTENSITY,
    val ambientGlowIntensity: Float = DEFAULT_AMBIENT_GLOW_INTENSITY,
    val surfaceTintOpacity: Float = DEFAULT_SURFACE_TINT_OPACITY,
    val typographyRhythm: TypographyRhythm = TypographyRhythm.BALANCED,
    val waveformBarThickness: WaveformBarThickness = WaveformBarThickness.BALANCED,
    val waveformSymmetry: WaveformSymmetry = WaveformSymmetry.CENTERED,
    val spectrumBarCount: Int = DEFAULT_SPECTRUM_BAR_COUNT,
    val spectrumSensitivity: Float = DEFAULT_SPECTRUM_SENSITIVITY,
    val spectrumSmoothing: Float = DEFAULT_SPECTRUM_SMOOTHING,
    val quickSpeedPresets: List<Float> = DEFAULT_SPEED_PRESETS,
    val defaultPlaybackSpeed: Float = 1.0f,
    val transportControlOrder: List<TransportControlKey> = TransportControlKey.DEFAULT_ORDER,
    val hiddenTransportControls: Set<TransportControlKey> = emptySet(),
    val zenTurntableRpm: ZenTurntableRpm = ZenTurntableRpm.RPM_33,
    val zenLyricsScale: Float = 1.0f,
    val zenAccentRingGlow: Boolean = true,
    val tabOrderCsv: String = CustomizationTabOrder.DEFAULT_CSV,
    val homeSectionOrder: List<StudioHomeSection> = StudioHomeSection.DEFAULT_ORDER,
    val hiddenHomeSections: Set<StudioHomeSection> = emptySet(),
    val defaultLibrarySort: LibraryDefaultSort = LibraryDefaultSort.NEWEST,
    val libraryDoubleTapAction: LibraryDoubleTapAction = LibraryDoubleTapAction.OFF,
    val showLibraryAlbumArt: Boolean = true,
    val showLibraryArtistLine: Boolean = true,
    val showLibraryTagPills: Boolean = true,
    val activeWorkspaceProfileId: String? = null,
    // v25 Ultra Customization Studio
    val tabBarStyle: TabBarStyle = TabBarStyle.FLOATING_PILL,
    val tabLabelMode: TabLabelMode = TabLabelMode.ICON_AND_LABEL,
    val tabLabelOverrides: Map<String, String> = emptyMap(),
    val tabIconOverrides: Map<String, TabIconKey> = emptyMap(),
    val tabBarCornerRadiusDp: Float = 50f,
    val tabBarGlowEnabled: Boolean = true,
    val tabQueueBadgeVisible: Boolean = true,
    val surfacePreset: SurfacePreset = SurfacePreset.GLASS,
    val customDarkBackgroundHex: Long? = null,
    val customLightBackgroundHex: Long? = null,
    val customDarkCardHex: Long? = null,
    val customLightCardHex: Long? = null,
    val perScreenAccentHex: Map<String, Long> = emptyMap(),
    val blurStrengthMultiplier: Float = 1.0f,
    val shadowIntensityMultiplier: Float = 1.0f,
    val globalCornerRadiusScale: Float = 1.0f,
    val headingFontWeight: StudioFontWeightOption = StudioFontWeightOption.BOLD,
    val bodyFontWeight: StudioBodyWeightOption = StudioBodyWeightOption.NORMAL,
    val monoNumberStyle: MonoNumberStyle = MonoNumberStyle.TABULAR,
    val uppercaseSectionLabels: Boolean = true,
    val miniPlayerStyle: MiniPlayerStyle = MiniPlayerStyle.FLOATING_PILL,
    val miniPlayerPosition: MiniPlayerPosition = MiniPlayerPosition.BOTTOM,
    val miniPlayerShowSpectrum: Boolean = true,
    val miniPlayerHiddenButtons: Set<MiniPlayerButtonKey> = emptySet(),
    val customHeaderTitles: Map<String, String> = emptyMap(),
    val customHomeGreeting: String = "",
    val convertQuickActionsLayout: ConvertQuickActionsLayout = ConvertQuickActionsLayout.ICON_GRID,
    val showLibraryHeaderSubtitle: Boolean = true,
    val showLibraryFavoritesStrip: Boolean = true,
    val showLibraryPlaylistStrip: Boolean = true,
    val libraryGridColumns: Int = 0, // 0 = Auto, or 2, 3, 4
    val libraryLongPressAction: LibraryLongPressAction = LibraryLongPressAction.MULTI_SELECT,
    val settingsSectionOrder: List<SettingsGroupKey> = SettingsGroupKey.DEFAULT_ORDER,
    val pinnedSettingsCards: Set<String> = emptySet(),
    val settingsDefaultCollapseMode: SettingsCollapseMode = SettingsCollapseMode.REMEMBER,
    val settingsExpandedSections: Set<SettingsGroupKey> = emptySet()
) {
    val clampedTextScale: Float
        get() = textScaleMultiplier.coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)

    val clampedGlassIntensity: Float
        get() = glassIntensity.coerceIn(0f, 1f)

    val clampedGlassBorderIntensity: Float
        get() = glassBorderIntensity.coerceIn(0f, 1f)

    val clampedAmbientGlowIntensity: Float
        get() = ambientGlowIntensity.coerceIn(0f, 1f)

    val clampedSurfaceTintOpacity: Float
        get() = surfaceTintOpacity.coerceIn(0f, 1f)

    val clampedSpectrumBarCount: Int
        get() = ALLOWED_SPECTRUM_BAR_COUNTS.minByOrNull { abs(it - spectrumBarCount) } ?: DEFAULT_SPECTRUM_BAR_COUNT

    val clampedSpectrumSensitivity: Float
        get() = spectrumSensitivity.coerceIn(0.5f, 1.8f)

    val clampedSpectrumSmoothing: Float
        get() = spectrumSmoothing.coerceIn(0.1f, 0.9f)

    val clampedDefaultSpeed: Float
        get() = defaultPlaybackSpeed.coerceIn(0.5f, 2.0f)

    val clampedZenLyricsScale: Float
        get() = zenLyricsScale.coerceIn(0.85f, 1.4f)

    val clampedSkipIntervalSec: Int
        get() = ALLOWED_SKIP_INTERVALS.minByOrNull { abs(it - skipIntervalSec) } ?: DEFAULT_SKIP_INTERVAL_SEC

    val clampedCrossfadeSec: Int
        get() = crossfadeDurationSec.coerceIn(0, MAX_CROSSFADE_SEC)

    val clampedTabBarCornerRadiusDp: Float
        get() = tabBarCornerRadiusDp.coerceIn(0f, 50f)

    val clampedBlurStrength: Float
        get() = blurStrengthMultiplier.coerceIn(0f, 1.8f)

    val clampedShadowIntensity: Float
        get() = shadowIntensityMultiplier.coerceIn(0f, 1.8f)

    val clampedCornerRadiusScale: Float
        get() = globalCornerRadiusScale.coerceIn(0.4f, 1.5f)

    val clampedLibraryGridColumns: Int
        get() = if (libraryGridColumns in 2..4) libraryGridColumns else 0

    fun resolvedAccentForScreen(screenKey: String): Long? =
        perScreenAccentHex[screenKey.uppercase()]?.takeIf { it != 0L } ?: customAccentHex

    companion object {
        const val MIN_TEXT_SCALE = 0.85f
        const val MAX_TEXT_SCALE = 1.25f
        const val DEFAULT_TEXT_SCALE = 1.0f
        const val DEFAULT_GLASS_INTENSITY = 0.75f
        const val DEFAULT_GLASS_BORDER_INTENSITY = 0.75f
        const val DEFAULT_AMBIENT_GLOW_INTENSITY = 0.85f
        const val DEFAULT_SURFACE_TINT_OPACITY = 0.75f
        const val DEFAULT_SPECTRUM_BAR_COUNT = 28
        const val DEFAULT_SPECTRUM_SENSITIVITY = 1.0f
        const val DEFAULT_SPECTRUM_SMOOTHING = 0.45f
        const val DEFAULT_SKIP_INTERVAL_SEC = 10
        const val MAX_CROSSFADE_SEC = 8
        const val DEFAULT_MUSIC_FOLDER = "VideoToAudio"
        const val DEFAULT_MOVIES_FOLDER = "VideoToAudio"
        val ALLOWED_SKIP_INTERVALS = listOf(5, 10, 15, 30)
        val ALLOWED_SPECTRUM_BAR_COUNTS = listOf(16, 28, 44)
        val ALLOWED_SPEED_PRESETS = listOf(0.5f, 0.75f, 0.9f, 1.0f, 1.15f, 1.25f, 1.5f, 1.75f, 2.0f)
        val DEFAULT_SPEED_PRESETS = listOf(0.75f, 1.0f, 1.25f, 1.5f)
    }
}

object AccentColorUtils {

    /**
     * Parses `#RRGGBB` or `RRGGBB` into an opaque ARGB Long (`0xFFRRGGBB`), or null if invalid.
     */
    fun parseHexColor(input: String): Long? {
        val cleaned = input.trim().removePrefix("#").uppercase(Locale.US)
        if (cleaned.length != 6 || cleaned.any { it !in '0'..'9' && it !in 'A'..'F' }) return null
        val rgb = cleaned.toLongOrNull(16) ?: return null
        return 0xFF000000L or rgb
    }

    fun formatHexColor(argb: Long): String {
        val rgb = argb and 0xFFFFFFL
        return String.format(Locale.US, "#%06X", rgb)
    }

    /**
     * Relative luminance per WCAG 2.1 (0.0 black .. 1.0 white).
     */
    fun relativeLuminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val s = ((argb shr shift) and 0xFFL) / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    /**
     * Picks high-contrast foreground ink (`0xFF0B0B0F` or `0xFFFFFFFF`) for buttons/pills using this accent.
     */
    fun computeOnAccentArgb(accentArgb: Long): Long {
        val lum = relativeLuminance(accentArgb)
        val whiteContrast = (1.0 + 0.05) / (lum + 0.05)
        val darkLum = relativeLuminance(0xFF0B0B0FL)
        val darkContrast = (lum + 0.05) / (darkLum + 0.05)
        return if (darkContrast > whiteContrast) 0xFF0B0B0FL else 0xFFFFFFFFL
    }

    fun hslToArgb(hueDeg: Float, saturation: Float, lightness: Float): Long {
        val h = ((hueDeg % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return 0xFF000000L or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    fun argbToHsl(argb: Long): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFFL) / 255f
        val g = ((argb shr 8) and 0xFFL) / 255f
        val b = (argb and 0xFFL) / 255f
        val cMax = max(r, max(g, b))
        val cMin = min(r, min(g, b))
        val delta = cMax - cMin
        val l = (cMax + cMin) / 2f
        val s = if (delta == 0f) 0f else (delta / (1f - abs(2f * l - 1f))).coerceIn(0f, 1f)
        val h = when {
            delta == 0f -> 0f
            cMax == r -> 60f * (((g - b) / delta) % 6f)
            cMax == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return Triple(h, s, l)
    }
}

object ExportFolderSanitizer {

    private val SAFE_CHARS_REGEX = Regex("""[^\w.\- ]""")
    private const val MAX_DEPTH = 3
    private const val MAX_SEGMENT_LEN = 32

    private val TOKEN_REGEX = Regex("""\{\{(artist|album|genre|format)\}\}""")

    fun sanitizeTemplate(rawTemplate: String, fallback: String = "VideoToAudio"): String {
        val segments = rawTemplate
            .replace('\\', '/')
            .split('/')
            .mapNotNull { seg ->
                val trimmed = seg.trim()
                if (trimmed.isEmpty() || trimmed == "." || trimmed == "..") return@mapNotNull null
                val parts = mutableListOf<String>()
                var cursor = 0
                for (match in TOKEN_REGEX.findAll(trimmed)) {
                    if (match.range.first > cursor) {
                        parts += trimmed.substring(cursor, match.range.first)
                            .replace(SAFE_CHARS_REGEX, "_")
                    }
                    parts += match.value
                    cursor = match.range.last + 1
                }
                if (cursor < trimmed.length) {
                    parts += trimmed.substring(cursor).replace(SAFE_CHARS_REGEX, "_")
                }
                val cleaned = parts.joinToString("")
                    .trim('_', ' ', '.')
                    .take(MAX_SEGMENT_LEN)
                cleaned.takeIf { it.isNotBlank() && it != ".." }
            }
            .take(MAX_DEPTH)
        return if (segments.isEmpty()) fallback else segments.joinToString("/")
    }

    fun resolveRelativeSubfolder(
        baseDirectory: String,
        template: String,
        artist: String = "",
        album: String = "",
        genre: String = "",
        format: String = "",
        fallbackFolder: String = "VideoToAudio"
    ): String {
        val safeTemplate = sanitizeTemplate(template, fallbackFolder)
        val resolved = safeTemplate.split('/').mapNotNull { seg ->
            val replaced = seg
                .replace("{{artist}}", sanitizeValue(artist))
                .replace("{{album}}", sanitizeValue(album))
                .replace("{{genre}}", sanitizeValue(genre))
                .replace("{{format}}", sanitizeValue(format.uppercase(Locale.US)))
                .replace("..", "")
                .trim('_', ' ', '.')
                .take(MAX_SEGMENT_LEN)
            replaced.takeIf { it.isNotBlank() }
        }.take(MAX_DEPTH)
        val sub = if (resolved.isEmpty()) fallbackFolder else resolved.joinToString("/")
        return "$baseDirectory/$sub"
    }

    private fun sanitizeValue(value: String): String {
        if (value.isBlank() || value.equals("Unknown Artist", ignoreCase = true)) return ""
        return value.replace(SAFE_CHARS_REGEX, "_").trim('_', ' ', '.')
    }
}

class PeakHoldTracker(bandCount: Int) {
    private val peaks = FloatArray(bandCount) { 0f }
    private val holdTimers = FloatArray(bandCount) { 0f }

    fun update(
        levels: FloatArray,
        dtSec: Float,
        holdDurationSec: Float = 0.28f,
        fallRatePerSec: Float = 0.85f
    ): FloatArray {
        val count = min(peaks.size, levels.size)
        val safeDt = dtSec.coerceIn(0f, 0.25f)
        for (i in 0 until count) {
            val v = levels[i].coerceIn(0f, 1f)
            if (v >= peaks[i]) {
                peaks[i] = v
                holdTimers[i] = holdDurationSec
            } else if (holdTimers[i] > 0f) {
                holdTimers[i] = (holdTimers[i] - safeDt).coerceAtLeast(0f)
            } else {
                peaks[i] = (peaks[i] - fallRatePerSec * safeDt).coerceAtLeast(v)
            }
        }
        return peaks
    }

    fun peakAt(index: Int): Float = if (index in peaks.indices) peaks[index] else 0f

    fun reset() {
        for (i in peaks.indices) {
            peaks[i] = 0f
            holdTimers[i] = 0f
        }
    }
}
