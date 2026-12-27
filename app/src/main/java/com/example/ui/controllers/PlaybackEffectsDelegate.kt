package com.example.ui.controllers

import android.media.MediaPlayer
import android.os.SystemClock
import com.example.data.SettingsRepository
import com.example.dsp.AudioEqualizerHelper
import com.example.dsp.EqualizerState
import com.example.dsp.FftCalibration
import com.example.dsp.HumNotchPreset
import com.example.dsp.PlaybackSpectrumFeed
import com.example.dsp.TapTempoMath
import com.example.ui.StudioUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Handles live audio mastering effects (EQ, compressor, vocal remover strength, hum notch preset,
 * A/B bypass), FFT calibration, scrub auditioning, and BPM beat-grid loop snapping.
 */
internal class PlaybackEffectsDelegate(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val settingsRepository: SettingsRepository,
    private val spectrumFeed: PlaybackSpectrumFeed,
    private val getMediaPlayer: () -> MediaPlayer?,
    private val isPrepared: () -> Boolean,
    private val emitToast: (String, Boolean) -> Unit,
    private val persistActiveTrackPrefs: () -> Unit
) {
    private var scrubAuditionPauseJob: Job? = null
    private var lastScrubAuditionAtMs: Long = 0L
    private var scrubWasPlayingBeforeDrag: Boolean? = null

    fun onEqualizerStateCollected(eq: EqualizerState) {
        uiState.update { it.copy(equalizerState = eq) }
        reapplyLiveMastering()
    }

    fun onFftCalibrationCollected(calibration: FftCalibration) {
        val clamped = calibration.clamped()
        uiState.update { it.copy(fftCalibration = clamped) }
        spectrumFeed.updateCalibration(clamped)
    }

    fun updateFftCalibration(calibration: FftCalibration) {
        val clamped = calibration.clamped()
        uiState.update { it.copy(fftCalibration = clamped) }
        spectrumFeed.updateCalibration(clamped)
        scope.launch { settingsRepository.setFftCalibration(clamped) }
    }

    fun setMasteringCompress(enabled: Boolean) {
        uiState.update { it.copy(masteringCompress = enabled) }
        reapplyLiveMastering()
    }

    fun setMasteringVocalRemover(enabled: Boolean) {
        uiState.update { it.copy(masteringVocalRemover = enabled) }
    }

    fun setMasteringVocalRemoverStrength(strength: Float) {
        uiState.update { it.copy(masteringVocalRemoverStrength = strength.coerceIn(0.2f, 1.0f)) }
    }

    fun setHumNotchPreset(preset: HumNotchPreset) {
        uiState.update { it.copy(humNotchPreset = preset) }
    }

    fun toggleMasteringBypass() {
        val next = !uiState.value.masteringBypassActive
        uiState.update { it.copy(masteringBypassActive = next) }
        reapplyLiveMastering()
    }

    fun reapplyLiveMastering() {
        val state = uiState.value
        val player = getMediaPlayer()
        if (player != null && isPrepared()) {
            val effectiveEq = if (state.masteringBypassActive) {
                state.equalizerState.copy(isEnabled = false, bassBoostStrength = 0, vocalEnhancer = false)
            } else {
                state.equalizerState
            }
            val effectiveComp = if (state.masteringBypassActive) false else state.masteringCompress
            runCatching { AudioEqualizerHelper.attach(player, effectiveEq, effectiveComp) }
        }
    }

    fun setEqualizerSheetVisible(visible: Boolean) {
        uiState.update { it.copy(showEqualizerSheet = visible) }
    }

    fun updateEqualizerState(state: EqualizerState) {
        uiState.update { it.copy(equalizerState = state, masteringBypassActive = false) }
        reapplyLiveMastering()
        scope.launch { settingsRepository.setEqualizerState(state) }
    }

    fun snapAbLoopToBpm(bpm: Int) {
        val state = uiState.value
        val record = state.currentlyPlayingRecord ?: state.selectedDetailRecord ?: run {
            emitToast("Start playback first to snap a loop to $bpm BPM.", false)
            return
        }
        val anchor = if (state.currentlyPlayingRecord?.id == record.id) state.currentPositionMs else 0L
        val (startMs, endMs) = TapTempoMath.alignedLoopRange(
            anchorMs = anchor,
            bpm = bpm,
            bars = 2,
            durationMs = record.durationMs
        )
        uiState.update {
            it.copy(
                abLoopStartMs = startMs,
                abLoopEndMs = endMs,
                isAbLoopEnabled = endMs > startMs + 200L
            )
        }
        persistActiveTrackPrefs()
        val sSec = String.format(java.util.Locale.US, "%.1f", startMs / 1000f)
        val eSec = String.format(java.util.Locale.US, "%.1f", endMs / 1000f)
        emitToast("Snapped 2-bar loop at $bpm BPM (${sSec}s–${eSec}s).", false)
    }

    fun scrubAudition(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val record = uiState.value.currentlyPlayingRecord ?: return
        val player = getMediaPlayer() ?: return
        if (!isPrepared()) return
        val targetPosMs = (record.durationMs * clamped).toLong()
        uiState.update { it.copy(playbackProgress = clamped, currentPositionMs = targetPosMs) }

        val now = SystemClock.elapsedRealtime()
        if (now - lastScrubAuditionAtMs < 130L) return
        lastScrubAuditionAtMs = now

        if (scrubWasPlayingBeforeDrag == null) {
            scrubWasPlayingBeforeDrag = runCatching { player.isPlaying }.getOrDefault(false)
        }
        runCatching {
            player.seekTo(targetPosMs.toInt())
            if (!player.isPlaying) player.start()
        }
        scrubAuditionPauseJob?.cancel()
        scrubAuditionPauseJob = scope.launch {
            delay(140L)
            if (scrubWasPlayingBeforeDrag == false && isPrepared()) {
                runCatching { if (getMediaPlayer()?.isPlaying == true) getMediaPlayer()?.pause() }
            }
        }
    }

    fun endScrubAudition() {
        scrubAuditionPauseJob?.cancel()
        scrubAuditionPauseJob = null
        val wasPlaying = scrubWasPlayingBeforeDrag
        scrubWasPlayingBeforeDrag = null
        if (wasPlaying != null && isPrepared()) {
            runCatching {
                val player = getMediaPlayer() ?: return@runCatching
                if (wasPlaying && !player.isPlaying) {
                    player.start()
                } else if (!wasPlaying && player.isPlaying) {
                    player.pause()
                }
            }
        }
    }

    fun cancelScrub() {
        scrubAuditionPauseJob?.cancel()
        scrubAuditionPauseJob = null
        scrubWasPlayingBeforeDrag = null
    }
}
