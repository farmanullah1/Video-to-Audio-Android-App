package com.example.domain

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

enum class AmbientBackgroundMood(
    val label: String,
    val subtitle: String,
    val darkPrimaryHex: Long,
    val darkSecondaryHex: Long,
    val lightPrimaryHex: Long,
    val lightSecondaryHex: Long
) {
    STUDIO("Studio", "Crisp cool glow", 0xFF0A84FF, 0xFFF5B700, 0xFF007AFF, 0xFFD99B26),
    VINYL_WARM("Vinyl Warm", "Amber & espresso", 0xFFF59E0B, 0xFFB45309, 0xFFD97706, 0xFF92400E),
    MIDNIGHT_INDIGO("Indigo", "Deep cobalt aura", 0xFF6366F1, 0xFF3B82F6, 0xFF4F46E5, 0xFF2563EB),
    OCEANIC("Oceanic", "Cyan & teal drift", 0xFF06B6D4, 0xFF10B981, 0xFF0891B2, 0xFF059669),
    ROSE_DUSK("Rose Dusk", "Warm coral & plum", 0xFFF43F5E, 0xFFA855F7, 0xFFE11D48, 0xFF9333EA),
    MONOCHROME("Mono", "Neutral graphite", 0xFF94A3B8, 0xFF64748B, 0xFF64748B, 0xFF475569)
}

enum class TypographyRhythm(
    val label: String,
    val lineHeightMultiplier: Float,
    val letterSpacingDeltaSp: Float
) {
    AIRY("Airy", 1.10f, 0.25f),
    BALANCED("Balanced", 1.0f, 0f),
    COMPACT("Compact", 0.92f, -0.15f)
}

enum class WaveformBarThickness(
    val label: String,
    val barFillRatio: Float,
    val cornerDp: Float
) {
    FINE("Fine", 0.45f, 1f),
    BALANCED("Balanced", 0.66f, 2f),
    BOLD("Bold", 0.84f, 3.5f)
}

enum class WaveformSymmetry(val label: String) {
    CENTERED("Centered"),
    TOP("Top Only"),
    MIRROR_SPLIT("Mirror")
}

enum class ZenTurntableRpm(val label: String, val rotationDurationMs: Int) {
    RPM_33("33⅓", 12_000),
    RPM_45("45", 8_800),
    RPM_78("78", 5_100),
    STATIC("Static", 0)
}

enum class StudioHomeSection(val label: String) {
    RESUME("Continue Listening"),
    RECIPES("One-Tap Recipes"),
    QUICK_PINS("Quick Pins"),
    CREATION_TOOLS("Audio Creation Tools"),
    OUTPUT_FORMAT("Output Format"),
    STARTER_TIP("Starter Tip");

    companion object {
        val DEFAULT_ORDER: List<StudioHomeSection> = entries.toList()
        fun encodeOrder(order: List<StudioHomeSection>): String =
            normalizeOrder(order).joinToString(",") { it.name }

        fun decodeOrder(raw: String?): List<StudioHomeSection> {
            if (raw.isNullOrBlank()) return DEFAULT_ORDER
            val parsed = raw.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
            return normalizeOrder(parsed)
        }

        fun normalizeOrder(order: List<StudioHomeSection>): List<StudioHomeSection> {
            val distinct = order.distinct()
            return distinct + entries.filter { it !in distinct }
        }

        fun encodeSet(set: Set<StudioHomeSection>): String =
            set.joinToString(",") { it.name }

        fun decodeSet(raw: String?): Set<StudioHomeSection> {
            if (raw.isNullOrBlank()) return emptySet()
            val parsed = raw.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
                .toSet()
            // Keep at least one section visible
            return if (parsed.size >= entries.size) emptySet() else parsed
        }
    }
}

enum class TransportControlKey(val label: String) {
    SHUFFLE("Shuffle"),
    REPEAT("Repeat"),
    SPEED("Speed"),
    AB_LOOP("A–B Loop"),
    SLEEP_TIMER("Sleep"),
    QUEUE("Queue"),
    EQ("EQ"),
    ZEN("Zen");

    companion object {
        val DEFAULT_ORDER: List<TransportControlKey> = entries.toList()

        fun encodeOrder(order: List<TransportControlKey>): String =
            normalizeOrder(order).joinToString(",") { it.name }

        fun decodeOrder(raw: String?): List<TransportControlKey> {
            if (raw.isNullOrBlank()) return DEFAULT_ORDER
            val parsed = raw.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
            return normalizeOrder(parsed)
        }

        fun normalizeOrder(order: List<TransportControlKey>): List<TransportControlKey> {
            val distinct = order.distinct()
            return distinct + entries.filter { it !in distinct }
        }

        fun encodeSet(set: Set<TransportControlKey>): String =
            set.joinToString(",") { it.name }

        fun decodeSet(raw: String?): Set<TransportControlKey> {
            if (raw.isNullOrBlank()) return emptySet()
            return raw.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
                .toSet()
        }
    }
}

enum class LibraryDefaultSort(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    TITLE_AZ("Title A–Z"),
    LONGEST("Longest"),
    LARGEST("Largest")
}

enum class LibraryDoubleTapAction(val label: String) {
    OFF("Off"),
    PLAY_PAUSE("Play / Pause"),
    FAVORITE("Favorite"),
    OPEN_DETAIL("Open Editor"),
    ADD_TO_QUEUE("Add to Queue"),
    ZEN_PLAYER("Zen Player")
}

