package com.example.domain

enum class TabBarStyle(val label: String) {
    FLOATING_PILL("Floating Pill"),
    DOCKED("Docked Bar"),
    COMPACT_CAPSULE("Compact")
}

enum class TabLabelMode(val label: String) {
    ICON_AND_LABEL("Icon + Label"),
    ICON_ONLY("Icons Only"),
    LABEL_ONLY("Labels Only"),
    ACTIVE_LABEL_ONLY("Active Label")
}

enum class TabIconKey(val label: String) {
    // Convert icons
    VIDEO_LIB("Video"),
    SWAP("Convert"),
    BOLT("Fast"),
    MOVIE("Film"),
    TUNE("Studio"),
    UPLOAD("Import"),
    // Library icons
    AUDIOTRACK("Note"),
    LIBRARY_MUSIC("Tracks"),
    FOLDER("Folder"),
    HEADPHONES("Listen"),
    QUEUE_MUSIC("Queue"),
    ALBUM("Vinyl"),
    // Settings icons
    SETTINGS("Gear"),
    PALETTE("Palette"),
    SLIDERS("Sliders"),
    AUTO_AWESOME("Magic"),
    DASHBOARD("Layout"),
    BUILD("Tools")
}

object CustomizationTabMeta {
    const val MAX_LABEL_LEN = 14

    val CONVERT_ICONS = listOf(
        TabIconKey.VIDEO_LIB, TabIconKey.SWAP, TabIconKey.BOLT,
        TabIconKey.MOVIE, TabIconKey.TUNE, TabIconKey.UPLOAD
    )
    val LIBRARY_ICONS = listOf(
        TabIconKey.AUDIOTRACK, TabIconKey.LIBRARY_MUSIC, TabIconKey.FOLDER,
        TabIconKey.HEADPHONES, TabIconKey.QUEUE_MUSIC, TabIconKey.ALBUM
    )
    val SETTINGS_ICONS = listOf(
        TabIconKey.SETTINGS, TabIconKey.PALETTE, TabIconKey.SLIDERS,
        TabIconKey.AUTO_AWESOME, TabIconKey.DASHBOARD, TabIconKey.BUILD
    )

    fun iconsForTab(tabName: String): List<TabIconKey> = when (tabName.uppercase()) {
        "CONVERT" -> CONVERT_ICONS
        "LIBRARY" -> LIBRARY_ICONS
        "SETTINGS" -> SETTINGS_ICONS
        else -> CONVERT_ICONS
    }

    fun defaultIconKey(tabName: String): TabIconKey = when (tabName.uppercase()) {
        "CONVERT" -> TabIconKey.VIDEO_LIB
        "LIBRARY" -> TabIconKey.AUDIOTRACK
        "SETTINGS" -> TabIconKey.SETTINGS
        else -> TabIconKey.VIDEO_LIB
    }

    fun effectiveLabel(tabName: String, overrides: Map<String, String>): String {
        val raw = overrides[tabName.uppercase()]?.trim().orEmpty()
        return raw.take(MAX_LABEL_LEN).ifBlank { CustomizationTabOrder.labelFor(tabName) }
    }

    fun effectiveHeaderTitle(screenKey: String, defaultTitle: String, overrides: Map<String, String>): String {
        val raw = overrides[screenKey.uppercase()]?.trim().orEmpty()
        return raw.take(24).ifBlank { defaultTitle }
    }

    fun sanitizeLabel(input: String): String =
        input.trim().replace(Regex("\\s+"), " ").take(MAX_LABEL_LEN)

    fun encodeStringMap(map: Map<String, String>): String =
        map.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .joinToString("||") { "${it.key.uppercase()}=${it.value.replace("||", " ").replace("=", " ")}" }

    fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split("||").mapNotNull { entry ->
            val idx = entry.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val k = entry.substring(0, idx).trim().uppercase()
            val v = entry.substring(idx + 1).trim()
            if (k.isBlank() || v.isBlank()) null else k to v
        }.toMap()
    }

    fun encodeColorMap(map: Map<String, Long>): String =
        map.entries
            .filter { it.key.isNotBlank() && it.value != 0L }
            .joinToString(",") { "${it.key.uppercase()}:${it.value}" }

    fun decodeColorMap(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(",").mapNotNull { entry ->
            val idx = entry.indexOf(':')
            if (idx <= 0) return@mapNotNull null
            val k = entry.substring(0, idx).trim().uppercase()
            val v = entry.substring(idx + 1).trim().toLongOrNull() ?: return@mapNotNull null
            if (k.isBlank() || v == 0L) null else k to v
        }.toMap()
    }

    fun encodeIconMap(map: Map<String, TabIconKey>): String =
        map.entries.joinToString(",") { "${it.key.uppercase()}:${it.value.name}" }

    fun decodeIconMap(raw: String?): Map<String, TabIconKey> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(",").mapNotNull { entry ->
            val idx = entry.indexOf(':')
            if (idx <= 0) return@mapNotNull null
            val k = entry.substring(0, idx).trim().uppercase()
            val vName = entry.substring(idx + 1).trim()
            val icon = TabIconKey.entries.firstOrNull { it.name == vName } ?: return@mapNotNull null
            if (k.isBlank()) null else k to icon
        }.toMap()
    }
}

