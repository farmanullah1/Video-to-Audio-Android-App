package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.OutputFormat
import com.example.dsp.EqualizerState
import com.example.ui.RepeatMode
import com.example.ui.theme.AppearanceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("studio_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val APPEARANCE = stringPreferencesKey("appearance_mode")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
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
    }

    val appearance: Flow<AppearanceMode> = context.dataStore.data.map { prefs ->
        runCatching {
            AppearanceMode.valueOf(prefs[Keys.APPEARANCE] ?: "SYSTEM")
        }.getOrDefault(AppearanceMode.SYSTEM)
    }

    val reduceMotion: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.REDUCE_MOTION] ?: false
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

    suspend fun setAppearance(mode: AppearanceMode) {
        context.dataStore.edit { it[Keys.APPEARANCE] = mode.name }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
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
}
