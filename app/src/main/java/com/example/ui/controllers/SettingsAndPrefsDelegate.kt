package com.example.ui.controllers

import com.example.data.CaptureWorkflowMode
import com.example.data.SettingsRepository
import com.example.data.ShareWorkflowMode
import com.example.domain.AudiogramBrandTemplate
import com.example.domain.CustomEqPreset
import com.example.domain.ExportFolderSanitizer
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.StudioCustomizationConfig
import com.example.dsp.EqualizerState
import com.example.export.AudiogramAspect
import com.example.export.AudiogramStyleConfig
import com.example.ui.StudioUiState
import com.example.ui.components.Tab
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Manages persisted studio appearance, customization templates, custom EQ presets,
 * onboarding flags, and default conversion/capture/share workflow settings.
 */
class SettingsAndPrefsDelegate(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val settingsRepository: SettingsRepository,
    private val refreshDynamicArtworkAccent: () -> Unit,
    private val updateEqualizerState: (EqualizerState) -> Unit,
    private val emitToast: (String) -> Unit
) {
    fun setAppearanceMode(mode: AppearanceMode) {
        scope.launch {
            settingsRepository.setAppearance(mode)
            uiState.update { it.copy(appearanceMode = mode) }
        }
    }

    fun setReduceTransparency(enabled: Boolean) {
        scope.launch {
            settingsRepository.setReduceTransparency(enabled)
            uiState.update { it.copy(reduceTransparency = enabled) }
        }
    }

    fun setReduceMotion(enabled: Boolean) {
        scope.launch {
            settingsRepository.setReduceMotion(enabled)
            uiState.update { it.copy(reduceMotion = enabled) }
        }
    }

    fun setAccentPalette(palette: StudioAccentPalette) {
        scope.launch {
            settingsRepository.setAccentPalette(palette)
            uiState.update { it.copy(accentPalette = palette) }
        }
    }

    fun setDynamicArtworkTint(enabled: Boolean) {
        scope.launch {
            settingsRepository.setDynamicArtworkTint(enabled)
            uiState.update { it.copy(dynamicArtworkTint = enabled) }
            refreshDynamicArtworkAccent()
        }
    }

    fun updateCustomization(transform: (StudioCustomizationConfig) -> StudioCustomizationConfig) {
        val next = transform(uiState.value.customizationConfig).let { cfg ->
            cfg.copy(
                exportMusicFolderTemplate = cfg.exportMusicFolderTemplate,
                exportMoviesFolderTemplate = cfg.exportMoviesFolderTemplate
            )
        }
        uiState.update { it.copy(customizationConfig = next) }
        scope.launch {
            settingsRepository.updateCustomization { next }
        }
    }

    fun setCustomAccentHex(argb: Long?) {
        uiState.update { it.copy(customizationConfig = it.customizationConfig.copy(customAccentHex = argb)) }
        scope.launch {
            settingsRepository.setCustomAccentHex(argb)
        }
    }

    fun saveExportFolderTemplates(musicTemplate: String, moviesTemplate: String) {
        val safeMusic = ExportFolderSanitizer.sanitizeTemplate(
            musicTemplate,
            StudioCustomizationConfig.DEFAULT_MUSIC_FOLDER
        )
        val safeMovies = ExportFolderSanitizer.sanitizeTemplate(
            moviesTemplate,
            StudioCustomizationConfig.DEFAULT_MOVIES_FOLDER
        )
        updateCustomization {
            it.copy(
                exportMusicFolderTemplate = safeMusic,
                exportMoviesFolderTemplate = safeMovies
            )
        }
        emitToast("Export folders saved.")
    }

    fun saveShowNotesTemplate(template: String) {
        updateCustomization { it.copy(showNotesTemplate = template) }
        emitToast("Show Notes template saved.")
    }

    fun saveAudiogramBrandTemplate(
        name: String,
        aspect: AudiogramAspect,
        includeCaptions: Boolean,
        styleConfig: AudiogramStyleConfig
    ) {
        val cleanName = name.trim().take(48)
        if (cleanName.isEmpty()) return
        val newTpl = AudiogramBrandTemplate(
            name = cleanName,
            aspect = aspect,
            includeCaptions = includeCaptions,
            styleConfig = styleConfig.copy(backgroundImagePath = null)
        )
        val updated = listOf(newTpl) + uiState.value.audiogramTemplates.filterNot {
            it.name.equals(cleanName, ignoreCase = true)
        }
        uiState.update { it.copy(audiogramTemplates = updated) }
        scope.launch { settingsRepository.setAudiogramTemplates(updated) }
        emitToast("Saved brand template \"$cleanName\".")
    }

    fun deleteAudiogramBrandTemplate(id: String) {
        val updated = uiState.value.audiogramTemplates.filterNot { it.id == id }
        uiState.update { it.copy(audiogramTemplates = updated) }
        scope.launch { settingsRepository.setAudiogramTemplates(updated) }
        emitToast("Brand template removed.")
    }

    fun saveCustomEqPreset(name: String, state: EqualizerState = uiState.value.equalizerState) {
        val cleanName = name.trim().take(40)
        if (cleanName.isEmpty()) return
        val preset = CustomEqPreset(
            name = cleanName,
            bandLevels = state.bandLevels,
            bandQFactors = state.bandQFactors,
            bandFilterTypes = state.bandFilterTypes,
            bassBoostStrength = state.bassBoostStrength,
            vocalEnhancer = state.vocalEnhancer
        )
        val updated = listOf(preset) + uiState.value.customEqPresets.filterNot {
            it.name.equals(cleanName, ignoreCase = true)
        }
        uiState.update { it.copy(customEqPresets = updated) }
        scope.launch { settingsRepository.setCustomEqPresets(updated) }
        emitToast("Saved EQ preset \"$cleanName\".")
    }

    fun deleteCustomEqPreset(id: String) {
        val updated = uiState.value.customEqPresets.filterNot { it.id == id }
        uiState.update { it.copy(customEqPresets = updated) }
        scope.launch { settingsRepository.setCustomEqPresets(updated) }
        emitToast("EQ preset deleted.")
    }

    fun applyCustomEqPreset(preset: CustomEqPreset) {
        updateEqualizerState(preset.toEqualizerState(enabled = true))
        emitToast("Applied EQ preset \"${preset.name}\".")
    }

    fun dismissOnboarding() {
        scope.launch {
            settingsRepository.setOnboardingDismissed(true)
            uiState.update { it.copy(onboardingDismissed = true) }
        }
    }

    fun requestOpenRecorderFromShortcut() {
        uiState.update { it.copy(pendingOpenRecorderShortcut = true, activeTab = Tab.CONVERT) }
    }

    fun consumeOpenRecorderShortcut() {
        uiState.update { it.copy(pendingOpenRecorderShortcut = false) }
    }

    fun setDefaultPreset(preset: Preset) {
        scope.launch {
            settingsRepository.setDefaultPreset(preset.name)
            uiState.update { state ->
                state.copy(
                    defaultPreset = preset,
                    globalOptions = state.globalOptions.copy(preset = preset)
                )
            }
        }
    }

    fun setDefaultFormat(format: OutputFormat) {
        scope.launch {
            settingsRepository.setDefaultFormat(format)
            uiState.update { state ->
                state.copy(
                    defaultFormat = format,
                    globalOptions = state.globalOptions.copy(format = format)
                )
            }
        }
    }

    fun setNamingTemplate(template: String) {
        scope.launch {
            settingsRepository.setNamingTemplate(template)
            uiState.update { state ->
                state.copy(
                    namingTemplate = template,
                    globalOptions = state.globalOptions.copy(namingTemplate = template)
                )
            }
        }
    }

    fun setCaptureWorkflowMode(mode: CaptureWorkflowMode) {
        scope.launch {
            settingsRepository.setCaptureWorkflowMode(mode)
            uiState.update { it.copy(captureWorkflowMode = mode) }
        }
    }

    fun setShareWorkflowMode(mode: ShareWorkflowMode) {
        scope.launch {
            settingsRepository.setShareWorkflowMode(mode)
            uiState.update { it.copy(shareWorkflowMode = mode) }
        }
    }
}