enum class SurfacePreset(val label: String, val subtitle: String) {
    GLASS("Glass", "Frosted depth & glow"),
    SOFT("Soft", "Velvet matte layers"),
    FLAT("Flat", "Crisp zero-blur planes"),
    HIGH_CONTRAST("Contrast", "Sharp borders & clarity");

    fun applyTo(config: StudioCustomizationConfig): StudioCustomizationConfig = when (this) {
        GLASS -> config.copy(
            surfacePreset = this,
            glassIntensity = 0.78f,
            glassBorderIntensity = 0.80f,
            ambientGlowIntensity = 0.88f,
            surfaceTintOpacity = 0.78f,
            blurStrengthMultiplier = 1.0f,
            shadowIntensityMultiplier = 1.0f,
            auroraAmbientEnabled = true,
            glassShimmerEnabled = true
        )
        SOFT -> config.copy(
            surfacePreset = this,
            glassIntensity = 0.42f,
            glassBorderIntensity = 0.35f,
            ambientGlowIntensity = 0.48f,
            surfaceTintOpacity = 0.62f,
            blurStrengthMultiplier = 0.75f,
            shadowIntensityMultiplier = 0.65f,
            auroraAmbientEnabled = true,
            glassShimmerEnabled = false
        )
        FLAT -> config.copy(
            surfacePreset = this,
            glassIntensity = 0.0f,
            glassBorderIntensity = 0.55f,
            ambientGlowIntensity = 0.0f,
            surfaceTintOpacity = 0.35f,
            blurStrengthMultiplier = 0.0f,
            shadowIntensityMultiplier = 0.0f,
            auroraAmbientEnabled = false,
            glassShimmerEnabled = false,
            ambientBassGlowEnabled = false
        )
        HIGH_CONTRAST -> config.copy(
            surfacePreset = this,
            glassIntensity = 0.0f,
            glassBorderIntensity = 1.0f,
            ambientGlowIntensity = 0.0f,
            surfaceTintOpacity = 0.25f,
            blurStrengthMultiplier = 0.0f,
            shadowIntensityMultiplier = 0.25f,
            auroraAmbientEnabled = false,
            glassShimmerEnabled = false,
            ambientBassGlowEnabled = false
        )
    }
}

enum class StudioFontWeightOption(val label: String, val weightValue: Int) {
    MEDIUM("Medium", 500),
    SEMI_BOLD("SemiBold", 600),
    BOLD("Bold", 700)
}

enum class StudioBodyWeightOption(val label: String, val weightValue: Int) {
    NORMAL("Regular", 400),
    MEDIUM("Medium", 500)
}

enum class MonoNumberStyle(val label: String) {
    TABULAR("Mono"),
    PROPORTIONAL("Sans"),
    ROUNDED("Display")
}

enum class MiniPlayerStyle(val label: String) {
    FLOATING_PILL("Floating Pill"),
    FULL_WIDTH("Full Bar"),
    COMPACT_STRIP("Compact")
}

enum class MiniPlayerPosition(val label: String) {
    BOTTOM("Bottom"),
    TOP("Top")
}

enum class MiniPlayerButtonKey(val label: String) {
    PREV("Prev"),
    NEXT("Next"),
    SLEEP("Sleep"),
    QUEUE("Queue"),
    ZEN("Zen"),
    CLOSE("Close");

    companion object {
        fun encodeSet(set: Set<MiniPlayerButtonKey>): String =
            set.joinToString(",") { it.name }

        fun decodeSet(raw: String?): Set<MiniPlayerButtonKey> {
            if (raw.isNullOrBlank()) return emptySet()
            return raw.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
                .toSet()
        }
    }
}

enum class ConvertQuickActionsLayout(val label: String) {
    ICON_GRID("Icon Grid"),
    PILL_STRIP("Pill Strip"),
    COMPACT_ROW("Compact Row")
}

