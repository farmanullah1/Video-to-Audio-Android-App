package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.OutputFormat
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
            OutputFormat.valueOf(prefs[Keys.DEFAULT_FORMAT] ?: OutputFormat.MP3.name)
        }.getOrDefault(OutputFormat.MP3)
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
}
