package com.example.ui.controllers

import android.app.Application
import android.content.res.Configuration
import com.example.data.AudioEntity
import com.example.data.SettingsRepository
import com.example.service.AudioPlaybackService
import com.example.service.PlaybackBridge
import com.example.ui.RepeatMode
import com.example.ui.StudioUiState
import com.example.ui.components.Tab
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.ArtworkPaletteExtractor
import com.example.widget.StudioWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class PlaybackMediaSessionDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val libraryRecords: StateFlow<List<AudioEntity>>,
    private val settingsRepository: SettingsRepository
) {
    private var dynamicTintJob: Job? = null
    private var pendingWidgetPlaybackAction: Boolean? = null
    var lastPlayedTrackId: Long = -1L

    fun bindPlaybackBridge(
        onTogglePlay: (AudioEntity) -> Unit,
        onSkipNext: () -> Unit,
        onSkipPrevious: () -> Unit,
        onSeekToMs: (Long) -> Unit,
        onStopPlayback: () -> Unit,
        onStartPlayRecord: (AudioEntity) -> Unit
    ) {
        PlaybackBridge.onPlayPause = {
            scope.launch {
                val active = uiState.value.currentlyPlayingRecord
                if (active != null) {
                    onTogglePlay(active)
                } else {
                    val records = libraryRecords.value
                    if (records.isNotEmpty()) {
                        fulfillWidgetPlaybackAction(false, records, onStartPlayRecord)
                    }
                }
            }
        }
        PlaybackBridge.onNext = {
            scope.launch {
                val active = uiState.value.currentlyPlayingRecord
                if (active != null) {
                    onSkipNext()
                } else {
                    val records = libraryRecords.value
                    if (records.isNotEmpty()) {
                        fulfillWidgetPlaybackAction(true, records, onStartPlayRecord)
                    }
                }
            }
        }
        PlaybackBridge.onPrevious = { scope.launch { onSkipPrevious() } }
        PlaybackBridge.onSeekTo = { posMs -> scope.launch { onSeekToMs(posMs) } }
        PlaybackBridge.onStop = { scope.launch { onStopPlayback() } }
    }

    fun onLastPlayedTrackIdChanged(trackId: Long) {
        lastPlayedTrackId = trackId
        val records = libraryRecords.value
        if (records.isNotEmpty() && uiState.value.currentlyPlayingRecord == null) {
            updateIdleWidgetState(records)
        }
    }

    fun onLibraryRecordsChanged(
        records: List<AudioEntity>,
        onStartPlayRecord: (AudioEntity) -> Unit
    ) {
        val playing = uiState.value.currentlyPlayingRecord
        val widgetTrack = playing
            ?: records.firstOrNull { it.id == lastPlayedTrackId }
            ?: records.firstOrNull()
        StudioWidgetProvider.updateWidgetState(
            context = application,
            title = widgetTrack?.title,
            subtitle = widgetTrack?.let { "${it.format.uppercase()} • ${it.artist}" },
            isPlaying = uiState.value.isPlaying && playing != null,
            trackCount = records.size
        )
        val pendingAction = pendingWidgetPlaybackAction
        if (pendingAction != null && records.isNotEmpty()) {
            pendingWidgetPlaybackAction = null
            scope.launch {
                fulfillWidgetPlaybackAction(advanceNext = pendingAction, records = records, onStartPlayRecord = onStartPlayRecord)
            }
        }
    }

    fun requestWidgetPlaybackAction(
        advanceNext: Boolean,
        onStartPlayRecord: (AudioEntity) -> Unit
    ) {
        val records = libraryRecords.value
        if (records.isNotEmpty()) {
            scope.launch {
                fulfillWidgetPlaybackAction(advanceNext = advanceNext, records = records, onStartPlayRecord = onStartPlayRecord)
            }
        } else {
            pendingWidgetPlaybackAction = advanceNext
            uiState.update { it.copy(activeTab = Tab.LIBRARY) }
        }
    }

    private suspend fun fulfillWidgetPlaybackAction(
        advanceNext: Boolean,
        records: List<AudioEntity>,
        onStartPlayRecord: (AudioEntity) -> Unit
    ) {
        if (records.isEmpty()) return
        val resolvedLastId = if (lastPlayedTrackId >= 0L) {
            lastPlayedTrackId
        } else {
            settingsRepository.lastPlayedTrackId.first().also { lastPlayedTrackId = it }
        }
        val lastTrack = records.firstOrNull { it.id == resolvedLastId }
        val target = if (advanceNext) {
            if (lastTrack != null) {
                val idx = records.indexOfFirst { it.id == lastTrack.id }
                records.getOrNull((idx + 1) % records.size) ?: records.first()
            } else {
                records.first()
            }
        } else {
            lastTrack ?: records.first()
        }
        uiState.update {
            it.copy(
                activeTab = Tab.LIBRARY,
                selectedDetailRecord = target
            )
        }
        onStartPlayRecord(target)
    }

    fun unbindPlaybackBridge() {
        PlaybackBridge.onPlayPause = null
        PlaybackBridge.onNext = null
        PlaybackBridge.onPrevious = null
        PlaybackBridge.onSeekTo = null
        PlaybackBridge.onStop = null
    }

    fun updateIdleWidgetState(records: List<AudioEntity> = libraryRecords.value) {
        val lastTrack = records.firstOrNull { it.id == lastPlayedTrackId } ?: records.firstOrNull()
        StudioWidgetProvider.updateWidgetState(
            context = application,
            title = lastTrack?.title,
            subtitle = lastTrack?.let { "${it.format.uppercase()} • ${it.artist}" },
            isPlaying = false,
            trackCount = records.size
        )
    }

    fun syncPlaybackNotification() {
        val state = uiState.value
        val record = state.currentlyPlayingRecord
        if (record == null) {
            AudioPlaybackService.stop(application)
            updateIdleWidgetState()
            refreshDynamicArtworkAccent()
            return
        }
        val queue = state.playbackQueueIds
        val idx = queue.indexOf(record.id)
        val canPrev = idx > 0 || (state.repeatMode == RepeatMode.ALL && queue.size > 1)
        val canNext = idx in 0 until queue.lastIndex || (state.repeatMode == RepeatMode.ALL && queue.size > 1)
        AudioPlaybackService.updatePlayback(
            context = application,
            title = record.title,
            artist = record.artist,
            album = record.album,
            albumArtUri = record.albumArtUri,
            durationMs = record.durationMs,
            positionMs = state.currentPositionMs,
            isPlaying = state.isPlaying,
            canPrev = canPrev,
            canNext = canNext,
            playbackSpeed = state.playbackSpeed
        )
        StudioWidgetProvider.updateWidgetState(
            context = application,
            title = record.title,
            subtitle = "${record.format.uppercase()} • ${record.artist}",
            isPlaying = state.isPlaying,
            trackCount = libraryRecords.value.size
        )
        refreshDynamicArtworkAccent()
    }

    fun refreshDynamicArtworkAccent() {
        val state = uiState.value
        if (!state.dynamicArtworkTint) {
            dynamicTintJob?.cancel()
            uiState.update { it.copy(dynamicArtworkAccent = null) }
            return
        }
        val activeArt = state.selectedDetailRecord?.albumArtUri
            ?: state.currentlyPlayingRecord?.albumArtUri
        if (activeArt.isNullOrBlank()) {
            dynamicTintJob?.cancel()
            uiState.update { it.copy(dynamicArtworkAccent = null) }
            return
        }
        val isDark = resolveIsDarkTheme(state.appearanceMode)
        dynamicTintJob?.cancel()
        dynamicTintJob = scope.launch {
            delay(120L)
            val extracted = ArtworkPaletteExtractor.extractAccent(application, activeArt, isDark)
            uiState.update { it.copy(dynamicArtworkAccent = extracted) }
        }
    }

    fun resolveIsDarkTheme(mode: AppearanceMode): Boolean = when (mode) {
        AppearanceMode.DARK -> true
        AppearanceMode.LIGHT -> false
        AppearanceMode.SYSTEM -> {
            val nightMask = application.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            nightMask == Configuration.UI_MODE_NIGHT_YES
        }
    }

    fun release() {
        unbindPlaybackBridge()
        dynamicTintJob?.cancel()
        dynamicTintJob = null
    }
}