enum class LibraryLongPressAction(val label: String) {
    MULTI_SELECT("Multi-Select"),
    PLAY_PAUSE("Play / Pause"),
    FAVORITE("Favorite"),
    ADD_TO_QUEUE("Add to Queue"),
    OPEN_DETAIL("Open Editor"),
    ZEN_PLAYER("Zen Player")
}

enum class SettingsCollapseMode(val label: String) {
    REMEMBER("Remember"),
    COLLAPSED("Collapsed"),
    EXPANDED("Expanded")
}

enum class SettingsGroupKey(val label: String, val subtitle: String) {
    APPEARANCE("Appearance & Defaults", "Theme mode, accent palette & conversion defaults"),
    VISUALS("Visuals, Glass & Layout", "Live preview, tabs, surfaces, player & profiles"),
    WORKFLOWS("Naming & Workflows", "Filename template, capture & quick pins"),
    STORAGE("Storage, Backup & Sync", "Space breakdown, cache, ZIP backup & cloud"),
    SYSTEM("Diagnostics, Codecs & Privacy", "Error logs, encoders & offline info");

    companion object {
        val DEFAULT_ORDER: List<SettingsGroupKey> = entries.toList()

        fun normalizeOrder(order: List<SettingsGroupKey>): List<SettingsGroupKey> {
            val distinct = order.distinct()
            return distinct + entries.filter { it !in distinct }
        }

        fun encodeOrder(order: List<SettingsGroupKey>): String =
            normalizeOrder(order).joinToString(",") { it.name }

        fun decodeOrder(raw: String?): List<SettingsGroupKey> {
            if (raw.isNullOrBlank()) return DEFAULT_ORDER
            val parsed = raw.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
            return normalizeOrder(parsed)
        }

        fun encodeSet(groups: Set<SettingsGroupKey>): String =
            groups.map { it.name }.sorted().joinToString(",")

        fun decodeSet(raw: String?): Set<SettingsGroupKey> {
            if (raw.isNullOrBlank()) return emptySet()
            return raw.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
                .toSet()
        }
    }
}

data class SettingsCardMeta(
    val id: String,
    val title: String,
    val group: SettingsGroupKey,
    val keywords: String
)

object SettingsCardRegistry {
    const val CARD_PREVIEW = "preview"
    const val CARD_APPEARANCE = "appearance"
    const val CARD_DEFAULTS = "defaults"
    const val CARD_VISUAL_CUSTOM = "visual_custom"
    const val CARD_ATMOSPHERE = "atmosphere"
    const val CARD_SURFACE_LAB = "surface_lab"
    const val CARD_TABS_STUDIO = "tabs_studio"
    const val CARD_GRAPHICS = "graphics"
    const val CARD_LAYOUT_PLAYER = "layout_player"
    const val CARD_PLAYER_EXTRA = "player_extra"
    const val CARD_MINI_PLAYER = "mini_player"
    const val CARD_NAV_HOME = "nav_home"
    const val CARD_SCREEN_CHROME = "screen_chrome"
    const val CARD_SETTINGS_ORG = "settings_org"
    const val CARD_PROFILES = "profiles"
    const val CARD_NAMING = "naming"
    const val CARD_WORKFLOW = "workflow"
    const val CARD_QUICK_PINS = "quick_pins"
    const val CARD_INSIGHTS = "insights"
    const val CARD_EXPORT_HISTORY = "export_history"
    const val CARD_STORAGE_DASH = "storage_dash"
    const val CARD_STORAGE = "storage"
    const val CARD_BACKUP = "backup"
    const val CARD_CLOUD = "cloud"
    const val CARD_DIAGNOSTICS = "diagnostics"
    const val CARD_CODECS = "codecs"
    const val CARD_PRIVACY = "privacy"

