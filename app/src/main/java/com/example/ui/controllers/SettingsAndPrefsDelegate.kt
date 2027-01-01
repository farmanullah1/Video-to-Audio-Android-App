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
        uiState.update {
            it.copy(
                customizationConfig = it.customizationConfig.copy(
                    customAccentHex = argb,
                    activeWorkspaceProfileId = null
                )
            )
        }
        scope.launch {
            settingsRepository.setCustomAccentHex(argb)
        }
    }

    fun setSecondaryAccentHex(argb: Long?) {
        updateCustomization { it.copy(secondaryAccentHex = argb, activeWorkspaceProfileId = null) }
    }

    fun resetCustomizationSection(section: com.example.domain.CustomizationSection) {
        updateCustomization { current ->
            com.example.domain.StudioCustomizationResets.resetSection(current, section)
                .copy(activeWorkspaceProfileId = null)
        }
        emitToast("${section.label} reset to defaults.")
    }

    fun resetAllCustomizations() {
        val def = StudioCustomizationConfig()
        uiState.update { it.copy(customizationConfig = def) }
        scope.launch {
            settingsRepository.updateCustomization { def }
        }
        emitToast("All customizations reset to defaults.")
    }

    fun applyWorkspaceProfile(profile: com.example.domain.WorkspaceProfile) {
        val target = profile.configSnapshot.copy(
            activeWorkspaceProfileId = profile.id,
            lastActiveTab = uiState.value.customizationConfig.lastActiveTab,
            showNotesTemplate = uiState.value.customizationConfig.showNotesTemplate
        )
        uiState.update { it.copy(customizationConfig = target) }
        scope.launch {
            settingsRepository.updateCustomization { target }
        }
        emitToast("Applied profile \"${profile.name}\".")
    }

    fun saveWorkspaceProfile(name: String, description: String = "Custom workspace setup") {
        val cleanName = name.trim().take(32)
        if (cleanName.isEmpty()) return
        val existing = uiState.value.workspaceProfiles
        if (existing.size >= com.example.domain.WorkspaceProfilesCatalog.MAX_CUSTOM_PROFILES &&
            existing.none { it.name.equals(cleanName, ignoreCase = true) }
        ) {
            emitToast("Maximum of ${com.example.domain.WorkspaceProfilesCatalog.MAX_CUSTOM_PROFILES} custom profiles reached.")
            return
        }
        val cfg = uiState.value.customizationConfig
        val id = "profile_${System.currentTimeMillis()}"
        val profile = com.example.domain.WorkspaceProfile(
            id = id,
            name = cleanName,
            description = description.trim().take(80).ifBlank { "Custom workspace setup" },
            isBuiltIn = false,
            accentPreviewHex = cfg.customAccentHex ?: 0xFFFFBE1AL,
            secondaryPreviewHex = cfg.secondaryAccentHex ?: cfg.customAccentHex ?: 0xFF0A84FFL,
            configSnapshot = cfg.copy(activeWorkspaceProfileId = id),
            updatedAtMs = System.currentTimeMillis()
        )
        val updated = listOf(profile) + existing.filterNot { it.name.equals(cleanName, ignoreCase = true) }
        uiState.update {
            it.copy(
                workspaceProfiles = updated,
                customizationConfig = cfg.copy(activeWorkspaceProfileId = id)
            )
        }
        scope.launch {
            settingsRepository.setWorkspaceProfiles(updated)
            settingsRepository.updateCustomization { it.copy(activeWorkspaceProfileId = id) }
        }
        emitToast("Saved profile \"$cleanName\".")
    }

    fun renameWorkspaceProfile(id: String, newName: String) {
        val cleanName = newName.trim().take(32)
        if (cleanName.isEmpty()) return
        val updated = uiState.value.workspaceProfiles.map { p ->
            if (p.id == id && !p.isBuiltIn) p.copy(name = cleanName, updatedAtMs = System.currentTimeMillis()) else p
        }
        uiState.update { it.copy(workspaceProfiles = updated) }
        scope.launch { settingsRepository.setWorkspaceProfiles(updated) }
        emitToast("Renamed profile to \"$cleanName\".")
    }

    fun duplicateWorkspaceProfile(profile: com.example.domain.WorkspaceProfile) {
        val existing = uiState.value.workspaceProfiles
        if (existing.size >= com.example.domain.WorkspaceProfilesCatalog.MAX_CUSTOM_PROFILES) {
            emitToast("Maximum of ${com.example.domain.WorkspaceProfilesCatalog.MAX_CUSTOM_PROFILES} custom profiles reached.")
            return
        }
        val copyName = "${profile.name} Copy".take(32)
        val newId = "profile_${System.currentTimeMillis()}"
        val duplicated = profile.copy(
            id = newId,
            name = copyName,
            isBuiltIn = false,
            configSnapshot = profile.configSnapshot.copy(activeWorkspaceProfileId = newId),
            updatedAtMs = System.currentTimeMillis()
        )
        val updated = listOf(duplicated) + existing
        uiState.update { it.copy(workspaceProfiles = updated) }
        scope.launch { settingsRepository.setWorkspaceProfiles(updated) }
        emitToast("Duplicated \"$copyName\".")
    }

    fun deleteWorkspaceProfile(id: String) {
        val updated = uiState.value.workspaceProfiles.filterNot { it.id == id }
        val activeCleared = uiState.value.customizationConfig.activeWorkspaceProfileId == id
        uiState.update { state ->
            state.copy(
                workspaceProfiles = updated,
                customizationConfig = if (activeCleared) {
                    state.customizationConfig.copy(activeWorkspaceProfileId = null)
                } else state.customizationConfig
            )
        }
        scope.launch {
            settingsRepository.setWorkspaceProfiles(updated)
            if (activeCleared) {
                settingsRepository.updateCustomization { it.copy(activeWorkspaceProfileId = null) }
            }
        }
        emitToast("Profile deleted.")
    }

    fun importCustomizationJson(rawJson: String): Result<com.example.domain.StudioCustomizationImportResult> {
        val parsed = com.example.domain.StudioCustomizationJsonCodec.decodePresetJson(rawJson)
        parsed.onSuccess { result ->
            val applied = result.config.copy(
                activeWorkspaceProfileId = null,
                lastActiveTab = uiState.value.customizationConfig.lastActiveTab,
                showNotesTemplate = uiState.value.customizationConfig.showNotesTemplate
            )
            uiState.update { it.copy(customizationConfig = applied) }
            scope.launch {
                settingsRepository.updateCustomization { applied }
            }
            emitToast("Imported \"${result.profileName}\".")
        }.onFailure { err ->
            emitToast(err.message ?: "Invalid customization JSON preset.")
        }
        return parsed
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