enum class CustomizationSection(val label: String) {
    VISUAL("Look & Atmosphere"),
    PLAYER("Player & Visualizers"),
    NAVIGATION("Navigation"),
    HOME("Studio Home"),
    LIBRARY("Library & Gestures"),
    TABS("Tabs & Bar"),
    MINI_PLAYER("Mini-Player"),
    SETTINGS_UI("Settings UI")
}

object CustomizationTabOrder {
    val DEFAULT_NAMES = listOf("CONVERT", "LIBRARY", "SETTINGS")
    const val DEFAULT_CSV = "CONVERT,LIBRARY,SETTINGS"

    fun normalize(names: List<String>): List<String> {
        val valid = names.map { it.trim().uppercase() }
            .filter { it in DEFAULT_NAMES }
            .distinct()
        return valid + DEFAULT_NAMES.filter { it !in valid }
    }

    fun decode(csv: String?): List<String> {
        if (csv.isNullOrBlank()) return DEFAULT_NAMES
        return normalize(csv.split(","))
    }

    fun encode(names: List<String>): String = normalize(names).joinToString(",")

    fun labelFor(tabName: String): String = when (tabName) {
        "CONVERT" -> "Convert"
        "LIBRARY" -> "Library"
        "SETTINGS" -> "Settings"
        else -> tabName
    }
}

object CustomizationListOps {
    fun <T> moveUp(list: List<T>, item: T): List<T> {
        val idx = list.indexOf(item)
        if (idx <= 0) return list
        return list.toMutableList().apply {
            val prev = this[idx - 1]
            this[idx - 1] = this[idx]
            this[idx] = prev
        }
    }

    fun <T> moveDown(list: List<T>, item: T): List<T> {
        val idx = list.indexOf(item)
        if (idx < 0 || idx >= list.lastIndex) return list
        return list.toMutableList().apply {
            val next = this[idx + 1]
            this[idx + 1] = this[idx]
            this[idx] = next
        }
    }

    fun toggleHomeSection(
        hidden: Set<StudioHomeSection>,
        section: StudioHomeSection
    ): Set<StudioHomeSection> {
        return if (section in hidden) {
            hidden - section
        } else {
            val next = hidden + section
            if (next.size >= StudioHomeSection.entries.size) hidden else next
        }
    }

    fun toggleSpeedPreset(current: List<Float>, speed: Float): List<Float> {
        val pool = StudioCustomizationConfig.ALLOWED_SPEED_PRESETS
        val snapped = pool.minByOrNull { abs(it - speed) } ?: return current
        val normalized = normalizeSpeedPresets(current)
        if (normalized.any { abs(it - snapped) < 0.01f }) {
            // Do not drop below 4 presets if user tries to unselect when at exactly 4
            return normalized
        }
        // Replace farthest preset from 1.0x or last slot? Replace last slot to keep intuitive swap
        val updated = normalized.dropLast(1) + snapped
        return updated.distinct().sorted()
    }

    fun normalizeSpeedPresets(raw: List<Float>): List<Float> {
        val pool = StudioCustomizationConfig.ALLOWED_SPEED_PRESETS
        val snapped = raw.mapNotNull { value ->
            pool.minByOrNull { abs(it - value) }?.takeIf { abs(it - value) < 0.05f }
        }.distinct()
        if (snapped.size >= 4) return snapped.take(4).sorted()
        val filled = (snapped + StudioCustomizationConfig.DEFAULT_SPEED_PRESETS)
            .distinct()
            .take(4)
            .sorted()
        return filled
    }

    fun encodeSpeedPresets(presets: List<Float>): String =
        normalizeSpeedPresets(presets).joinToString(",") { it.toString() }

    fun decodeSpeedPresets(raw: String?): List<Float> {
        if (raw.isNullOrBlank()) return StudioCustomizationConfig.DEFAULT_SPEED_PRESETS
        val parsed = raw.split(",").mapNotNull { it.trim().toFloatOrNull() }
        return normalizeSpeedPresets(parsed)
    }
}

