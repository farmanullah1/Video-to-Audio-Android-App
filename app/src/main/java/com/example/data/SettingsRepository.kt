package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AudiogramBrandTemplate
import com.example.domain.AudiogramTemplateCodec
import com.example.domain.CustomEqPreset
import com.example.domain.CustomEqPresetCodec
import com.example.domain.CustomStudioPreset
import com.example.domain.HapticFeelProfile
import com.example.domain.HapticIntensity
import com.example.domain.LibraryDensity
import com.example.domain.LibrarySwipeAction
import com.example.domain.LibraryViewMode
import com.example.domain.ExportHistoryCodec
import com.example.domain.ExportHistoryEntry
import com.example.domain.OutputFormat
import com.example.domain.PhraseLoopCodec
import com.example.domain.PlayerArtworkStyle
import com.example.domain.PresetBundleCodec
import com.example.domain.SavedPhraseLoop
import com.example.domain.StartupTabMode
import com.example.domain.ZenDeckStyle
import com.example.domain.StudioCornerStyle
import com.example.domain.StudioCustomizationConfig
import com.example.domain.StudioFontPairing
import com.example.domain.TrackCardBadge
import com.example.domain.VisualizerStyle
import com.example.domain.WaveformColorTheme
import com.example.domain.WaveformStyle
import com.example.dsp.EqFilterType
import com.example.dsp.EqualizerState
import com.example.dsp.FftCalibration
import com.example.ui.RepeatMode
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class CaptureWorkflowMode(val label: String, val subtitle: String) {
    SAVE_TO_LIBRARY("Save to Library", "Save voice memos directly and stay in Studio"),
    OPEN_EDITOR("Open Editor", "Open recorded tracks in the player & editor right away"),
    ASK_EACH_TIME("Ask Each Time", "Choose Save, Edit, or Add to Queue after stopping")
}

enum class ShareWorkflowMode(val label: String, val subtitle: String) {
    ADD_TO_QUEUE("Add to Queue", "Queue shared videos or audio for conversion"),
    AUTO_OPEN_AUDIO("Auto-Open Audio", "Import shared audio straight into Library & Editor"),
    ASK_EACH_TIME("Ask Each Time", "Ask whether to Convert or Import when files are shared")
}

