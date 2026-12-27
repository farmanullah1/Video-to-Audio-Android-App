package com.example.ui.controllers

import com.example.data.SettingsRepository
import com.example.domain.CustomStudioPreset
import com.example.domain.Preset
import com.example.domain.PresetBundleCodec
import com.example.dsp.EqualizerState
import com.example.ui.StudioUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Manages user-defined custom Studio presets (save, delete, apply, JSON bundle merge).
 */
internal class CustomPresetDelegate(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val settingsRepository: SettingsRepository,
    private val onUserEditedGlobalOptions: () -> Unit,
    private val updateEqualizerState: (EqualizerState) -> Unit
) {

    fun setCustomPresetsSheetVisible(visible: Boolean) {
        uiState.update { it.copy(showCustomPresetsSheet = visible) }
    }

    fun saveCurrentAsCustomPreset(name: String) {
        val trimmed = name.trim().take(60)
        if (trimmed.isEmpty()) return
        val s = uiState.value
        val opt = s.globalOptions
        val eq = s.equalizerState
        val newPreset = CustomStudioPreset(
            name = trimmed,
            format = opt.format,
            bitrateKbps = opt.bitrateKbps,
            sampleRateHz = opt.sampleRateHz,
            channels = opt.channels,
            normalizeLoudness = opt.normalizeLoudness,
            targetLufs = if (opt.preset == Preset.CLEAN_PODCAST) -16.0 else -14.0,
            noiseReduction = opt.noiseReduction,
            trimSilence = opt.trimSilence,
            compressDynamics = s.masteringCompress,
            vocalRemover = s.masteringVocalRemover,
            eqEnabled = eq.isEnabled,
            eqBands = eq.bandLevels,
            eqQFactors = eq.bandQFactors,
            eqFilterTypes = eq.bandFilterTypes,
            bassBoostStrength = eq.bassBoostStrength,
            vocalEnhancer = eq.vocalEnhancer
        )
        val updated = listOf(newPreset) + s.customPresets
        uiState.update { it.copy(customPresets = updated, toastMessage = "Saved preset '$trimmed'.") }
        scope.launch { settingsRepository.setCustomPresets(updated) }
    }

    fun deleteCustomPreset(presetId: String) {
        val updated = uiState.value.customPresets.filterNot { it.id == presetId }
        uiState.update { it.copy(customPresets = updated, toastMessage = "Preset deleted.") }
        scope.launch { settingsRepository.setCustomPresets(updated) }
    }

    fun applyCustomPreset(preset: CustomStudioPreset) {
        onUserEditedGlobalOptions()
        val newEq = EqualizerState(
            isEnabled = preset.eqEnabled,
            presetName = preset.name,
            bandLevels = preset.eqBands,
            bassBoostStrength = preset.bassBoostStrength,
            vocalEnhancer = preset.vocalEnhancer,
            bandQFactors = preset.eqQFactors,
            bandFilterTypes = preset.eqFilterTypes
        )
        uiState.update { state ->
            state.copy(
                globalOptions = state.globalOptions.copy(
                    format = preset.format,
                    bitrateKbps = preset.bitrateKbps,
                    sampleRateHz = preset.sampleRateHz,
                    channels = preset.channels,
                    normalizeLoudness = preset.normalizeLoudness,
                    noiseReduction = preset.noiseReduction,
                    trimSilence = preset.trimSilence
                ),
                masteringCompress = preset.compressDynamics,
                masteringVocalRemover = preset.vocalRemover,
                toastMessage = "Applied preset '${preset.name}'."
            )
        }
        updateEqualizerState(newEq)
    }

    fun mergeImportedPresets(incoming: List<CustomStudioPreset>) {
        if (incoming.isEmpty()) return
        val merged = PresetBundleCodec.mergePresets(uiState.value.customPresets, incoming)
        uiState.update {
            it.copy(customPresets = merged, toastMessage = "Imported ${incoming.size} preset(s).")
        }
        scope.launch { settingsRepository.setCustomPresets(merged) }
    }
}