object StudioCustomizationResets {
    fun resetSection(
        current: StudioCustomizationConfig,
        section: CustomizationSection
    ): StudioCustomizationConfig {
        val def = StudioCustomizationConfig()
        return when (section) {
            CustomizationSection.VISUAL -> current.copy(
                customAccentHex = def.customAccentHex,
                secondaryAccentHex = def.secondaryAccentHex,
                pureOledBlack = def.pureOledBlack,
                backgroundMood = def.backgroundMood,
                fontPairing = def.fontPairing,
                typographyRhythm = def.typographyRhythm,
                textScaleMultiplier = def.textScaleMultiplier,
                glassIntensity = def.glassIntensity,
                glassBorderIntensity = def.glassBorderIntensity,
                ambientGlowIntensity = def.ambientGlowIntensity,
                surfaceTintOpacity = def.surfaceTintOpacity,
                cornerStyle = def.cornerStyle,
                auroraAmbientEnabled = def.auroraAmbientEnabled,
                ambientBassGlowEnabled = def.ambientBassGlowEnabled,
                glassShimmerEnabled = def.glassShimmerEnabled,
                surfacePreset = def.surfacePreset,
                customDarkBackgroundHex = def.customDarkBackgroundHex,
                customLightBackgroundHex = def.customLightBackgroundHex,
                customDarkCardHex = def.customDarkCardHex,
                customLightCardHex = def.customLightCardHex,
                perScreenAccentHex = def.perScreenAccentHex,
                blurStrengthMultiplier = def.blurStrengthMultiplier,
                shadowIntensityMultiplier = def.shadowIntensityMultiplier,
                globalCornerRadiusScale = def.globalCornerRadiusScale,
                headingFontWeight = def.headingFontWeight,
                bodyFontWeight = def.bodyFontWeight,
                monoNumberStyle = def.monoNumberStyle,
                uppercaseSectionLabels = def.uppercaseSectionLabels
            )
            CustomizationSection.PLAYER -> current.copy(
                visualizerStyle = def.visualizerStyle,
                visualizerPeakHold = def.visualizerPeakHold,
                spectrumBarCount = def.spectrumBarCount,
                spectrumSensitivity = def.spectrumSensitivity,
                spectrumSmoothing = def.spectrumSmoothing,
                waveformStyle = def.waveformStyle,
                waveformColorTheme = def.waveformColorTheme,
                waveformBarThickness = def.waveformBarThickness,
                waveformSymmetry = def.waveformSymmetry,
                playerArtworkStyle = def.playerArtworkStyle,
                showStereoVuMeter = def.showStereoVuMeter,
                skipIntervalSec = def.skipIntervalSec,
                crossfadeDurationSec = def.crossfadeDurationSec,
                quickSpeedPresets = def.quickSpeedPresets,
                defaultPlaybackSpeed = def.defaultPlaybackSpeed,
                transportControlOrder = def.transportControlOrder,
                hiddenTransportControls = def.hiddenTransportControls,
                zenDeckStyle = def.zenDeckStyle,
                zenTurntableRpm = def.zenTurntableRpm,
                zenLyricsScale = def.zenLyricsScale,
                zenAccentRingGlow = def.zenAccentRingGlow
            )
            CustomizationSection.NAVIGATION -> current.copy(
                startupTabMode = def.startupTabMode,
                tabOrderCsv = def.tabOrderCsv
            )
            CustomizationSection.HOME -> current.copy(
                homeSectionOrder = def.homeSectionOrder,
                hiddenHomeSections = def.hiddenHomeSections
            )
            CustomizationSection.LIBRARY -> current.copy(
                libraryDensity = def.libraryDensity,
                libraryViewMode = def.libraryViewMode,
                visibleCardBadges = def.visibleCardBadges,
                swipeRightAction = def.swipeRightAction,
                swipeLeftAction = def.swipeLeftAction,
                defaultLibrarySort = def.defaultLibrarySort,
                libraryDoubleTapAction = def.libraryDoubleTapAction,
                showLibraryAlbumArt = def.showLibraryAlbumArt,
                showLibraryArtistLine = def.showLibraryArtistLine,
                showLibraryTagPills = def.showLibraryTagPills,
                showLibraryHeaderSubtitle = def.showLibraryHeaderSubtitle,
                showLibraryFavoritesStrip = def.showLibraryFavoritesStrip,
                showLibraryPlaylistStrip = def.showLibraryPlaylistStrip,
                libraryGridColumns = def.libraryGridColumns,
                libraryLongPressAction = def.libraryLongPressAction,
                hapticIntensity = def.hapticIntensity,
                hapticFeelProfile = def.hapticFeelProfile,
                simpleMode = def.simpleMode
            )
            CustomizationSection.TABS -> current.copy(
                startupTabMode = def.startupTabMode,
                tabOrderCsv = def.tabOrderCsv,
                tabBarStyle = def.tabBarStyle,
                tabLabelMode = def.tabLabelMode,
                tabLabelOverrides = def.tabLabelOverrides,
                tabIconOverrides = def.tabIconOverrides,
                tabBarCornerRadiusDp = def.tabBarCornerRadiusDp,
                tabBarGlowEnabled = def.tabBarGlowEnabled,
                tabQueueBadgeVisible = def.tabQueueBadgeVisible
            )
            CustomizationSection.MINI_PLAYER -> current.copy(
                miniPlayerStyle = def.miniPlayerStyle,
                miniPlayerPosition = def.miniPlayerPosition,
                miniPlayerShowSpectrum = def.miniPlayerShowSpectrum,
                miniPlayerHiddenButtons = def.miniPlayerHiddenButtons
            )
            CustomizationSection.SETTINGS_UI -> current.copy(
                settingsSectionOrder = def.settingsSectionOrder,
                pinnedSettingsCards = def.pinnedSettingsCards,
                settingsDefaultCollapseMode = def.settingsDefaultCollapseMode,
                settingsExpandedSections = def.settingsExpandedSections,
                customHeaderTitles = def.customHeaderTitles,
                customHomeGreeting = def.customHomeGreeting,
                convertQuickActionsLayout = def.convertQuickActionsLayout
            )
        }
    }
}

data class WorkspaceProfile(
    val id: String,
    val name: String,
    val description: String,
    val isBuiltIn: Boolean = false,
    val accentPreviewHex: Long = 0xFFFFBE1A,
    val secondaryPreviewHex: Long = 0xFF0A84FF,
    val configSnapshot: StudioCustomizationConfig = StudioCustomizationConfig(),
    val updatedAtMs: Long = 0L
)

object WorkspaceProfilesCatalog {
    const val MAX_CUSTOM_PROFILES = 12