private val Context.dataStore by preferencesDataStore("studio_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val APPEARANCE = stringPreferencesKey("appearance_mode")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val REDUCE_TRANSPARENCY = booleanPreferencesKey("reduce_transparency")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val DYNAMIC_ARTWORK_TINT = booleanPreferencesKey("dynamic_artwork_tint")
        val ONBOARDING_DISMISSED = booleanPreferencesKey("onboarding_dismissed")
        val LAST_CLOUD_SYNC_MS = longPreferencesKey("last_cloud_sync_ms")
        val NAMING_TEMPLATE = stringPreferencesKey("naming_template")
        val DEFAULT_PRESET = stringPreferencesKey("default_preset")
        val DEFAULT_FORMAT = stringPreferencesKey("default_format")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val EQ_BANDS = stringPreferencesKey("eq_bands")
        val EQ_BASS_BOOST = intPreferencesKey("eq_bass_boost")
        val EQ_VOCAL_ENHANCER = booleanPreferencesKey("eq_vocal_enhancer")
        val EQ_Q_FACTORS = stringPreferencesKey("eq_q_factors")
        val EQ_FILTER_TYPES = stringPreferencesKey("eq_filter_types")
        val FFT_GAIN = floatPreferencesKey("fft_gain")
        val FFT_NOISE_FLOOR = floatPreferencesKey("fft_noise_floor")
        val FFT_SMOOTHING = floatPreferencesKey("fft_smoothing")
        val CUSTOM_PRESETS_JSON = stringPreferencesKey("custom_presets_json")
        val PLAYBACK_SHUFFLE = booleanPreferencesKey("playback_shuffle")
        val PLAYBACK_REPEAT = stringPreferencesKey("playback_repeat")
        val PLAYBACK_AUTO_NEXT = booleanPreferencesKey("playback_auto_next")
        val CAPTURE_WORKFLOW = stringPreferencesKey("capture_workflow_mode")
        val SHARE_WORKFLOW = stringPreferencesKey("share_workflow_mode")
        val DIAGNOSTICS_NON_FATAL_ENABLED = booleanPreferencesKey("diagnostics_non_fatal_enabled")
        val LAST_PLAYED_TRACK_ID = longPreferencesKey("last_played_track_id")
        val SCRUB_AUDITION_ENABLED = booleanPreferencesKey("scrub_audition_enabled")
        val SYNC_COVER_THUMBNAILS = booleanPreferencesKey("sync_cover_thumbnails")
        // v5 Customization & Templates
        val CUSTOM_ACCENT_HEX = longPreferencesKey("custom_accent_hex")
        val HAS_CUSTOM_ACCENT = booleanPreferencesKey("has_custom_accent")
        val PURE_OLED_BLACK = booleanPreferencesKey("pure_oled_black")
        val FONT_PAIRING = stringPreferencesKey("font_pairing")
        val TEXT_SCALE = floatPreferencesKey("text_scale_multiplier")
        val GLASS_INTENSITY = floatPreferencesKey("glass_intensity")
        val CORNER_STYLE = stringPreferencesKey("corner_style")
        val LIBRARY_DENSITY = stringPreferencesKey("library_density")
        val VISIBLE_CARD_BADGES = stringPreferencesKey("visible_card_badges")
        val SWIPE_RIGHT_ACTION = stringPreferencesKey("swipe_right_action")
        val SWIPE_LEFT_ACTION = stringPreferencesKey("swipe_left_action")
        val STARTUP_TAB_MODE = stringPreferencesKey("startup_tab_mode")
        val LAST_ACTIVE_TAB = stringPreferencesKey("last_active_tab")
        val HAPTIC_INTENSITY = stringPreferencesKey("haptic_intensity")
        val TRACK_POSITIONS_JSON = stringPreferencesKey("track_positions_json")
        val CHAPTER_TITLES_JSON = stringPreferencesKey("chapter_titles_json")
        val TRACK_NOTES_JSON = stringPreferencesKey("track_notes_json")
        val TRACK_VERSION_TAGS_JSON = stringPreferencesKey("track_version_tags_json")
        val VISUALIZER_STYLE = stringPreferencesKey("visualizer_style")
        val VISUALIZER_PEAK_HOLD = booleanPreferencesKey("visualizer_peak_hold")
        val WAVEFORM_STYLE = stringPreferencesKey("waveform_style")
        val WAVEFORM_COLOR_THEME = stringPreferencesKey("waveform_color_theme")
        val SKIP_INTERVAL_SEC = intPreferencesKey("skip_interval_sec")
        val CROSSFADE_DURATION_SEC = intPreferencesKey("crossfade_duration_sec")
        val EXPORT_MUSIC_FOLDER = stringPreferencesKey("export_music_folder_template")
        val EXPORT_MOVIES_FOLDER = stringPreferencesKey("export_movies_folder_template")
        val SHOW_NOTES_TEMPLATE = stringPreferencesKey("show_notes_template")
        val AUDIOGRAM_TEMPLATES_JSON = stringPreferencesKey("audiogram_templates_json")
        val CUSTOM_EQ_PRESETS_JSON = stringPreferencesKey("custom_eq_presets_json")
        // v6 Graphics & Visual Polish
        val AURORA_AMBIENT_ENABLED = booleanPreferencesKey("aurora_ambient_enabled")
        val PLAYER_ARTWORK_STYLE = stringPreferencesKey("player_artwork_style")
        val SHOW_STEREO_VU_METER = booleanPreferencesKey("show_stereo_vu_meter")
        val GLASS_SHIMMER_ENABLED = booleanPreferencesKey("glass_shimmer_enabled")
        // v8 Persistent Mastering & Gain Envelopes
        val CLARITY_DYNAMICS_JSON = stringPreferencesKey("clarity_dynamics_json")
        val GAIN_ENVELOPES_JSON = stringPreferencesKey("gain_envelopes_json")
        // v10 Spatial DSP & Custom Smart Playlists
        val SPATIAL_REVERB_JSON = stringPreferencesKey("spatial_reverb_json")
        val CUSTOM_SMART_RULES_JSON = stringPreferencesKey("custom_smart_rules_json")
        // v19 Minimal Simple Mode toggle
        val SIMPLE_MODE = booleanPreferencesKey("studio_simple_mode")
        // v20 Library list vs cover-grid view mode
        val LIBRARY_VIEW_MODE = stringPreferencesKey("library_view_mode")
        // v21 Haptic feel profile
        val HAPTIC_FEEL_PROFILE = stringPreferencesKey("haptic_feel_profile")
        // v22 Zen deck style, ambient bass glow, practice loops, export history
        val ZEN_DECK_STYLE = stringPreferencesKey("zen_deck_style")
        val AMBIENT_BASS_GLOW_ENABLED = booleanPreferencesKey("ambient_bass_glow_enabled")
        val SAVED_PHRASE_LOOPS_JSON = stringPreferencesKey("saved_phrase_loops_json")
        val EXPORT_HISTORY_JSON = stringPreferencesKey("export_history_json")
        // v23 Quick Pin Bar tools
        val PINNED_TOOLS_CSV = stringPreferencesKey("pinned_tools_csv")
        // v24 Studio Customization Hub & Workspace Profiles
        val CUSTOMIZATION_V24_JSON = stringPreferencesKey("customization_v24_json")
        val WORKSPACE_PROFILES_JSON = stringPreferencesKey("workspace_profiles_json")
        val ACTIVE_WORKSPACE_PROFILE_ID = stringPreferencesKey("active_workspace_profile_id")
    }

    val appearance: Flow<AppearanceMode> = context.dataStore.data.map { prefs ->
        runCatching {
            AppearanceMode.valueOf(prefs[Keys.APPEARANCE] ?: "SYSTEM")
        }.getOrDefault(AppearanceMode.SYSTEM)
    }

    val reduceMotion: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.REDUCE_MOTION] ?: false
    }

    val reduceTransparency: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.REDUCE_TRANSPARENCY] ?: prefs[Keys.REDUCE_MOTION] ?: false
    }

    val accentPalette: Flow<StudioAccentPalette> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.ACCENT_PALETTE] ?: StudioAccentPalette.AMBER.name
        StudioAccentPalette.entries.firstOrNull { it.name == raw } ?: StudioAccentPalette.AMBER
    }

    val dynamicArtworkTint: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.DYNAMIC_ARTWORK_TINT] ?: true
    }

    val onboardingDismissed: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.ONBOARDING_DISMISSED] ?: false
    }

    val lastCloudSyncMs: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_CLOUD_SYNC_MS] ?: 0L
    }

    val namingTemplate: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.NAMING_TEMPLATE] ?: "{source_name_clean}"
    }

    val defaultPreset: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.DEFAULT_PRESET] ?: "MUSIC"
    }

    val defaultFormat: Flow<OutputFormat> = context.dataStore.data.map { prefs ->
        runCatching {
            OutputFormat.valueOf(prefs[Keys.DEFAULT_FORMAT] ?: OutputFormat.M4A.name)
        }.getOrDefault(OutputFormat.M4A)
    }

    val equalizerState: Flow<EqualizerState> = context.dataStore.data.map { prefs ->
        val parsedBands = (prefs[Keys.EQ_BANDS] ?: "0,0,0,0,0")
            .split(",")
            .mapNotNull { it.toIntOrNull() }
            .take(5)
            .let { list ->
                if (list.size == 5) list else listOf(0, 0, 0, 0, 0)
            }
        val parsedQFactors = (prefs[Keys.EQ_Q_FACTORS] ?: "")
            .split(",")
            .mapNotNull { it.toFloatOrNull() }
            .take(5)
            .let { list ->
                if (list.size == 5) list.map { it.coerceIn(EqualizerState.MIN_Q_FACTOR, EqualizerState.MAX_Q_FACTOR) }
                else List(5) { EqualizerState.DEFAULT_Q_FACTOR }
            }
        val parsedFilterTypes = (prefs[Keys.EQ_FILTER_TYPES] ?: "")
            .split(",")
            .filter { it.isNotBlank() }
            .take(5)
            .let { list ->
                if (list.size == 5) {
                    list.map { raw -> EqFilterType.entries.firstOrNull { it.name == raw } ?: EqFilterType.PEAKING }
                } else {
                    List(5) { EqFilterType.PEAKING }
                }
            }
        EqualizerState(
            isEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            presetName = prefs[Keys.EQ_PRESET] ?: "Flat",
            bandLevels = parsedBands,
            bassBoostStrength = (prefs[Keys.EQ_BASS_BOOST] ?: 0).coerceIn(0, 1000),
            vocalEnhancer = prefs[Keys.EQ_VOCAL_ENHANCER] ?: false,
            bandQFactors = parsedQFactors,
            bandFilterTypes = parsedFilterTypes
        )
    }

    val fftCalibration: Flow<FftCalibration> = context.dataStore.data.map { prefs ->
        FftCalibration(
            gain = prefs[Keys.FFT_GAIN] ?: FftCalibration.DEFAULT_GAIN,
            noiseFloor = prefs[Keys.FFT_NOISE_FLOOR] ?: FftCalibration.DEFAULT_NOISE_FLOOR,
            smoothing = prefs[Keys.FFT_SMOOTHING] ?: FftCalibration.DEFAULT_SMOOTHING
        ).clamped()
    }

    val customPresets: Flow<List<CustomStudioPreset>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.CUSTOM_PRESETS_JSON] ?: ""
        if (raw.isBlank()) emptyList()
        else PresetBundleCodec.decodePresets(raw).presets
    }

    val isShuffleEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.PLAYBACK_SHUFFLE] ?: false
    }

    val repeatMode: Flow<RepeatMode> = context.dataStore.data.map { prefs ->
        runCatching {
            RepeatMode.valueOf(prefs[Keys.PLAYBACK_REPEAT] ?: RepeatMode.OFF.name)
        }.getOrDefault(RepeatMode.OFF)
    }

    val autoPlayNext: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.PLAYBACK_AUTO_NEXT] ?: true
    }

    val captureWorkflowMode: Flow<CaptureWorkflowMode> = context.dataStore.data.map { prefs ->
        runCatching {
            CaptureWorkflowMode.valueOf(prefs[Keys.CAPTURE_WORKFLOW] ?: CaptureWorkflowMode.ASK_EACH_TIME.name)
        }.getOrDefault(CaptureWorkflowMode.ASK_EACH_TIME)
    }

    val shareWorkflowMode: Flow<ShareWorkflowMode> = context.dataStore.data.map { prefs ->
        runCatching {
            ShareWorkflowMode.valueOf(prefs[Keys.SHARE_WORKFLOW] ?: ShareWorkflowMode.ASK_EACH_TIME.name)
        }.getOrDefault(ShareWorkflowMode.ASK_EACH_TIME)
    }

    val diagnosticsNonFatalEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.DIAGNOSTICS_NON_FATAL_ENABLED] ?: true
    }

    val lastPlayedTrackId: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_PLAYED_TRACK_ID] ?: -1L
    }

    val scrubAuditionEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.SCRUB_AUDITION_ENABLED] ?: false
    }

    val syncCoverThumbnails: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.SYNC_COVER_THUMBNAILS] ?: true
    }

    val customizationConfig: Flow<StudioCustomizationConfig> = context.dataStore.data.map { prefs ->
        val hasCustom = prefs[Keys.HAS_CUSTOM_ACCENT] ?: false
        val customHex = if (hasCustom) prefs[Keys.CUSTOM_ACCENT_HEX] else null
        val v24Raw = prefs[Keys.CUSTOMIZATION_V24_JSON].orEmpty()
        val v24 = if (v24Raw.isNotBlank()) {
            runCatching {
                com.example.domain.StudioCustomizationJsonCodec.decodeConfigObject(org.json.JSONObject(v24Raw))
            }.getOrNull()
        } else null
        StudioCustomizationConfig(
            customAccentHex = customHex,
            pureOledBlack = prefs[Keys.PURE_OLED_BLACK] ?: true,
            fontPairing = StudioFontPairing.entries.firstOrNull { it.name == prefs[Keys.FONT_PAIRING] }
                ?: StudioFontPairing.GROTESK,
            textScaleMultiplier = (prefs[Keys.TEXT_SCALE] ?: StudioCustomizationConfig.DEFAULT_TEXT_SCALE)
                .coerceIn(StudioCustomizationConfig.MIN_TEXT_SCALE, StudioCustomizationConfig.MAX_TEXT_SCALE),
            glassIntensity = (prefs[Keys.GLASS_INTENSITY] ?: StudioCustomizationConfig.DEFAULT_GLASS_INTENSITY)
                .coerceIn(0f, 1f),
            cornerStyle = StudioCornerStyle.entries.firstOrNull { it.name == prefs[Keys.CORNER_STYLE] }
                ?: StudioCornerStyle.ROUNDED,
            libraryDensity = LibraryDensity.entries.firstOrNull { it.name == prefs[Keys.LIBRARY_DENSITY] }
                ?: LibraryDensity.COMFORTABLE,
            visibleCardBadges = TrackCardBadge.decode(prefs[Keys.VISIBLE_CARD_BADGES]),
            swipeRightAction = LibrarySwipeAction.entries.firstOrNull { it.name == prefs[Keys.SWIPE_RIGHT_ACTION] }
                ?: LibrarySwipeAction.PLAY_NEXT,
            swipeLeftAction = LibrarySwipeAction.entries.firstOrNull { it.name == prefs[Keys.SWIPE_LEFT_ACTION] }
                ?: LibrarySwipeAction.DELETE,
            startupTabMode = StartupTabMode.entries.firstOrNull { it.name == prefs[Keys.STARTUP_TAB_MODE] }
                ?: StartupTabMode.CONVERT,
            lastActiveTab = prefs[Keys.LAST_ACTIVE_TAB] ?: "CONVERT",
            hapticIntensity = HapticIntensity.entries.firstOrNull { it.name == prefs[Keys.HAPTIC_INTENSITY] }
                ?: HapticIntensity.FULL,
            visualizerStyle = VisualizerStyle.entries.firstOrNull { it.name == prefs[Keys.VISUALIZER_STYLE] }
                ?: VisualizerStyle.BARS,
            visualizerPeakHold = prefs[Keys.VISUALIZER_PEAK_HOLD] ?: true,
            waveformStyle = WaveformStyle.entries.firstOrNull { it.name == prefs[Keys.WAVEFORM_STYLE] }
                ?: WaveformStyle.BARS,
            waveformColorTheme = WaveformColorTheme.entries.firstOrNull { it.name == prefs[Keys.WAVEFORM_COLOR_THEME] }
                ?: WaveformColorTheme.ACCENT,
            skipIntervalSec = prefs[Keys.SKIP_INTERVAL_SEC] ?: StudioCustomizationConfig.DEFAULT_SKIP_INTERVAL_SEC,
            crossfadeDurationSec = (prefs[Keys.CROSSFADE_DURATION_SEC] ?: 0)
                .coerceIn(0, StudioCustomizationConfig.MAX_CROSSFADE_SEC),
            exportMusicFolderTemplate = prefs[Keys.EXPORT_MUSIC_FOLDER]
                ?: StudioCustomizationConfig.DEFAULT_MUSIC_FOLDER,
            exportMoviesFolderTemplate = prefs[Keys.EXPORT_MOVIES_FOLDER]
                ?: StudioCustomizationConfig.DEFAULT_MOVIES_FOLDER,
            showNotesTemplate = prefs[Keys.SHOW_NOTES_TEMPLATE] ?: "",
            auroraAmbientEnabled = prefs[Keys.AURORA_AMBIENT_ENABLED] ?: true,
            playerArtworkStyle = PlayerArtworkStyle.entries.firstOrNull { it.name == prefs[Keys.PLAYER_ARTWORK_STYLE] }
                ?: PlayerArtworkStyle.VINYL_DISC,
            showStereoVuMeter = prefs[Keys.SHOW_STEREO_VU_METER] ?: true,
            glassShimmerEnabled = prefs[Keys.GLASS_SHIMMER_ENABLED] ?: true,
            simpleMode = prefs[Keys.SIMPLE_MODE] ?: false,
            libraryViewMode = LibraryViewMode.entries.firstOrNull { it.name == prefs[Keys.LIBRARY_VIEW_MODE] }
                ?: LibraryViewMode.LIST,
            hapticFeelProfile = HapticFeelProfile.entries.firstOrNull { it.name == prefs[Keys.HAPTIC_FEEL_PROFILE] }
                ?: HapticFeelProfile.CRISP,
            zenDeckStyle = ZenDeckStyle.entries.firstOrNull { it.name == prefs[Keys.ZEN_DECK_STYLE] }
                ?: ZenDeckStyle.VINYL,
            ambientBassGlowEnabled = prefs[Keys.AMBIENT_BASS_GLOW_ENABLED] ?: true,
            secondaryAccentHex = v24?.secondaryAccentHex,
            backgroundMood = v24?.backgroundMood ?: com.example.domain.AmbientBackgroundMood.STUDIO,
            glassBorderIntensity = v24?.glassBorderIntensity ?: StudioCustomizationConfig.DEFAULT_GLASS_BORDER_INTENSITY,
            ambientGlowIntensity = v24?.ambientGlowIntensity ?: StudioCustomizationConfig.DEFAULT_AMBIENT_GLOW_INTENSITY,
            surfaceTintOpacity = v24?.surfaceTintOpacity ?: StudioCustomizationConfig.DEFAULT_SURFACE_TINT_OPACITY,
            typographyRhythm = v24?.typographyRhythm ?: com.example.domain.TypographyRhythm.BALANCED,
            waveformBarThickness = v24?.waveformBarThickness ?: com.example.domain.WaveformBarThickness.BALANCED,
            waveformSymmetry = v24?.waveformSymmetry ?: com.example.domain.WaveformSymmetry.CENTERED,
            spectrumBarCount = v24?.spectrumBarCount ?: StudioCustomizationConfig.DEFAULT_SPECTRUM_BAR_COUNT,
            spectrumSensitivity = v24?.spectrumSensitivity ?: StudioCustomizationConfig.DEFAULT_SPECTRUM_SENSITIVITY,
            spectrumSmoothing = v24?.spectrumSmoothing ?: StudioCustomizationConfig.DEFAULT_SPECTRUM_SMOOTHING,
            quickSpeedPresets = v24?.quickSpeedPresets ?: StudioCustomizationConfig.DEFAULT_SPEED_PRESETS,
            defaultPlaybackSpeed = v24?.defaultPlaybackSpeed ?: 1.0f,
            transportControlOrder = v24?.transportControlOrder ?: com.example.domain.TransportControlKey.DEFAULT_ORDER,
            hiddenTransportControls = v24?.hiddenTransportControls ?: emptySet(),
            zenTurntableRpm = v24?.zenTurntableRpm ?: com.example.domain.ZenTurntableRpm.RPM_33,
            zenLyricsScale = v24?.zenLyricsScale ?: 1.0f,
            zenAccentRingGlow = v24?.zenAccentRingGlow ?: true,
            tabOrderCsv = v24?.tabOrderCsv ?: com.example.domain.CustomizationTabOrder.DEFAULT_CSV,
            homeSectionOrder = v24?.homeSectionOrder ?: com.example.domain.StudioHomeSection.DEFAULT_ORDER,
            hiddenHomeSections = v24?.hiddenHomeSections ?: emptySet(),
            defaultLibrarySort = v24?.defaultLibrarySort ?: com.example.domain.LibraryDefaultSort.NEWEST,
            libraryDoubleTapAction = v24?.libraryDoubleTapAction ?: com.example.domain.LibraryDoubleTapAction.OFF,
            showLibraryAlbumArt = v24?.showLibraryAlbumArt ?: true,
            showLibraryArtistLine = v24?.showLibraryArtistLine ?: true,
            showLibraryTagPills = v24?.showLibraryTagPills ?: true,
            activeWorkspaceProfileId = prefs[Keys.ACTIVE_WORKSPACE_PROFILE_ID]?.takeIf { it.isNotBlank() }
        )
    }

    val audiogramTemplates: Flow<List<AudiogramBrandTemplate>> = context.dataStore.data.map { prefs ->
        AudiogramTemplateCodec.decode(prefs[Keys.AUDIOGRAM_TEMPLATES_JSON] ?: "")
    }

    val customEqPresets: Flow<List<CustomEqPreset>> = context.dataStore.data.map { prefs ->
        CustomEqPresetCodec.decode(prefs[Keys.CUSTOM_EQ_PRESETS_JSON] ?: "")
    }

    suspend fun setAppearance(mode: AppearanceMode) {
        context.dataStore.edit { it[Keys.APPEARANCE] = mode.name }
    }

    suspend fun migrateReducePreferencesIfNeeded() {
        context.dataStore.edit { prefs ->
            val legacy = prefs[Keys.REDUCE_MOTION]
            if (legacy != null && Keys.REDUCE_TRANSPARENCY !in prefs) {
                prefs[Keys.REDUCE_TRANSPARENCY] = legacy
            }
        }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val legacy = prefs[Keys.REDUCE_MOTION]
            if (legacy != null && Keys.REDUCE_TRANSPARENCY !in prefs) {
                prefs[Keys.REDUCE_TRANSPARENCY] = legacy
            }
            prefs[Keys.REDUCE_MOTION] = enabled
        }
    }

    suspend fun setReduceTransparency(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REDUCE_TRANSPARENCY] = enabled
        }
    }

    suspend fun setAccentPalette(palette: StudioAccentPalette) {
        context.dataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    suspend fun setDynamicArtworkTint(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_ARTWORK_TINT] = enabled }
    }

    suspend fun setOnboardingDismissed(dismissed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_DISMISSED] = dismissed }
    }

    suspend fun setLastCloudSyncMs(timestampMs: Long) {
        context.dataStore.edit { it[Keys.LAST_CLOUD_SYNC_MS] = timestampMs }
    }

    suspend fun setNamingTemplate(template: String) {
        context.dataStore.edit { it[Keys.NAMING_TEMPLATE] = template }
    }

    suspend fun setDefaultPreset(preset: String) {
        context.dataStore.edit { it[Keys.DEFAULT_PRESET] = preset }
    }

    suspend fun setDefaultFormat(format: OutputFormat) {
        context.dataStore.edit { it[Keys.DEFAULT_FORMAT] = format.name }
    }

    suspend fun setEqualizerState(state: EqualizerState) {
        context.dataStore.edit {
            it[Keys.EQ_ENABLED] = state.isEnabled
            it[Keys.EQ_PRESET] = state.presetName
            it[Keys.EQ_BANDS] = List(5) { i -> state.bandLevels.getOrElse(i) { 0 }.coerceIn(-12, 12) }.joinToString(",")
            it[Keys.EQ_BASS_BOOST] = state.bassBoostStrength.coerceIn(0, 1000)
            it[Keys.EQ_VOCAL_ENHANCER] = state.vocalEnhancer
            it[Keys.EQ_Q_FACTORS] = List(5) { i ->
                state.bandQFactors.getOrElse(i) { EqualizerState.DEFAULT_Q_FACTOR }
                    .coerceIn(EqualizerState.MIN_Q_FACTOR, EqualizerState.MAX_Q_FACTOR)
            }.joinToString(",")
            it[Keys.EQ_FILTER_TYPES] = List(5) { i ->
                state.bandFilterTypes.getOrElse(i) { EqFilterType.PEAKING }.name
            }.joinToString(",")
        }
    }

    suspend fun setFftCalibration(calibration: FftCalibration) {
        val c = calibration.clamped()
        context.dataStore.edit {
            it[Keys.FFT_GAIN] = c.gain
            it[Keys.FFT_NOISE_FLOOR] = c.noiseFloor
            it[Keys.FFT_SMOOTHING] = c.smoothing
        }
    }

    suspend fun setCustomPresets(presets: List<CustomStudioPreset>) {
        context.dataStore.edit {
            it[Keys.CUSTOM_PRESETS_JSON] = PresetBundleCodec.encodePresets(presets)
        }
    }

    suspend fun setShuffleEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PLAYBACK_SHUFFLE] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatMode) {
        context.dataStore.edit { it[Keys.PLAYBACK_REPEAT] = mode.name }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PLAYBACK_AUTO_NEXT] = enabled }
    }

    suspend fun setCaptureWorkflowMode(mode: CaptureWorkflowMode) {
        context.dataStore.edit { it[Keys.CAPTURE_WORKFLOW] = mode.name }
    }

    suspend fun setShareWorkflowMode(mode: ShareWorkflowMode) {
        context.dataStore.edit { it[Keys.SHARE_WORKFLOW] = mode.name }
    }

    suspend fun setDiagnosticsNonFatalEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DIAGNOSTICS_NON_FATAL_ENABLED] = enabled }
    }

    suspend fun setLastPlayedTrackId(trackId: Long) {
        context.dataStore.edit { it[Keys.LAST_PLAYED_TRACK_ID] = trackId }
    }

    suspend fun setScrubAuditionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SCRUB_AUDITION_ENABLED] = enabled }
    }

    suspend fun setSyncCoverThumbnails(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SYNC_COVER_THUMBNAILS] = enabled }
    }

    suspend fun setCustomAccentHex(argb: Long?) {
        context.dataStore.edit { prefs ->
            if (argb == null) {
                prefs[Keys.HAS_CUSTOM_ACCENT] = false
                prefs.remove(Keys.CUSTOM_ACCENT_HEX)
            } else {
                prefs[Keys.HAS_CUSTOM_ACCENT] = true
                prefs[Keys.CUSTOM_ACCENT_HEX] = argb
            }
        }
    }

    suspend fun updateCustomization(transform: (StudioCustomizationConfig) -> StudioCustomizationConfig) {
        context.dataStore.edit { prefs ->
            val hasCustom = prefs[Keys.HAS_CUSTOM_ACCENT] ?: false
            val current = StudioCustomizationConfig(
                customAccentHex = if (hasCustom) prefs[Keys.CUSTOM_ACCENT_HEX] else null,
                pureOledBlack = prefs[Keys.PURE_OLED_BLACK] ?: true,
                fontPairing = StudioFontPairing.entries.firstOrNull { it.name == prefs[Keys.FONT_PAIRING] }
                    ?: StudioFontPairing.GROTESK,
                textScaleMultiplier = prefs[Keys.TEXT_SCALE] ?: StudioCustomizationConfig.DEFAULT_TEXT_SCALE,
                glassIntensity = prefs[Keys.GLASS_INTENSITY] ?: StudioCustomizationConfig.DEFAULT_GLASS_INTENSITY,
                cornerStyle = StudioCornerStyle.entries.firstOrNull { it.name == prefs[Keys.CORNER_STYLE] }
                    ?: StudioCornerStyle.ROUNDED,
                libraryDensity = LibraryDensity.entries.firstOrNull { it.name == prefs[Keys.LIBRARY_DENSITY] }
                    ?: LibraryDensity.COMFORTABLE,
                visibleCardBadges = TrackCardBadge.decode(prefs[Keys.VISIBLE_CARD_BADGES]),
                swipeRightAction = LibrarySwipeAction.entries.firstOrNull { it.name == prefs[Keys.SWIPE_RIGHT_ACTION] }
                    ?: LibrarySwipeAction.PLAY_NEXT,
                swipeLeftAction = LibrarySwipeAction.entries.firstOrNull { it.name == prefs[Keys.SWIPE_LEFT_ACTION] }
                    ?: LibrarySwipeAction.DELETE,
                startupTabMode = StartupTabMode.entries.firstOrNull { it.name == prefs[Keys.STARTUP_TAB_MODE] }
                    ?: StartupTabMode.CONVERT,
                lastActiveTab = prefs[Keys.LAST_ACTIVE_TAB] ?: "CONVERT",
                hapticIntensity = HapticIntensity.entries.firstOrNull { it.name == prefs[Keys.HAPTIC_INTENSITY] }
                    ?: HapticIntensity.FULL,
                visualizerStyle = VisualizerStyle.entries.firstOrNull { it.name == prefs[Keys.VISUALIZER_STYLE] }
                    ?: VisualizerStyle.BARS,
                visualizerPeakHold = prefs[Keys.VISUALIZER_PEAK_HOLD] ?: true,
                waveformStyle = WaveformStyle.entries.firstOrNull { it.name == prefs[Keys.WAVEFORM_STYLE] }
                    ?: WaveformStyle.BARS,
                waveformColorTheme = WaveformColorTheme.entries.firstOrNull { it.name == prefs[Keys.WAVEFORM_COLOR_THEME] }
                    ?: WaveformColorTheme.ACCENT,
                skipIntervalSec = prefs[Keys.SKIP_INTERVAL_SEC] ?: StudioCustomizationConfig.DEFAULT_SKIP_INTERVAL_SEC,
                crossfadeDurationSec = prefs[Keys.CROSSFADE_DURATION_SEC] ?: 0,
                exportMusicFolderTemplate = prefs[Keys.EXPORT_MUSIC_FOLDER]
                    ?: StudioCustomizationConfig.DEFAULT_MUSIC_FOLDER,
                exportMoviesFolderTemplate = prefs[Keys.EXPORT_MOVIES_FOLDER]
                    ?: StudioCustomizationConfig.DEFAULT_MOVIES_FOLDER,
                showNotesTemplate = prefs[Keys.SHOW_NOTES_TEMPLATE] ?: "",
                auroraAmbientEnabled = prefs[Keys.AURORA_AMBIENT_ENABLED] ?: true,
                playerArtworkStyle = PlayerArtworkStyle.entries.firstOrNull { it.name == prefs[Keys.PLAYER_ARTWORK_STYLE] }
                    ?: PlayerArtworkStyle.VINYL_DISC,
                showStereoVuMeter = prefs[Keys.SHOW_STEREO_VU_METER] ?: true,
                glassShimmerEnabled = prefs[Keys.GLASS_SHIMMER_ENABLED] ?: true,
                simpleMode = prefs[Keys.SIMPLE_MODE] ?: false,
                libraryViewMode = LibraryViewMode.entries.firstOrNull { it.name == prefs[Keys.LIBRARY_VIEW_MODE] }
                    ?: LibraryViewMode.LIST,
                hapticFeelProfile = HapticFeelProfile.entries.firstOrNull { it.name == prefs[Keys.HAPTIC_FEEL_PROFILE] }
                    ?: HapticFeelProfile.CRISP,
                zenDeckStyle = ZenDeckStyle.entries.firstOrNull { it.name == prefs[Keys.ZEN_DECK_STYLE] }
                    ?: ZenDeckStyle.VINYL,
                ambientBassGlowEnabled = prefs[Keys.AMBIENT_BASS_GLOW_ENABLED] ?: true
            )
            val next = transform(current)
            if (next.customAccentHex == null) {
                prefs[Keys.HAS_CUSTOM_ACCENT] = false
                prefs.remove(Keys.CUSTOM_ACCENT_HEX)
            } else {
                prefs[Keys.HAS_CUSTOM_ACCENT] = true
                prefs[Keys.CUSTOM_ACCENT_HEX] = next.customAccentHex
            }
            prefs[Keys.PURE_OLED_BLACK] = next.pureOledBlack
            prefs[Keys.FONT_PAIRING] = next.fontPairing.name
            prefs[Keys.TEXT_SCALE] = next.clampedTextScale
            prefs[Keys.GLASS_INTENSITY] = next.clampedGlassIntensity
            prefs[Keys.CORNER_STYLE] = next.cornerStyle.name
            prefs[Keys.LIBRARY_DENSITY] = next.libraryDensity.name
            prefs[Keys.VISIBLE_CARD_BADGES] = TrackCardBadge.encode(next.visibleCardBadges)
            prefs[Keys.SWIPE_RIGHT_ACTION] = next.swipeRightAction.name
            prefs[Keys.SWIPE_LEFT_ACTION] = next.swipeLeftAction.name
            prefs[Keys.STARTUP_TAB_MODE] = next.startupTabMode.name
            prefs[Keys.LAST_ACTIVE_TAB] = next.lastActiveTab
            prefs[Keys.HAPTIC_INTENSITY] = next.hapticIntensity.name
            prefs[Keys.VISUALIZER_STYLE] = next.visualizerStyle.name
            prefs[Keys.VISUALIZER_PEAK_HOLD] = next.visualizerPeakHold
            prefs[Keys.WAVEFORM_STYLE] = next.waveformStyle.name
            prefs[Keys.WAVEFORM_COLOR_THEME] = next.waveformColorTheme.name
            prefs[Keys.SKIP_INTERVAL_SEC] = next.clampedSkipIntervalSec
            prefs[Keys.CROSSFADE_DURATION_SEC] = next.clampedCrossfadeSec
            prefs[Keys.EXPORT_MUSIC_FOLDER] = next.exportMusicFolderTemplate
            prefs[Keys.EXPORT_MOVIES_FOLDER] = next.exportMoviesFolderTemplate
            prefs[Keys.SHOW_NOTES_TEMPLATE] = next.showNotesTemplate
            prefs[Keys.AURORA_AMBIENT_ENABLED] = next.auroraAmbientEnabled
            prefs[Keys.PLAYER_ARTWORK_STYLE] = next.playerArtworkStyle.name
            prefs[Keys.SHOW_STEREO_VU_METER] = next.showStereoVuMeter
            prefs[Keys.GLASS_SHIMMER_ENABLED] = next.glassShimmerEnabled
            prefs[Keys.SIMPLE_MODE] = next.simpleMode
            prefs[Keys.LIBRARY_VIEW_MODE] = next.libraryViewMode.name
            prefs[Keys.HAPTIC_FEEL_PROFILE] = next.hapticFeelProfile.name
            prefs[Keys.ZEN_DECK_STYLE] = next.zenDeckStyle.name
            prefs[Keys.AMBIENT_BASS_GLOW_ENABLED] = next.ambientBassGlowEnabled
            prefs[Keys.CUSTOMIZATION_V24_JSON] =
                com.example.domain.StudioCustomizationJsonCodec.encodeConfigObject(next).toString()
            if (next.activeWorkspaceProfileId.isNullOrBlank()) {
                prefs.remove(Keys.ACTIVE_WORKSPACE_PROFILE_ID)
            } else {
                prefs[Keys.ACTIVE_WORKSPACE_PROFILE_ID] = next.activeWorkspaceProfileId
            }
        }
    }

    suspend fun setLastActiveTab(tabName: String) {
        context.dataStore.edit { it[Keys.LAST_ACTIVE_TAB] = tabName }
    }

    suspend fun setAudiogramTemplates(templates: List<AudiogramBrandTemplate>) {
        context.dataStore.edit {
            it[Keys.AUDIOGRAM_TEMPLATES_JSON] = AudiogramTemplateCodec.encode(templates)
        }
    }

    suspend fun setCustomEqPresets(presets: List<CustomEqPreset>) {
        context.dataStore.edit {
            it[Keys.CUSTOM_EQ_PRESETS_JSON] = CustomEqPresetCodec.encode(presets)
        }
    }

    val clarityDynamics: Flow<com.example.dsp.ClarityDynamicsState> = context.dataStore.data.map { prefs ->
        com.example.dsp.ClarityDynamicsCodec.decode(prefs[Keys.CLARITY_DYNAMICS_JSON].orEmpty())
    }

    suspend fun setClarityDynamics(state: com.example.dsp.ClarityDynamicsState) {
        context.dataStore.edit {
            it[Keys.CLARITY_DYNAMICS_JSON] = com.example.dsp.ClarityDynamicsCodec.encode(state)
        }
    }

    val gainEnvelopes: Flow<Map<Long, com.example.dsp.GainEnvelopeConfig>> = context.dataStore.data.map { prefs ->
        com.example.dsp.GainEnvelopeCodec.decodeMap(prefs[Keys.GAIN_ENVELOPES_JSON].orEmpty())
    }

    suspend fun setGainEnvelopeForTrack(recordId: Long, config: com.example.dsp.GainEnvelopeConfig) {
        context.dataStore.edit { prefs ->
            val current = com.example.dsp.GainEnvelopeCodec.decodeMap(prefs[Keys.GAIN_ENVELOPES_JSON].orEmpty()).toMutableMap()
            if (config.hasActiveEnvelope) {
                current[recordId] = config
            } else {
                current.remove(recordId)
            }
            prefs[Keys.GAIN_ENVELOPES_JSON] = com.example.dsp.GainEnvelopeCodec.encodeMap(current)
        }
    }

    val trackPositionsMs: Flow<Map<Long, Long>> = context.dataStore.data.map { prefs ->
        TrackStateCodecs.decodeLongMap(prefs[Keys.TRACK_POSITIONS_JSON].orEmpty())
    }

    suspend fun setTrackPositionMs(recordId: Long, positionMs: Long) {
        context.dataStore.edit { prefs ->
            val current = TrackStateCodecs.decodeLongMap(prefs[Keys.TRACK_POSITIONS_JSON].orEmpty()).toMutableMap()
            if (positionMs > 0L) {
                current[recordId] = positionMs
            } else {
                current.remove(recordId)
            }
            prefs[Keys.TRACK_POSITIONS_JSON] = TrackStateCodecs.encodeLongMap(current)
        }
    }

    val chapterTitlesByTrack: Flow<Map<Long, Map<Long, String>>> = context.dataStore.data.map { prefs ->
        TrackStateCodecs.decodeNestedStringMap(prefs[Keys.CHAPTER_TITLES_JSON].orEmpty())
    }

    suspend fun setChapterTitleForTrack(recordId: Long, markerMs: Long, title: String) {
        context.dataStore.edit { prefs ->
            val all = TrackStateCodecs.decodeNestedStringMap(prefs[Keys.CHAPTER_TITLES_JSON].orEmpty())
                .mapValues { it.value.toMutableMap() }
                .toMutableMap()
            val inner = all.getOrPut(recordId) { mutableMapOf() }
            val clean = title.trim()
            if (clean.isEmpty()) inner.remove(markerMs) else inner[markerMs] = clean
            if (inner.isEmpty()) all.remove(recordId)
            prefs[Keys.CHAPTER_TITLES_JSON] = TrackStateCodecs.encodeNestedStringMap(all)
        }
    }

    val spatialReverb: Flow<com.example.dsp.SpatialReverbState> = context.dataStore.data.map { prefs ->
        com.example.dsp.SpatialReverbCodec.decode(prefs[Keys.SPATIAL_REVERB_JSON].orEmpty())
    }

    suspend fun setSpatialReverb(state: com.example.dsp.SpatialReverbState) {
        context.dataStore.edit {
            it[Keys.SPATIAL_REVERB_JSON] = com.example.dsp.SpatialReverbCodec.encode(state)
        }
    }

    val customSmartRules: Flow<List<CustomSmartRule>> = context.dataStore.data.map { prefs ->
        CustomSmartRuleCodec.decode(prefs[Keys.CUSTOM_SMART_RULES_JSON].orEmpty())
    }

    suspend fun setCustomSmartRules(rules: List<CustomSmartRule>) {
        context.dataStore.edit {
            it[Keys.CUSTOM_SMART_RULES_JSON] = CustomSmartRuleCodec.encode(rules)
        }
    }

    val trackNotes: Flow<Map<Long, String>> = context.dataStore.data.map { prefs ->
        TrackStateCodecs.decodeStringMap(prefs[Keys.TRACK_NOTES_JSON].orEmpty())
    }

    suspend fun setTrackNote(recordId: Long, note: String) {
        context.dataStore.edit { prefs ->
            val current = TrackStateCodecs.decodeStringMap(prefs[Keys.TRACK_NOTES_JSON].orEmpty()).toMutableMap()
            val clean = note.trim()
            if (clean.isEmpty()) current.remove(recordId) else current[recordId] = clean
            prefs[Keys.TRACK_NOTES_JSON] = TrackStateCodecs.encodeStringMap(current)
        }
    }

    val trackVersionTags: Flow<Map<Long, String>> = context.dataStore.data.map { prefs ->
        TrackStateCodecs.decodeStringMap(prefs[Keys.TRACK_VERSION_TAGS_JSON].orEmpty())
    }

    suspend fun setTrackVersionTag(recordId: Long, tag: String) {
        context.dataStore.edit { prefs ->
            val current = TrackStateCodecs.decodeStringMap(prefs[Keys.TRACK_VERSION_TAGS_JSON].orEmpty()).toMutableMap()
            val clean = tag.trim()
            if (clean.isEmpty()) current.remove(recordId) else current[recordId] = clean
            prefs[Keys.TRACK_VERSION_TAGS_JSON] = TrackStateCodecs.encodeStringMap(current)
        }
    }

    val savedPhraseLoops: Flow<List<SavedPhraseLoop>> = context.dataStore.data.map { prefs ->
        PhraseLoopCodec.decode(prefs[Keys.SAVED_PHRASE_LOOPS_JSON].orEmpty())
    }

    suspend fun savePhraseLoop(loop: SavedPhraseLoop) {
        context.dataStore.edit { prefs ->
            val existing = PhraseLoopCodec.decode(prefs[Keys.SAVED_PHRASE_LOOPS_JSON].orEmpty())
                .filterNot { it.id == loop.id }
            prefs[Keys.SAVED_PHRASE_LOOPS_JSON] = PhraseLoopCodec.encode(existing + loop)
        }
    }

    suspend fun deletePhraseLoop(loopId: String) {
        context.dataStore.edit { prefs ->
            val next = PhraseLoopCodec.decode(prefs[Keys.SAVED_PHRASE_LOOPS_JSON].orEmpty())
                .filterNot { it.id == loopId }
            prefs[Keys.SAVED_PHRASE_LOOPS_JSON] = PhraseLoopCodec.encode(next)
        }
    }

    val exportHistory: Flow<List<ExportHistoryEntry>> = context.dataStore.data.map { prefs ->
        ExportHistoryCodec.decode(prefs[Keys.EXPORT_HISTORY_JSON].orEmpty())
    }

    suspend fun appendExportHistory(entry: ExportHistoryEntry) {
        context.dataStore.edit { prefs ->
            val existing = ExportHistoryCodec.decode(prefs[Keys.EXPORT_HISTORY_JSON].orEmpty())
            prefs[Keys.EXPORT_HISTORY_JSON] = ExportHistoryCodec.encode(
                ExportHistoryCodec.prepend(existing, entry)
            )
        }
    }

    suspend fun clearExportHistory() {
        context.dataStore.edit { prefs ->
            prefs[Keys.EXPORT_HISTORY_JSON] = ""
        }
    }

    val pinnedTools: Flow<List<com.example.domain.PinnedToolKey>> = context.dataStore.data.map { prefs ->
        com.example.domain.PinnedToolsCodec.decode(prefs[Keys.PINNED_TOOLS_CSV])
    }

    suspend fun setPinnedTools(pins: List<com.example.domain.PinnedToolKey>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PINNED_TOOLS_CSV] = com.example.domain.PinnedToolsCodec.encode(pins)
        }
    }

    val workspaceProfiles: Flow<List<com.example.domain.WorkspaceProfile>> = context.dataStore.data.map { prefs ->
        com.example.domain.StudioCustomizationJsonCodec.decodeProfiles(
            prefs[Keys.WORKSPACE_PROFILES_JSON].orEmpty()
        )
    }

    suspend fun setWorkspaceProfiles(profiles: List<com.example.domain.WorkspaceProfile>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WORKSPACE_PROFILES_JSON] =
                com.example.domain.StudioCustomizationJsonCodec.encodeProfiles(profiles)
        }
    }
}
