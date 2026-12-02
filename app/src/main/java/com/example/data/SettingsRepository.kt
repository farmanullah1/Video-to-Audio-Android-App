package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.OutputFormat
import com.example.dsp.EqualizerState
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
        val PLAYBACK_SHUFFLE = booleanPreferencesKey("playback_shuffle")
        val PLAYBACK_REPEAT = stringPreferencesKey("playback_repeat")
        val PLAYBACK_AUTO_NEXT = booleanPreferencesKey("playback_auto_next")
        val CAPTURE_WORKFLOW = stringPreferencesKey("capture_workflow_mode")
        val SHARE_WORKFLOW = stringPreferencesKey("share_workflow_mode")
        val DIAGNOSTICS_NON_FATAL_ENABLED = booleanPreferencesKey("diagnostics_non_fatal_enabled")
        val LAST_PLAYED_TRACK_ID = longPreferencesKey("last_played_track_id")
    }

    val appearance: Flow<AppearanceMode> = context.dataStore.data.map { prefs ->
        runCatching {
            AppearanceMode.valueOf(prefs[Keys.APPEARANCE] ?: "SYSTEM")
        }.getOrDefault(AppearanceMode.SYSTEM)
    }

    val reduceMotion: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.REDUCE_MOTION] ?: false
    }

    val accentPalette: Flow<StudioAccentPalette> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.ACCENT_PALETTE] ?: StudioAccentPalette.AZURE.name
        StudioAccentPalette.entries.firstOrNull { it.name == raw } ?: StudioAccentPalette.AZURE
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
        EqualizerState(
            isEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            presetName = prefs[Keys.EQ_PRESET] ?: "Flat",
            bandLevels = parsedBands,
            bassBoostStrength = (prefs[Keys.EQ_BASS_BOOST] ?: 0).coerceIn(0, 1000),
            vocalEnhancer = prefs[Keys.EQ_VOCAL_ENHANCER] ?: false
        )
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

    suspend fun setAppearance(mode: AppearanceMode) {
        context.dataStore.edit { it[Keys.APPEARANCE] = mode.name }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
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
            it[Keys.EQ_BANDS] = state.bandLevels.take(5).joinToString(",")
            it[Keys.EQ_BASS_BOOST] = state.bassBoostStrength.coerceIn(0, 1000)
            it[Keys.EQ_VOCAL_ENHANCER] = state.vocalEnhancer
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
}