    val BUILT_IN: List<WorkspaceProfile> = listOf(
        WorkspaceProfile(
            id = "builtin_liquid_glass",
            name = "Liquid Glass",
            description = "Balanced frost, aurora glow & warm amber accent",
            isBuiltIn = true,
            accentPreviewHex = 0xFFFFBE1A,
            secondaryPreviewHex = 0xFF0A84FF,
            configSnapshot = StudioCustomizationConfig()
        ),
        WorkspaceProfile(
            id = "builtin_oled_producer",
            name = "OLED Producer",
            description = "Pitch black, cyan-indigo gradient & technical mono",
            isBuiltIn = true,
            accentPreviewHex = 0xFF06B6D4,
            secondaryPreviewHex = 0xFF6366F1,
            configSnapshot = StudioCustomizationConfig(
                customAccentHex = 0xFF06B6D4,
                secondaryAccentHex = 0xFF6366F1,
                pureOledBlack = true,
                backgroundMood = AmbientBackgroundMood.MIDNIGHT_INDIGO,
                fontPairing = StudioFontPairing.MONO,
                typographyRhythm = TypographyRhythm.COMPACT,
                glassIntensity = 0.45f,
                glassBorderIntensity = 0.65f,
                cornerStyle = StudioCornerStyle.SHARP,
                waveformStyle = WaveformStyle.BARS,
                waveformBarThickness = WaveformBarThickness.FINE,
                waveformColorTheme = WaveformColorTheme.OCEAN,
                spectrumBarCount = 44,
                visualizerStyle = VisualizerStyle.MIRROR,
                libraryDensity = LibraryDensity.COMPACT,
                zenDeckStyle = ZenDeckStyle.CASSETTE,
                zenTurntableRpm = ZenTurntableRpm.RPM_45
            )
        ),
        WorkspaceProfile(
            id = "builtin_podcast_focus",
            name = "Podcast Focus",
            description = "Warm editorial serif, airy text & voice presets",
            isBuiltIn = true,
            accentPreviewHex = 0xFFF59E0B,
            secondaryPreviewHex = 0xFFEA580C,
            configSnapshot = StudioCustomizationConfig(
                customAccentHex = 0xFFF59E0B,
                secondaryAccentHex = 0xFFEA580C,
                backgroundMood = AmbientBackgroundMood.VINYL_WARM,
                fontPairing = StudioFontPairing.EDITORIAL,
                typographyRhythm = TypographyRhythm.AIRY,
                glassIntensity = 0.65f,
                cornerStyle = StudioCornerStyle.ROUNDED,
                quickSpeedPresets = listOf(1.0f, 1.25f, 1.5f, 2.0f),
                skipIntervalSec = 15,
                startupTabMode = StartupTabMode.LIBRARY,
                waveformSymmetry = WaveformSymmetry.CENTERED,
                zenDeckStyle = ZenDeckStyle.MINIMAL_GLASS,
                zenLyricsScale = 1.15f
            )
        ),
        WorkspaceProfile(
            id = "builtin_high_contrast",
            name = "High Contrast",
            description = "Solid crisp surfaces, bold bars & large type",
            isBuiltIn = true,
            accentPreviewHex = 0xFF30D158,
            secondaryPreviewHex = 0xFF10B981,
            configSnapshot = StudioCustomizationConfig(
                customAccentHex = 0xFF30D158,
                secondaryAccentHex = 0xFF10B981,
                pureOledBlack = true,
                backgroundMood = AmbientBackgroundMood.MONOCHROME,
                fontPairing = StudioFontPairing.CLEAN_SANS,
                typographyRhythm = TypographyRhythm.AIRY,
                textScaleMultiplier = 1.15f,
                glassIntensity = 0.0f,
                glassBorderIntensity = 1.0f,
                ambientGlowIntensity = 0.0f,
                auroraAmbientEnabled = false,
                ambientBassGlowEnabled = false,
                glassShimmerEnabled = false,
                cornerStyle = StudioCornerStyle.ROUNDED,
                waveformBarThickness = WaveformBarThickness.BOLD,
                simpleMode = true
            )
        )
    )
}

data class StudioCustomizationImportResult(
    val profileName: String,
    val config: StudioCustomizationConfig
)

object StudioCustomizationJsonCodec {
    const val SCHEMA_VERSION = 1

    fun encodePresetJson(
        config: StudioCustomizationConfig,
        profileName: String = "My Studio Setup"
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", SCHEMA_VERSION)
        root.put("appName", "Video to Audio Tool")
        root.put("profileName", profileName.trim().take(32).ifBlank { "My Studio Setup" })
        root.put("config", encodeConfigObject(config))
        return root.toString(2)
    }