    val ALL_CARDS: List<SettingsCardMeta> = listOf(
        SettingsCardMeta(CARD_APPEARANCE, "Theme & Accent", SettingsGroupKey.APPEARANCE, "dark light oled palette dynamic motion transparency"),
        SettingsCardMeta(CARD_DEFAULTS, "Conversion Defaults", SettingsGroupKey.APPEARANCE, "format mp3 m4a flac wav preset bitrate quality"),
        SettingsCardMeta(CARD_PREVIEW, "Live Studio Preview", SettingsGroupKey.VISUALS, "preview theme sample waveform tabs"),
        SettingsCardMeta(CARD_VISUAL_CUSTOM, "Accent, Font & Glass", SettingsGroupKey.VISUALS, "color hex hsl font pairing scale corner glass oled"),
        SettingsCardMeta(CARD_ATMOSPHERE, "Atmosphere & Rhythm", SettingsGroupKey.VISUALS, "mood gradient secondary glow rim border tint rhythm"),
        SettingsCardMeta(CARD_SURFACE_LAB, "Surface, Colors & Type", SettingsGroupKey.VISUALS, "flat soft glass contrast background card hex screen accent blur shadow radius weight mono uppercase"),
        SettingsCardMeta(CARD_TABS_STUDIO, "Tabs & Navigation Bar", SettingsGroupKey.VISUALS, "tab rename label icon bar style pill docked compact rail badge glow radius"),
        SettingsCardMeta(CARD_GRAPHICS, "Effects & Haptics", SettingsGroupKey.VISUALS, "aurora shimmer vu meter artwork vinyl cassette simple haptic"),
        SettingsCardMeta(CARD_LAYOUT_PLAYER, "Density, Badges & Viz", SettingsGroupKey.VISUALS, "density badges swipe visualizer peak hold waveform skip crossfade folder"),
        SettingsCardMeta(CARD_PLAYER_EXTRA, "Player & Zen Controls", SettingsGroupKey.VISUALS, "thickness symmetry bars sensitivity smoothing speed presets transport rpm lyrics"),
        SettingsCardMeta(CARD_MINI_PLAYER, "Mini-Player Studio", SettingsGroupKey.VISUALS, "mini player bar pill compact top bottom spectrum buttons prev next sleep queue zen close"),
        SettingsCardMeta(CARD_NAV_HOME, "Tab & Home Order", SettingsGroupKey.VISUALS, "tab order home section reorder sort double tap album artist tags"),
        SettingsCardMeta(CARD_SCREEN_CHROME, "Screens & Gestures", SettingsGroupKey.VISUALS, "header title greeting convert quick actions grid columns favorites playlist strip long press swipe gesture"),
        SettingsCardMeta(CARD_SETTINGS_ORG, "Settings Layout", SettingsGroupKey.VISUALS, "settings order collapse expand search pin favorites"),
        SettingsCardMeta(CARD_PROFILES, "Workspace Profiles", SettingsGroupKey.VISUALS, "profile preset json export import backup reset"),
        SettingsCardMeta(CARD_NAMING, "Filename Template", SettingsGroupKey.WORKFLOWS, "naming template token pattern file name"),
        SettingsCardMeta(CARD_WORKFLOW, "Capture & Share", SettingsGroupKey.WORKFLOWS, "capture share workflow ask save"),
        SettingsCardMeta(CARD_QUICK_PINS, "Quick Pins", SettingsGroupKey.WORKFLOWS, "pin shortcut tools home"),
        SettingsCardMeta(CARD_INSIGHTS, "Creator Insights", SettingsGroupKey.STORAGE, "stats analytics tracks duration"),
        SettingsCardMeta(CARD_EXPORT_HISTORY, "Export History", SettingsGroupKey.STORAGE, "recent exports share history"),
        SettingsCardMeta(CARD_STORAGE_DASH, "Storage Dashboard", SettingsGroupKey.STORAGE, "disk space usage breakdown"),
        SettingsCardMeta(CARD_STORAGE, "Cache Management", SettingsGroupKey.STORAGE, "clear temp cache storage"),
        SettingsCardMeta(CARD_BACKUP, "ZIP Backup & Restore", SettingsGroupKey.STORAGE, "backup restore zip export"),
        SettingsCardMeta(CARD_CLOUD, "Cloud Sync", SettingsGroupKey.STORAGE, "cloud sync sign in backup"),
        SettingsCardMeta(CARD_DIAGNOSTICS, "Error Logs", SettingsGroupKey.SYSTEM, "diagnostics crash error logs"),
        SettingsCardMeta(CARD_CODECS, "Audio Codecs", SettingsGroupKey.SYSTEM, "encoders decoders aac flac mp3"),
        SettingsCardMeta(CARD_PRIVACY, "Privacy & Offline", SettingsGroupKey.SYSTEM, "privacy local offline data")
    )

    fun matchesQuery(cardId: String, query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        val meta = ALL_CARDS.firstOrNull { it.id == cardId } ?: return false
        return meta.title.lowercase().contains(q) ||
            meta.group.label.lowercase().contains(q) ||
            meta.keywords.lowercase().contains(q)
    }

    fun groupHasMatch(group: SettingsGroupKey, query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        return ALL_CARDS.any { it.group == group && matchesQuery(it.id, q) }
    }

    fun encodeIdSet(ids: Set<String>): String =
        ids.filter { it.isNotBlank() }.sorted().joinToString(",")

    fun decodeIdSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
}
