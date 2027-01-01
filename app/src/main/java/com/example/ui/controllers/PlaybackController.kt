package com.example.ui.controllers

import android.app.Application
import android.media.MediaPlayer
import android.media.PlaybackParams
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.PlaylistWithTracks
import com.example.data.SettingsRepository
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.dsp.AudioEqualizerHelper
import com.example.dsp.EqualizerState
import com.example.dsp.HumNotchPreset
import com.example.dsp.PlaybackSpectrumFeed
import com.example.service.AudioPlaybackService
import com.example.ui.PlaybackQueueHelper
import com.example.ui.RepeatMode
import com.example.ui.StudioUiState
import com.example.ui.theme.AppearanceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class PlaybackController(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val libraryRecords: StateFlow<List<AudioEntity>>,
    private val audioRepository: AudioRepository,
    private val settingsRepository: SettingsRepository,
    private val emitToast: (String, Boolean) -> Unit
) {
    private val spectrumFeed = PlaybackSpectrumFeed()

    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    @Volatile
    private var fadingOutPlayer: MediaPlayer? = null

    @Volatile
    private var isPlayerPrepared: Boolean = false

    @Volatile
    private var playbackGeneration: Long = 0L

    private var playbackTickerJob: Job? = null
    private var crossfadeJob: Job? = null
    private var crossfadeTriggeredForGen: Long = -1L
    private var tickerPhaseRad = 0.0

    private val mediaSessionDelegate = PlaybackMediaSessionDelegate(
        application = application,
        scope = scope,
        uiState = uiState,
        libraryRecords = libraryRecords,
        settingsRepository = settingsRepository
    )

    private val queueTimerDelegate = PlaybackQueueTimerDelegate(
        scope = scope,
        uiState = uiState,
        libraryRecords = libraryRecords,
        audioRepository = audioRepository,
        settingsRepository = settingsRepository,
        emitToast = emitToast,
        onStartPlayRecord = { startPlayRecord(it) },
        onPausePlayback = { pausePlayback() },
        onSeekPlayback = { seekPlayback(it) },
        onSyncPlaybackNotification = { syncPlaybackNotification() },
        onSetPlayerVolume = { vol -> runCatching { mediaPlayer?.setVolume(vol, vol) } }
    )

    private val effectsDelegate = PlaybackEffectsDelegate(
        scope = scope,
        uiState = uiState,
        settingsRepository = settingsRepository,
        spectrumFeed = spectrumFeed,
        getMediaPlayer = { mediaPlayer },
        isPrepared = { isPlayerPrepared },
        emitToast = emitToast,
        persistActiveTrackPrefs = { queueTimerDelegate.persistActiveTrackPrefs() }
    )

    fun bindPlaybackBridge() = mediaSessionDelegate.bindPlaybackBridge(
        onTogglePlay = ::togglePlayRecord,
        onSkipNext = ::skipToNext,
        onSkipPrevious = ::skipToPrevious,
        onSeekToMs = ::seekToMs,
        onStopPlayback = { stopPlayback() },
        onStartPlayRecord = { startPlayRecord(it) }
    )

    fun onLastPlayedTrackIdChanged(trackId: Long) = mediaSessionDelegate.onLastPlayedTrackIdChanged(trackId)
    fun onLibraryRecordsChanged(records: List<AudioEntity>) =
        mediaSessionDelegate.onLibraryRecordsChanged(records) { startPlayRecord(it) }
    fun requestWidgetPlaybackAction(advanceNext: Boolean) =
        mediaSessionDelegate.requestWidgetPlaybackAction(advanceNext) { startPlayRecord(it) }
    fun requestWidgetPreviousAction() =
        mediaSessionDelegate.requestWidgetPreviousAction { startPlayRecord(it) }
    fun refreshDynamicArtworkAccent() = mediaSessionDelegate.refreshDynamicArtworkAccent()
    fun resolveIsDarkTheme(mode: AppearanceMode): Boolean = mediaSessionDelegate.resolveIsDarkTheme(mode)
    fun syncPlaybackNotification() = mediaSessionDelegate.syncPlaybackNotification()
    fun unbindPlaybackBridge() = mediaSessionDelegate.unbindPlaybackBridge()

    fun onEqualizerStateCollected(eq: EqualizerState) = effectsDelegate.onEqualizerStateCollected(eq)
    fun onFftCalibrationCollected(calibration: com.example.dsp.FftCalibration) =
        effectsDelegate.onFftCalibrationCollected(calibration)
    fun updateFftCalibration(calibration: com.example.dsp.FftCalibration) =
        effectsDelegate.updateFftCalibration(calibration)
    fun setMasteringCompress(enabled: Boolean) = effectsDelegate.setMasteringCompress(enabled)
    fun setMasteringVocalRemover(enabled: Boolean) = effectsDelegate.setMasteringVocalRemover(enabled)
    fun setMasteringVocalRemoverStrength(strength: Float) =
        effectsDelegate.setMasteringVocalRemoverStrength(strength)
    fun setHumNotchPreset(preset: HumNotchPreset) = effectsDelegate.setHumNotchPreset(preset)
    fun toggleMasteringBypass() = effectsDelegate.toggleMasteringBypass()
    fun snapAbLoopToBpm(bpm: Int) = effectsDelegate.snapAbLoopToBpm(bpm)
    fun setEqualizerSheetVisible(visible: Boolean) = effectsDelegate.setEqualizerSheetVisible(visible)
    fun updateEqualizerState(state: EqualizerState) = effectsDelegate.updateEqualizerState(state)

    fun togglePlayRecord(record: AudioEntity) {
        if (uiState.value.currentlyPlayingRecord?.id == record.id) {
            if (uiState.value.isPlaying) pausePlayback() else resumePlayback()
        } else {
            startPlayRecord(record)
        }
    }

    fun setQueueSheetVisible(visible: Boolean) = queueTimerDelegate.setQueueSheetVisible(visible)
    fun playFromQueue(record: AudioEntity) = queueTimerDelegate.playFromQueue(record)
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = queueTimerDelegate.moveQueueItem(fromIndex, toIndex)
    fun removeFromQueue(recordId: Long) = queueTimerDelegate.removeFromQueue(recordId)
    fun playNext(record: AudioEntity) = queueTimerDelegate.playNext(record)
    fun addToPlaybackQueue(record: AudioEntity) = queueTimerDelegate.addToPlaybackQueue(record)
    fun toggleShuffle() = queueTimerDelegate.toggleShuffle()
    fun cycleRepeatMode() = queueTimerDelegate.cycleRepeatMode()
    fun toggleAutoPlayNext() = queueTimerDelegate.toggleAutoPlayNext()
    fun applyTrackPrefsOnOpen(record: AudioEntity?) = queueTimerDelegate.applyTrackPrefsOnOpen(record)
    fun setAbLoopStart() = queueTimerDelegate.setAbLoopStart()
    fun setAbLoopEnd() = queueTimerDelegate.setAbLoopEnd()
    fun toggleAbLoop() = queueTimerDelegate.toggleAbLoop()
    fun clearAbLoop() = queueTimerDelegate.clearAbLoop()
    fun skipToNext() = queueTimerDelegate.skipToNext(mediaSessionDelegate.lastPlayedTrackId)
    fun skipToPrevious() = queueTimerDelegate.skipToPrevious()
    fun setSleepTimerDialogVisible(visible: Boolean) = queueTimerDelegate.setSleepTimerDialogVisible(visible)
    fun startSleepTimer(minutes: Int) = queueTimerDelegate.startSleepTimer(minutes)
    fun cancelSleepTimer() = queueTimerDelegate.cancelSleepTimer()
    fun playPlaylist(playlistWithTracks: PlaylistWithTracks) =
        queueTimerDelegate.playPlaylist(playlistWithTracks, ::togglePlayRecord)
    fun playTracks(tracks: List<AudioEntity>, shuffle: Boolean) =
        queueTimerDelegate.playTracks(tracks, shuffle) { startPlayRecord(it) }

    fun toggleTrimPreview(record: AudioEntity, startMs: Long, endMs: Long) {
        val state = uiState.value
        if (state.trimPreviewActive && state.currentlyPlayingRecord?.id == record.id && state.isPlaying) {
            stopTrimPreview()
            return
        }
        val clampedStart = startMs.coerceIn(0L, record.durationMs.coerceAtLeast(0L))
        val clampedEnd = endMs.coerceIn(clampedStart + 300L, record.durationMs.coerceAtLeast(clampedStart + 300L))
        uiState.update {
            it.copy(
                trimPreviewActive = true,
                trimPreviewStartMs = clampedStart,
                trimPreviewEndMs = clampedEnd
            )
        }
        startPlayRecord(record, initialPositionMs = clampedStart, keepTrimPreview = true)
    }

    fun stopTrimPreview() {
        if (uiState.value.trimPreviewActive) {
            uiState.update { it.copy(trimPreviewActive = false) }
            pausePlayback()
        }
    }

    private fun applySpeedAndPitch(player: MediaPlayer, speed: Float, pitch: Float) {
        runCatching {
            player.playbackParams = PlaybackParams().setSpeed(speed).setPitch(pitch)
        }
    }

    private fun startPlayRecord(
        record: AudioEntity,
        initialPositionMs: Long = 0L,
        keepTrimPreview: Boolean = false,
        useCrossfade: Boolean = false
    ) {
        val isSwitchingTrack = uiState.value.currentlyPlayingRecord?.id != record.id
        val fadeDurationSec = if (useCrossfade && isSwitchingTrack && !keepTrimPreview) {
            uiState.value.customizationConfig.clampedCrossfadeSec
        } else 0
        val oldPlayerToFade = if (fadeDurationSec > 0 && isPlayerPrepared && mediaPlayer != null) {
            val prev = mediaPlayer
            mediaPlayer = null
            playbackTickerJob?.cancel()
            playbackTickerJob = null
            runCatching { prev?.setOnCompletionListener(null) }
            runCatching { prev?.setOnErrorListener(null) }
            releaseFadingPlayer()
            fadingOutPlayer = prev
            prev
        } else {
            stopPlayback(clearTrimPreview = !keepTrimPreview)
            null
        }
        val gen = ++playbackGeneration
        crossfadeTriggeredForGen = -1L
        val file = File(record.filePath)
        if (!file.exists()) {
            uiState.update {
                it.copy(
                    trimPreviewActive = false,
                    toastMessage = "Audio file is missing on device storage."
                )
            }
            return
        }

        val records = libraryRecords.value
        val stateBefore = uiState.value
        val baseQueue = stateBefore.baseQueueIds.ifEmpty { records.map { it.id }.ifEmpty { listOf(record.id) } }
        val activeQueue = if (stateBefore.playbackQueueIds.contains(record.id)) {
            stateBefore.playbackQueueIds
        } else if (stateBefore.isShuffleEnabled) {
            PlaybackQueueHelper.buildShuffledQueue(baseQueue, record.id)
        } else {
            baseQueue
        }

        val savedResumeMs = if (initialPositionMs == 0L && !keepTrimPreview && isSwitchingTrack && record.durationMs > 10_000L) {
            val saved = stateBefore.trackPositionsMs[record.id] ?: 0L
            if (saved in 5_000L until (record.durationMs * 0.95).toLong()) saved else 0L
        } else {
            initialPositionMs
        }
        val clampedInitial = savedResumeMs.coerceIn(0L, record.durationMs.coerceAtLeast(0L))
        val initialProgress = if (record.durationMs > 0L) {
            (clampedInitial.toFloat() / record.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

        val nextSpeed = if (isSwitchingTrack) {
            if (kotlin.math.abs(record.playbackSpeed - 1.0f) < 0.01f) {
                stateBefore.customizationConfig.clampedDefaultSpeed
            } else {
                record.playbackSpeed.coerceIn(0.5f, 3.0f)
            }
        } else stateBefore.playbackSpeed
        val nextPitch = if (isSwitchingTrack) record.playbackPitch.coerceIn(0.5f, 2.5f) else stateBefore.playbackPitch
        val nextLoopA = if (isSwitchingTrack) record.loopStartMs else stateBefore.abLoopStartMs
        val nextLoopB = if (isSwitchingTrack) record.loopEndMs else stateBefore.abLoopEndMs
        val nextLoopEnabled = if (isSwitchingTrack) {
            nextLoopA != null && nextLoopB != null && nextLoopB > nextLoopA + 200L
        } else stateBefore.isAbLoopEnabled

        uiState.update {
            it.copy(
                currentlyPlayingRecord = record,
                baseQueueIds = baseQueue,
                playbackQueueIds = activeQueue,
                isPlaying = false,
                playbackProgress = initialProgress,
                currentPositionMs = clampedInitial,
                playbackSpeed = nextSpeed,
                playbackPitch = nextPitch,
                abLoopStartMs = nextLoopA,
                abLoopEndMs = nextLoopB,
                isAbLoopEnabled = nextLoopEnabled,
                trimPreviewActive = keepTrimPreview && it.trimPreviewActive
            )
        }

        try {
            val player = MediaPlayer()
            mediaPlayer = player
            player.setDataSource(record.filePath)
            player.setOnErrorListener { mp, what, extra ->
                if (gen != playbackGeneration) {
                    runCatching { mp.release() }
                    return@setOnErrorListener true
                }
                uiState.update {
                    it.copy(
                        isPlaying = false,
                        trimPreviewActive = false,
                        toastMessage = "Playback error ($what/$extra). File may use an unsupported codec."
                    )
                }
                stopPlayback()
                true
            }
            player.setOnCompletionListener { mp ->
                if (gen != playbackGeneration) return@setOnCompletionListener
                handleTrackCompletion(mp, record, gen)
            }
            player.setOnPreparedListener { mp ->
                if (gen != playbackGeneration || mediaPlayer !== mp) {
                    runCatching { mp.release() }
                    return@setOnPreparedListener
                }
                onPlayerPrepared(mp, record, clampedInitial, gen, oldPlayerToFade, fadeDurationSec)
            }
            player.prepareAsync()
        } catch (e: Exception) {
            ErrorLogManager.recordNonFatal(
                tag = "audio_playback_start",
                throwable = e,
                title = "Audio Playback Start Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("format" to record.format)
            )
            stopPlayback()
            uiState.update {
                it.copy(toastMessage = "Unable to play audio: ${e.localizedMessage ?: "Unsupported format"}")
            }
        }
    }

    private fun handleTrackCompletion(mp: MediaPlayer, record: AudioEntity, gen: Long) {
        val currentState = uiState.value
        if (currentState.trimPreviewActive) {
            runCatching {
                mp.seekTo(currentState.trimPreviewStartMs.toInt())
                mp.start()
            }
            return
        }
        if (currentState.repeatMode == RepeatMode.ONE) {
            runCatching {
                mp.seekTo(0)
                mp.start()
            }
            syncPlaybackNotification()
            return
        }
        persistResumePosition(record, 0L)
        val queue = currentState.playbackQueueIds
        val currentIdx = queue.indexOf(record.id)
        val nextId = if (currentState.autoPlayNext) {
            when {
                currentIdx in 0 until queue.lastIndex -> queue[currentIdx + 1]
                currentState.repeatMode == RepeatMode.ALL && queue.isNotEmpty() -> queue.first()
                else -> null
            }
        } else null
        val nextRecord = nextId?.let { id -> libraryRecords.value.firstOrNull { it.id == id } }
        if (nextRecord != null) {
            val updateDetail = currentState.selectedDetailRecord?.id == record.id
            scope.launch {
                if (gen != playbackGeneration) return@launch
                startPlayRecord(nextRecord)
                if (updateDetail) {
                    uiState.update { it.copy(selectedDetailRecord = nextRecord) }
                }
            }
        } else {
            uiState.update { it.copy(isPlaying = false, playbackProgress = 0f, currentPositionMs = 0L) }
            syncPlaybackNotification()
        }
    }

    private fun onPlayerPrepared(
        mp: MediaPlayer,
        record: AudioEntity,
        initialPositionMs: Long,
        gen: Long,
        oldPlayerToFade: MediaPlayer? = null,
        fadeDurationSec: Int = 0
    ) {
        try {
            val seekTarget = initialPositionMs.coerceIn(0L, record.durationMs.coerceAtLeast(0L))
            if (seekTarget > 0L) mp.seekTo(seekTarget.toInt())
            val latest = uiState.value
            if (latest.playbackSpeed != 1.0f || latest.playbackPitch != 1.0f) {
                applySpeedAndPitch(mp, latest.playbackSpeed, latest.playbackPitch)
            }
            val effectiveEq = if (latest.masteringBypassActive) {
                latest.equalizerState.copy(isEnabled = false, bassBoostStrength = 0, vocalEnhancer = false)
            } else latest.equalizerState
            val effectiveComp = if (latest.masteringBypassActive) false else latest.masteringCompress
            runCatching { AudioEqualizerHelper.attach(mp, effectiveEq, effectiveComp) }
            spectrumFeed.attach(application, mp.audioSessionId) { bands ->
                if (gen == playbackGeneration) uiState.update { it.copy(spectrumBands = bands) }
            }
            isPlayerPrepared = true
            if (oldPlayerToFade != null && fadeDurationSec > 0) {
                runCatching { mp.setVolume(0.05f, 0.05f) }
                mp.start()
                startCrossfadeRamp(oldPlayerToFade, mp, fadeDurationSec * 1000L, gen)
            } else {
                releaseFadingPlayer()
                runCatching { mp.setVolume(1f, 1f) }
                mp.start()
            }
            uiState.update { it.copy(isPlaying = true) }
            mediaSessionDelegate.lastPlayedTrackId = record.id
            scope.launch { settingsRepository.setLastPlayedTrackId(record.id) }
            syncPlaybackNotification()
            startProgressTicker(record.durationMs)
        } catch (e: Exception) {
            releaseFadingPlayer()
            ErrorLogManager.recordNonFatal(
                tag = "audio_playback_prepared",
                throwable = e,
                title = "Audio Playback Start Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("format" to record.format)
            )
            stopPlayback()
            uiState.update {
                it.copy(toastMessage = "Unable to play audio: ${e.localizedMessage ?: "Unsupported format"}")
            }
        }
    }

    private fun startCrossfadeRamp(
        oldPlayer: MediaPlayer,
        newPlayer: MediaPlayer,
        durationMs: Long,
        gen: Long
    ) {
        crossfadeJob?.cancel()
        val steps = 20
        val stepDelay = (durationMs / steps).coerceAtLeast(40L)
        crossfadeJob = scope.launch {
            for (step in 1..steps) {
                if (gen != playbackGeneration) break
                val t = step.toFloat() / steps.toFloat()
                runCatching { newPlayer.setVolume(t, t) }
                runCatching { oldPlayer.setVolume((1f - t).coerceAtLeast(0f), (1f - t).coerceAtLeast(0f)) }
                delay(stepDelay)
            }
            runCatching { newPlayer.setVolume(1f, 1f) }
            releaseFadingPlayer()
        }
    }

    private fun releaseFadingPlayer() {
        crossfadeJob?.cancel()
        crossfadeJob = null
        val old = fadingOutPlayer
        fadingOutPlayer = null
        if (old != null) {
            runCatching { if (old.isPlaying) old.stop() }
            runCatching { old.release() }
        }
    }

    private fun persistResumePosition(record: AudioEntity?, posMs: Long) {
        if (record == null || record.durationMs <= 10_000L) return
        val normalized = if (posMs in 5_000L until (record.durationMs * 0.95).toLong()) posMs else 0L
        scope.launch { settingsRepository.setTrackPositionMs(record.id, normalized) }
    }

    fun pausePlayback() {
        val currentRec = uiState.value.currentlyPlayingRecord
        val currentPos = if (isPlayerPrepared) {
            runCatching { mediaPlayer?.currentPosition?.toLong() ?: uiState.value.currentPositionMs }
                .getOrDefault(uiState.value.currentPositionMs)
        } else {
            uiState.value.currentPositionMs
        }
        persistResumePosition(currentRec, currentPos)
        if (isPlayerPrepared) {
            runCatching { if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause() }
        }
        uiState.update {
            it.copy(
                isPlaying = false,
                trimPreviewActive = false,
                spectrumBands = List(PlaybackSpectrumFeed.DEFAULT_BAND_COUNT) { 0.08f }
            )
        }
        syncPlaybackNotification()
    }

    private fun resumePlayback() {
        val player = mediaPlayer
        if (player == null || !isPlayerPrepared) {
            uiState.value.currentlyPlayingRecord?.let { startPlayRecord(it) }
            return
        }
        try {
            player.start()
            val st = uiState.value
            if (st.playbackSpeed != 1.0f || st.playbackPitch != 1.0f) {
                applySpeedAndPitch(player, st.playbackSpeed, st.playbackPitch)
            }
            uiState.update { it.copy(isPlaying = true) }
            syncPlaybackNotification()
            uiState.value.currentlyPlayingRecord?.let { startProgressTicker(it.durationMs) }
        } catch (e: Exception) {
            ErrorLogManager.recordNonFatal(
                tag = "audio_playback_resume",
                throwable = e,
                title = "Playback Resume Failed",
                severity = ErrorSeverity.WARNING
            )
            stopPlayback()
            uiState.update { it.copy(toastMessage = "Could not resume playback.") }
        }
    }

    fun seekPlayback(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        val player = mediaPlayer
        val activeRecord = uiState.value.currentlyPlayingRecord
        if (player == null || activeRecord == null || !isPlayerPrepared) {
            val detailRecord = activeRecord ?: uiState.value.selectedDetailRecord ?: return
            startPlayRecord(detailRecord, initialPositionMs = (detailRecord.durationMs * clamped).toLong())
            return
        }
        val targetPos = (activeRecord.durationMs * clamped).toInt()
        runCatching {
            player.seekTo(targetPos)
            uiState.update { it.copy(playbackProgress = clamped, currentPositionMs = targetPos.toLong()) }
            syncPlaybackNotification()
        }.onFailure {
            uiState.update { it.copy(toastMessage = "Unable to seek to selected position.") }
        }
    }

    private fun seekToMs(posMs: Long) {
        val activeRecord = uiState.value.currentlyPlayingRecord ?: return
        val fraction = if (activeRecord.durationMs > 0L) {
            (posMs.toFloat() / activeRecord.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
        seekPlayback(fraction)
    }

    fun scrubAudition(fraction: Float) = effectsDelegate.scrubAudition(fraction)
    fun endScrubAudition() = effectsDelegate.endScrubAudition()

    fun skipPlayback(deltaMs: Long) {
        val player = mediaPlayer ?: return
        if (!isPlayerPrepared) return
        val record = uiState.value.currentlyPlayingRecord ?: return
        runCatching {
            val target = (player.currentPosition.toLong() + deltaMs).coerceIn(0L, record.durationMs)
            player.seekTo(target.toInt())
            val fraction = if (record.durationMs > 0) target.toFloat() / record.durationMs.toFloat() else 0f
            uiState.update { it.copy(currentPositionMs = target, playbackProgress = fraction) }
            syncPlaybackNotification()
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        uiState.update { it.copy(playbackSpeed = speed) }
        if (isPlayerPrepared) {
            mediaPlayer?.let { player ->
                if (runCatching { player.isPlaying }.getOrDefault(false)) {
                    applySpeedAndPitch(player, speed, uiState.value.playbackPitch)
                }
            }
        }
        queueTimerDelegate.persistActiveTrackPrefs()
        syncPlaybackNotification()
    }

    fun setPlaybackPitch(pitch: Float) {
        uiState.update { it.copy(playbackPitch = pitch) }
        if (isPlayerPrepared) {
            mediaPlayer?.let { player ->
                if (runCatching { player.isPlaying }.getOrDefault(false)) {
                    applySpeedAndPitch(player, uiState.value.playbackSpeed, pitch)
                }
            }
        }
        queueTimerDelegate.persistActiveTrackPrefs()
    }

    fun stopPlayback(clearTrimPreview: Boolean = true) {
        val activeRec = uiState.value.currentlyPlayingRecord
        if (activeRec != null && isPlayerPrepared && !uiState.value.trimPreviewActive) {
            val pos = runCatching { mediaPlayer?.currentPosition?.toLong() ?: uiState.value.currentPositionMs }
                .getOrDefault(uiState.value.currentPositionMs)
            persistResumePosition(activeRec, pos)
        }
        playbackGeneration++
        isPlayerPrepared = false
        playbackTickerJob?.cancel()
        playbackTickerJob = null
        releaseFadingPlayer()
        effectsDelegate.cancelScrub()
        spectrumFeed.release()
        runCatching { AudioEqualizerHelper.release() }
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching { player.setOnPreparedListener(null) }
            runCatching { player.setOnCompletionListener(null) }
            runCatching { player.setOnErrorListener(null) }
            runCatching { if (player.isPlaying) player.stop() }
            runCatching { player.release() }
        }
        uiState.update {
            it.copy(
                currentlyPlayingRecord = null,
                isPlaying = false,
                playbackProgress = 0f,
                currentPositionMs = 0L,
                spectrumBands = List(PlaybackSpectrumFeed.DEFAULT_BAND_COUNT) { 0.08f },
                trimPreviewActive = if (clearTrimPreview) false else it.trimPreviewActive
            )
        }
        AudioPlaybackService.stop(application)
        mediaSessionDelegate.updateIdleWidgetState()
        refreshDynamicArtworkAccent()
    }

    private fun startProgressTicker(totalDurationMs: Long) {
        playbackTickerJob?.cancel()
        playbackTickerJob = scope.launch {
            while (uiState.value.isPlaying && mediaPlayer != null) {
                tickerPhaseRad = (tickerPhaseRad + 0.45) % (2.0 * Math.PI)
                val current = runCatching { mediaPlayer?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
                val state = uiState.value
                val activeWaveform = state.currentlyPlayingRecord?.waveformList.orEmpty()
                val abStart = state.abLoopStartMs
                val abEnd = state.abLoopEndMs
                val loopTargetMs = when {
                    state.trimPreviewActive && current >= state.trimPreviewEndMs ->
                        state.trimPreviewStartMs.coerceIn(0L, totalDurationMs)
                    state.isAbLoopEnabled && abStart != null && abEnd != null && abEnd > abStart + 200L && current >= abEnd ->
                        abStart.coerceIn(0L, totalDurationMs)
                    else -> null
                }
                val displayPosMs = if (loopTargetMs != null) {
                    runCatching { mediaPlayer?.seekTo(loopTargetMs.toInt()) }
                    loopTargetMs
                } else current
                val progress = if (totalDurationMs > 0) {
                    (displayPosMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val nextBands = if (spectrumFeed.isLiveFftActive) state.spectrumBands else {
                    PlaybackSpectrumFeed.sampleWaveformBands(
                        waveform = activeWaveform,
                        progress = progress,
                        isPlaying = true,
                        phaseRad = tickerPhaseRad,
                        calibration = state.fftCalibration,
                        prevBands = state.spectrumBands
                    )
                }
                uiState.update {
                    it.copy(playbackProgress = progress, currentPositionMs = displayPosMs, spectrumBands = nextBands)
                }
                // Trigger dual-player crossfade near track end when enabled
                val fadeSec = state.customizationConfig.clampedCrossfadeSec
                val activeRec = state.currentlyPlayingRecord
                if (fadeSec > 0 && activeRec != null && totalDurationMs > (fadeSec + 2) * 1000L &&
                    state.autoPlayNext && !state.trimPreviewActive && !state.isAbLoopEnabled &&
                    state.repeatMode != RepeatMode.ONE && crossfadeTriggeredForGen != playbackGeneration
                ) {
                    val remainingMs = totalDurationMs - displayPosMs
                    if (remainingMs in 300L..(fadeSec * 1000L)) {
                        val queue = state.playbackQueueIds
                        val idx = queue.indexOf(activeRec.id)
                        val nextId = when {
                            idx in 0 until queue.lastIndex -> queue[idx + 1]
                            state.repeatMode == RepeatMode.ALL && queue.size > 1 -> queue.first()
                            else -> null
                        }
                        val nextRecord = nextId?.let { id -> libraryRecords.value.firstOrNull { it.id == id } }
                        if (nextRecord != null && nextRecord.id != activeRec.id && File(nextRecord.filePath).exists()) {
                            crossfadeTriggeredForGen = playbackGeneration
                            val updateDetail = state.selectedDetailRecord?.id == activeRec.id
                            startPlayRecord(nextRecord, useCrossfade = true)
                            if (updateDetail) {
                                uiState.update { it.copy(selectedDetailRecord = nextRecord) }
                            }
                            return@launch
                        }
                    }
                }
                delay(100)
            }
        }
    }

    fun release() {
        mediaSessionDelegate.release()
        queueTimerDelegate.release()
        spectrumFeed.release()
        stopPlayback()
        AudioPlaybackService.stop(application)
    }
}