    fun decodePresetJson(rawJson: String): Result<StudioCustomizationImportResult> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.startsWith("{")) { "JSON preset must start with '{'." }
        val root = JSONObject(trimmed)
        val version = root.optInt("schemaVersion", 0)
        require(version in 1..SCHEMA_VERSION) {
            "Unsupported preset schema version ($version)."
        }
        val cfgObj = root.optJSONObject("config")
            ?: throw IllegalArgumentException("Preset JSON is missing the 'config' object.")
        val name = root.optString("profileName", "Imported Setup").trim().take(32).ifBlank { "Imported Setup" }
        StudioCustomizationImportResult(
            profileName = name,
            config = decodeConfigObject(cfgObj)
        )
    }

    fun encodeConfigObject(c: StudioCustomizationConfig): JSONObject = JSONObject().apply {
        put("customAccentHex", c.customAccentHex ?: JSONObject.NULL)
        put("secondaryAccentHex", c.secondaryAccentHex ?: JSONObject.NULL)
        put("pureOledBlack", c.pureOledBlack)
        put("backgroundMood", c.backgroundMood.name)
        put("fontPairing", c.fontPairing.name)
        put("typographyRhythm", c.typographyRhythm.name)
        put("textScaleMultiplier", c.clampedTextScale.toDouble())
        put("glassIntensity", c.clampedGlassIntensity.toDouble())
        put("glassBorderIntensity", c.clampedGlassBorderIntensity.toDouble())
        put("ambientGlowIntensity", c.clampedAmbientGlowIntensity.toDouble())
        put("surfaceTintOpacity", c.clampedSurfaceTintOpacity.toDouble())
        put("cornerStyle", c.cornerStyle.name)
        put("libraryDensity", c.libraryDensity.name)
        put("libraryViewMode", c.libraryViewMode.name)
        put("visibleCardBadges", TrackCardBadge.encode(c.visibleCardBadges))
        put("swipeRightAction", c.swipeRightAction.name)
        put("swipeLeftAction", c.swipeLeftAction.name)
        put("startupTabMode", c.startupTabMode.name)
        put("tabOrderCsv", CustomizationTabOrder.encode(CustomizationTabOrder.decode(c.tabOrderCsv)))
        put("hapticIntensity", c.hapticIntensity.name)
        put("hapticFeelProfile", c.hapticFeelProfile.name)
        put("visualizerStyle", c.visualizerStyle.name)
        put("visualizerPeakHold", c.visualizerPeakHold)
        put("spectrumBarCount", c.clampedSpectrumBarCount)
        put("spectrumSensitivity", c.clampedSpectrumSensitivity.toDouble())
        put("spectrumSmoothing", c.clampedSpectrumSmoothing.toDouble())
        put("waveformStyle", c.waveformStyle.name)
        put("waveformColorTheme", c.waveformColorTheme.name)
        put("waveformBarThickness", c.waveformBarThickness.name)
        put("waveformSymmetry", c.waveformSymmetry.name)
        put("skipIntervalSec", c.clampedSkipIntervalSec)
        put("crossfadeDurationSec", c.clampedCrossfadeSec)
        put("quickSpeedPresets", CustomizationListOps.encodeSpeedPresets(c.quickSpeedPresets))
        put("defaultPlaybackSpeed", c.clampedDefaultSpeed.toDouble())
        put("transportControlOrder", TransportControlKey.encodeOrder(c.transportControlOrder))
        put("hiddenTransportControls", TransportControlKey.encodeSet(c.hiddenTransportControls))
        put("homeSectionOrder", StudioHomeSection.encodeOrder(c.homeSectionOrder))
        put("hiddenHomeSections", StudioHomeSection.encodeSet(c.hiddenHomeSections))
        put("defaultLibrarySort", c.defaultLibrarySort.name)
        put("libraryDoubleTapAction", c.libraryDoubleTapAction.name)
        put("showLibraryAlbumArt", c.showLibraryAlbumArt)
        put("showLibraryArtistLine", c.showLibraryArtistLine)
        put("showLibraryTagPills", c.showLibraryTagPills)
        put("auroraAmbientEnabled", c.auroraAmbientEnabled)
        put("ambientBassGlowEnabled", c.ambientBassGlowEnabled)
        put("playerArtworkStyle", c.playerArtworkStyle.name)
        put("showStereoVuMeter", c.showStereoVuMeter)
        put("glassShimmerEnabled", c.glassShimmerEnabled)
        put("simpleMode", c.simpleMode)
        put("zenDeckStyle", c.zenDeckStyle.name)
        put("zenTurntableRpm", c.zenTurntableRpm.name)
        put("zenLyricsScale", c.clampedZenLyricsScale.toDouble())
        put("zenAccentRingGlow", c.zenAccentRingGlow)
        put("exportMusicFolderTemplate", c.exportMusicFolderTemplate)
        put("exportMoviesFolderTemplate", c.exportMoviesFolderTemplate)
        // v25 Ultra Customization Studio
        put("tabBarStyle", c.tabBarStyle.name)
        put("tabLabelMode", c.tabLabelMode.name)
        put("tabLabelOverrides", CustomizationTabMeta.encodeStringMap(c.tabLabelOverrides))
        put("tabIconOverrides", CustomizationTabMeta.encodeIconMap(c.tabIconOverrides))
        put("tabBarCornerRadiusDp", c.clampedTabBarCornerRadiusDp.toDouble())
        put("tabBarGlowEnabled", c.tabBarGlowEnabled)
        put("tabQueueBadgeVisible", c.tabQueueBadgeVisible)
        put("surfacePreset", c.surfacePreset.name)
        put("customDarkBackgroundHex", c.customDarkBackgroundHex ?: JSONObject.NULL)
        put("customLightBackgroundHex", c.customLightBackgroundHex ?: JSONObject.NULL)
        put("customDarkCardHex", c.customDarkCardHex ?: JSONObject.NULL)
        put("customLightCardHex", c.customLightCardHex ?: JSONObject.NULL)
        put("perScreenAccentHex", CustomizationTabMeta.encodeColorMap(c.perScreenAccentHex))
        put("blurStrengthMultiplier", c.clampedBlurStrength.toDouble())
        put("shadowIntensityMultiplier", c.clampedShadowIntensity.toDouble())
        put("globalCornerRadiusScale", c.clampedCornerRadiusScale.toDouble())
        put("headingFontWeight", c.headingFontWeight.name)
        put("bodyFontWeight", c.bodyFontWeight.name)
        put("monoNumberStyle", c.monoNumberStyle.name)
        put("uppercaseSectionLabels", c.uppercaseSectionLabels)
        put("miniPlayerStyle", c.miniPlayerStyle.name)
        put("miniPlayerPosition", c.miniPlayerPosition.name)
        put("miniPlayerShowSpectrum", c.miniPlayerShowSpectrum)
        put("miniPlayerHiddenButtons", MiniPlayerButtonKey.encodeSet(c.miniPlayerHiddenButtons))
        put("customHeaderTitles", CustomizationTabMeta.encodeStringMap(c.customHeaderTitles))
        put("customHomeGreeting", c.customHomeGreeting.take(64))
        put("convertQuickActionsLayout", c.convertQuickActionsLayout.name)
        put("showLibraryHeaderSubtitle", c.showLibraryHeaderSubtitle)
        put("showLibraryFavoritesStrip", c.showLibraryFavoritesStrip)
        put("showLibraryPlaylistStrip", c.showLibraryPlaylistStrip)
        put("libraryGridColumns", c.clampedLibraryGridColumns)
        put("libraryLongPressAction", c.libraryLongPressAction.name)
        put("settingsSectionOrder", SettingsGroupKey.encodeOrder(c.settingsSectionOrder))
        put("pinnedSettingsCards", SettingsCardRegistry.encodeIdSet(c.pinnedSettingsCards))
        put("settingsDefaultCollapseMode", c.settingsDefaultCollapseMode.name)
        put("settingsExpandedSections", SettingsGroupKey.encodeSet(c.settingsExpandedSections))
    }

    fun decodeConfigObject(o: JSONObject): StudioCustomizationConfig {
        val def = StudioCustomizationConfig()
        fun optColor(key: String): Long? =
            if (!o.has(key) || o.isNull(key)) null else o.optLong(key).takeIf { it != 0L }

        fun <T : Enum<T>> optEnum(key: String, entries: List<T>, fallback: T): T {
            val raw = o.optString(key, "")
            return entries.firstOrNull { it.name == raw } ?: fallback
        }

        return StudioCustomizationConfig(
            customAccentHex = optColor("customAccentHex"),
            secondaryAccentHex = optColor("secondaryAccentHex"),
            pureOledBlack = o.optBoolean("pureOledBlack", def.pureOledBlack),
            backgroundMood = optEnum("backgroundMood", AmbientBackgroundMood.entries, def.backgroundMood),
            fontPairing = optEnum("fontPairing", StudioFontPairing.entries, def.fontPairing),
            typographyRhythm = optEnum("typographyRhythm", TypographyRhythm.entries, def.typographyRhythm),
            textScaleMultiplier = o.optDouble("textScaleMultiplier", def.textScaleMultiplier.toDouble())
                .toFloat().coerceIn(StudioCustomizationConfig.MIN_TEXT_SCALE, StudioCustomizationConfig.MAX_TEXT_SCALE),
            glassIntensity = o.optDouble("glassIntensity", def.glassIntensity.toDouble())
                .toFloat().coerceIn(0f, 1f),
            glassBorderIntensity = o.optDouble("glassBorderIntensity", def.glassBorderIntensity.toDouble())
                .toFloat().coerceIn(0f, 1f),
            ambientGlowIntensity = o.optDouble("ambientGlowIntensity", def.ambientGlowIntensity.toDouble())
                .toFloat().coerceIn(0f, 1f),
            surfaceTintOpacity = o.optDouble("surfaceTintOpacity", def.surfaceTintOpacity.toDouble())
                .toFloat().coerceIn(0f, 1f),
            cornerStyle = optEnum("cornerStyle", StudioCornerStyle.entries, def.cornerStyle),
            libraryDensity = optEnum("libraryDensity", LibraryDensity.entries, def.libraryDensity),
            libraryViewMode = optEnum("libraryViewMode", LibraryViewMode.entries, def.libraryViewMode),
            visibleCardBadges = if (o.has("visibleCardBadges")) {
                TrackCardBadge.decode(o.optString("visibleCardBadges", ""))
            } else def.visibleCardBadges,
            swipeRightAction = optEnum("swipeRightAction", LibrarySwipeAction.entries, def.swipeRightAction),
            swipeLeftAction = optEnum("swipeLeftAction", LibrarySwipeAction.entries, def.swipeLeftAction),
            startupTabMode = optEnum("startupTabMode", StartupTabMode.entries, def.startupTabMode),
            tabOrderCsv = CustomizationTabOrder.encode(CustomizationTabOrder.decode(o.optString("tabOrderCsv", def.tabOrderCsv))),
            hapticIntensity = optEnum("hapticIntensity", HapticIntensity.entries, def.hapticIntensity),
            hapticFeelProfile = optEnum("hapticFeelProfile", HapticFeelProfile.entries, def.hapticFeelProfile),
            visualizerStyle = optEnum("visualizerStyle", VisualizerStyle.entries, def.visualizerStyle),
            visualizerPeakHold = o.optBoolean("visualizerPeakHold", def.visualizerPeakHold),
            spectrumBarCount = o.optInt("spectrumBarCount", def.spectrumBarCount)
                .takeIf { it in StudioCustomizationConfig.ALLOWED_SPECTRUM_BAR_COUNTS } ?: def.spectrumBarCount,
            spectrumSensitivity = o.optDouble("spectrumSensitivity", def.spectrumSensitivity.toDouble())
                .toFloat().coerceIn(0.5f, 1.8f),
            spectrumSmoothing = o.optDouble("spectrumSmoothing", def.spectrumSmoothing.toDouble())
                .toFloat().coerceIn(0.1f, 0.9f),
            waveformStyle = optEnum("waveformStyle", WaveformStyle.entries, def.waveformStyle),
            waveformColorTheme = optEnum("waveformColorTheme", WaveformColorTheme.entries, def.waveformColorTheme),
            waveformBarThickness = optEnum("waveformBarThickness", WaveformBarThickness.entries, def.waveformBarThickness),
            waveformSymmetry = optEnum("waveformSymmetry", WaveformSymmetry.entries, def.waveformSymmetry),
            skipIntervalSec = o.optInt("skipIntervalSec", def.skipIntervalSec)
                .takeIf { it in StudioCustomizationConfig.ALLOWED_SKIP_INTERVALS } ?: def.skipIntervalSec,
            crossfadeDurationSec = o.optInt("crossfadeDurationSec", def.crossfadeDurationSec)
                .coerceIn(0, StudioCustomizationConfig.MAX_CROSSFADE_SEC),
            quickSpeedPresets = CustomizationListOps.decodeSpeedPresets(o.optString("quickSpeedPresets", "")),
            defaultPlaybackSpeed = o.optDouble("defaultPlaybackSpeed", def.defaultPlaybackSpeed.toDouble())
                .toFloat().coerceIn(0.5f, 2.0f),
            transportControlOrder = TransportControlKey.decodeOrder(o.optString("transportControlOrder", "")),
            hiddenTransportControls = TransportControlKey.decodeSet(o.optString("hiddenTransportControls", "")),
            homeSectionOrder = StudioHomeSection.decodeOrder(o.optString("homeSectionOrder", "")),
            hiddenHomeSections = StudioHomeSection.decodeSet(o.optString("hiddenHomeSections", "")),
            defaultLibrarySort = optEnum("defaultLibrarySort", LibraryDefaultSort.entries, def.defaultLibrarySort),
            libraryDoubleTapAction = optEnum("libraryDoubleTapAction", LibraryDoubleTapAction.entries, def.libraryDoubleTapAction),
            showLibraryAlbumArt = o.optBoolean("showLibraryAlbumArt", def.showLibraryAlbumArt),
            showLibraryArtistLine = o.optBoolean("showLibraryArtistLine", def.showLibraryArtistLine),
            showLibraryTagPills = o.optBoolean("showLibraryTagPills", def.showLibraryTagPills),
            auroraAmbientEnabled = o.optBoolean("auroraAmbientEnabled", def.auroraAmbientEnabled),
            ambientBassGlowEnabled = o.optBoolean("ambientBassGlowEnabled", def.ambientBassGlowEnabled),
            playerArtworkStyle = optEnum("playerArtworkStyle", PlayerArtworkStyle.entries, def.playerArtworkStyle),
            showStereoVuMeter = o.optBoolean("showStereoVuMeter", def.showStereoVuMeter),
            glassShimmerEnabled = o.optBoolean("glassShimmerEnabled", def.glassShimmerEnabled),
            simpleMode = o.optBoolean("simpleMode", def.simpleMode),
            zenDeckStyle = optEnum("zenDeckStyle", ZenDeckStyle.entries, def.zenDeckStyle),
            zenTurntableRpm = optEnum("zenTurntableRpm", ZenTurntableRpm.entries, def.zenTurntableRpm),
            zenLyricsScale = o.optDouble("zenLyricsScale", def.zenLyricsScale.toDouble())
                .toFloat().coerceIn(0.85f, 1.4f),
            zenAccentRingGlow = o.optBoolean("zenAccentRingGlow", def.zenAccentRingGlow),
            exportMusicFolderTemplate = ExportFolderSanitizer.sanitizeTemplate(
                o.optString("exportMusicFolderTemplate", def.exportMusicFolderTemplate),
                StudioCustomizationConfig.DEFAULT_MUSIC_FOLDER
            ),
            exportMoviesFolderTemplate = ExportFolderSanitizer.sanitizeTemplate(
                o.optString("exportMoviesFolderTemplate", def.exportMoviesFolderTemplate),
                StudioCustomizationConfig.DEFAULT_MOVIES_FOLDER
            ),
            // v25 Ultra Customization Studio
            tabBarStyle = optEnum("tabBarStyle", TabBarStyle.entries, def.tabBarStyle),
            tabLabelMode = optEnum("tabLabelMode", TabLabelMode.entries, def.tabLabelMode),
            tabLabelOverrides = CustomizationTabMeta.decodeStringMap(o.optString("tabLabelOverrides", "")),
            tabIconOverrides = CustomizationTabMeta.decodeIconMap(o.optString("tabIconOverrides", "")),
            tabBarCornerRadiusDp = o.optDouble("tabBarCornerRadiusDp", def.tabBarCornerRadiusDp.toDouble())
                .toFloat().coerceIn(0f, 50f),
            tabBarGlowEnabled = o.optBoolean("tabBarGlowEnabled", def.tabBarGlowEnabled),
            tabQueueBadgeVisible = o.optBoolean("tabQueueBadgeVisible", def.tabQueueBadgeVisible),
            surfacePreset = optEnum("surfacePreset", SurfacePreset.entries, def.surfacePreset),
            customDarkBackgroundHex = optColor("customDarkBackgroundHex"),
            customLightBackgroundHex = optColor("customLightBackgroundHex"),
            customDarkCardHex = optColor("customDarkCardHex"),
            customLightCardHex = optColor("customLightCardHex"),
            perScreenAccentHex = CustomizationTabMeta.decodeColorMap(o.optString("perScreenAccentHex", "")),
            blurStrengthMultiplier = o.optDouble("blurStrengthMultiplier", def.blurStrengthMultiplier.toDouble())
                .toFloat().coerceIn(0f, 1.8f),
            shadowIntensityMultiplier = o.optDouble("shadowIntensityMultiplier", def.shadowIntensityMultiplier.toDouble())
                .toFloat().coerceIn(0f, 1.8f),
            globalCornerRadiusScale = o.optDouble("globalCornerRadiusScale", def.globalCornerRadiusScale.toDouble())
                .toFloat().coerceIn(0.4f, 1.5f),
            headingFontWeight = optEnum("headingFontWeight", StudioFontWeightOption.entries, def.headingFontWeight),
            bodyFontWeight = optEnum("bodyFontWeight", StudioBodyWeightOption.entries, def.bodyFontWeight),
            monoNumberStyle = optEnum("monoNumberStyle", MonoNumberStyle.entries, def.monoNumberStyle),
            uppercaseSectionLabels = o.optBoolean("uppercaseSectionLabels", def.uppercaseSectionLabels),
            miniPlayerStyle = optEnum("miniPlayerStyle", MiniPlayerStyle.entries, def.miniPlayerStyle),
            miniPlayerPosition = optEnum("miniPlayerPosition", MiniPlayerPosition.entries, def.miniPlayerPosition),
            miniPlayerShowSpectrum = o.optBoolean("miniPlayerShowSpectrum", def.miniPlayerShowSpectrum),
            miniPlayerHiddenButtons = MiniPlayerButtonKey.decodeSet(o.optString("miniPlayerHiddenButtons", "")),
            customHeaderTitles = CustomizationTabMeta.decodeStringMap(o.optString("customHeaderTitles", "")),
            customHomeGreeting = o.optString("customHomeGreeting", def.customHomeGreeting).take(64),
            convertQuickActionsLayout = optEnum("convertQuickActionsLayout", ConvertQuickActionsLayout.entries, def.convertQuickActionsLayout),
            showLibraryHeaderSubtitle = o.optBoolean("showLibraryHeaderSubtitle", def.showLibraryHeaderSubtitle),
            showLibraryFavoritesStrip = o.optBoolean("showLibraryFavoritesStrip", def.showLibraryFavoritesStrip),
            showLibraryPlaylistStrip = o.optBoolean("showLibraryPlaylistStrip", def.showLibraryPlaylistStrip),
            libraryGridColumns = o.optInt("libraryGridColumns", def.libraryGridColumns).let { if (it in 2..4) it else 0 },
            libraryLongPressAction = optEnum("libraryLongPressAction", LibraryLongPressAction.entries, def.libraryLongPressAction),
            settingsSectionOrder = SettingsGroupKey.decodeOrder(o.optString("settingsSectionOrder", "")),
            pinnedSettingsCards = SettingsCardRegistry.decodeIdSet(o.optString("pinnedSettingsCards", "")),
            settingsDefaultCollapseMode = optEnum("settingsDefaultCollapseMode", SettingsCollapseMode.entries, def.settingsDefaultCollapseMode),
            settingsExpandedSections = SettingsGroupKey.decodeSet(o.optString("settingsExpandedSections", ""))
        )
    }

    fun encodeProfiles(profiles: List<WorkspaceProfile>): String {
        val arr = JSONArray()
        profiles.filterNot { it.isBuiltIn }
            .take(WorkspaceProfilesCatalog.MAX_CUSTOM_PROFILES)
            .forEach { p ->
                arr.put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name.trim().take(32))
                    put("description", p.description.trim().take(80))
                    put("accentPreviewHex", p.accentPreviewHex)
                    put("secondaryPreviewHex", p.secondaryPreviewHex)
                    put("updatedAtMs", p.updatedAtMs)
                    put("config", encodeConfigObject(p.configSnapshot))
                })
            }
        return arr.toString()
    }

    fun decodeProfiles(rawJson: String): List<WorkspaceProfile> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val name = obj.optString("name", "").trim()
                    val cfgObj = obj.optJSONObject("config") ?: continue
                    if (id.isBlank() || name.isBlank()) continue
                    add(
                        WorkspaceProfile(
                            id = id,
                            name = name.take(32),
                            description = obj.optString("description", "Custom workspace setup").take(80),
                            isBuiltIn = false,
                            accentPreviewHex = obj.optLong("accentPreviewHex", 0xFFFFBE1A),
                            secondaryPreviewHex = obj.optLong("secondaryPreviewHex", 0xFF0A84FF),
                            configSnapshot = decodeConfigObject(cfgObj),
                            updatedAtMs = obj.optLong("updatedAtMs", 0L)
                        )
                    )
                }
            }.take(WorkspaceProfilesCatalog.MAX_CUSTOM_PROFILES)
        }.getOrDefault(emptyList())
    }
}
