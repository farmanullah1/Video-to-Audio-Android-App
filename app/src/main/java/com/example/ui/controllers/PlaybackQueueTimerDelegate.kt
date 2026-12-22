package com.example.ui.controllers

import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.PlaylistWithTracks
import com.example.data.SettingsRepository
import com.example.ui.PlaybackQueueHelper
import com.example.ui.RepeatMode
import com.example.ui.StudioUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class PlaybackQueueTimerDelegate(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val libraryRecords: StateFlow<List<AudioEntity>>,
    private val audioRepository: AudioRepository,
    private val settingsRepository: SettingsRepository,
    private val emitToast: (String, Boolean) -> Unit,
    private val onStartPlayRecord: (AudioEntity) -> Unit,
    private val onPausePlayback: () -> Unit,
    private val onSeekPlayback: (Float) -> Unit,
    private val onSyncPlaybackNotification: () -> Unit,
    private val onSetPlayerVolume: (Float) -> Unit
) {
    private var sleepTimerJob: Job? = null

    fun setQueueSheetVisible(visible: Boolean) {
        if (visible && uiState.value.playbackQueueIds.isEmpty() && libraryRecords.value.isNotEmpty()) {
            val allIds = libraryRecords.value.map { it.id }
            val activeId = uiState.value.currentlyPlayingRecord?.id
            val nextQueue = if (uiState.value.isShuffleEnabled) {
                PlaybackQueueHelper.buildShuffledQueue(allIds, activeId)
            } else {
                allIds
            }
            uiState.update {
                it.copy(
                    baseQueueIds = allIds,
                    playbackQueueIds = nextQueue,
                    showQueueSheet = true
                )
            }
        } else {
            uiState.update { it.copy(showQueueSheet = visible) }
        }
    }

    fun playFromQueue(record: AudioEntity) {
        val shouldUpdateDetail = uiState.value.selectedDetailRecord != null
        onStartPlayRecord(record)
        if (shouldUpdateDetail) {
            uiState.update { it.copy(selectedDetailRecord = record) }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        uiState.update { state ->
            val moved = PlaybackQueueHelper.moveItem(state.playbackQueueIds, fromIndex, toIndex)
            state.copy(
                playbackQueueIds = moved,
                baseQueueIds = if (!state.isShuffleEnabled) moved else state.baseQueueIds
            )
        }
        onSyncPlaybackNotification()
    }

    fun removeFromQueue(recordId: Long) {
        uiState.update { state ->
            if (state.currentlyPlayingRecord?.id == recordId || state.playbackQueueIds.size <= 1) {
                state
            } else {
                state.copy(
                    playbackQueueIds = state.playbackQueueIds.filterNot { it == recordId },
                    baseQueueIds = state.baseQueueIds.filterNot { it == recordId }
                )
            }
        }
        onSyncPlaybackNotification()
    }

    fun playNext(record: AudioEntity) {
        val current = uiState.value.currentlyPlayingRecord
        if (current == null) {
            onStartPlayRecord(record)
            return
        }
        if (current.id == record.id) {
            emitToast("\"${record.title}\" is already playing.", false)
            return
        }
        uiState.update { state ->
            val currentQueue = state.playbackQueueIds.ifEmpty {
                libraryRecords.value.map { it.id }
            }.toMutableList()
            currentQueue.removeAll { it == record.id }
            val activeIdx = currentQueue.indexOf(current.id)
            val insertIdx = if (activeIdx >= 0) activeIdx + 1 else 0
            currentQueue.add(insertIdx.coerceIn(0, currentQueue.size), record.id)
            val nextBase = state.baseQueueIds.ifEmpty { currentQueue }.toMutableList().apply {
                if (record.id !in this) add(record.id)
            }
            state.copy(playbackQueueIds = currentQueue, baseQueueIds = nextBase)
        }
        onSyncPlaybackNotification()
        emitToast("Playing next: ${record.title}", false)
    }

    fun addToPlaybackQueue(record: AudioEntity) {
        val current = uiState.value.currentlyPlayingRecord
        if (current == null) {
            onStartPlayRecord(record)
            return
        }
        uiState.update { state ->
            val currentQueue = state.playbackQueueIds.ifEmpty {
                libraryRecords.value.map { it.id }
            }.toMutableList()
            if (record.id !in currentQueue) {
                currentQueue.add(record.id)
            }
            val nextBase = state.baseQueueIds.ifEmpty { currentQueue }.toMutableList().apply {
                if (record.id !in this) add(record.id)
            }
            state.copy(playbackQueueIds = currentQueue, baseQueueIds = nextBase)
        }
        onSyncPlaybackNotification()
        emitToast("Added to queue: ${record.title}", false)
    }

    fun toggleShuffle() {
        var nextEnabled = false
        uiState.update { state ->
            val records = libraryRecords.value
            val currentBase = state.baseQueueIds.ifEmpty {
                state.playbackQueueIds.ifEmpty { records.map { it.id } }
            }
            val enable = !state.isShuffleEnabled
            nextEnabled = enable
            val nextQueue = if (enable) {
                PlaybackQueueHelper.buildShuffledQueue(
                    allIds = currentBase,
                    activeId = state.currentlyPlayingRecord?.id ?: state.selectedDetailRecord?.id
                )
            } else {
                val validIds = records.map { it.id }.toSet()
                currentBase.filter { it in validIds }.ifEmpty { records.map { it.id } }
            }
            state.copy(
                isShuffleEnabled = enable,
                baseQueueIds = currentBase,
                playbackQueueIds = nextQueue,
                toastMessage = if (enable) "Shuffle enabled." else "Shuffle off."
            )
        }
        scope.launch { settingsRepository.setShuffleEnabled(nextEnabled) }
        onSyncPlaybackNotification()
    }

    fun cycleRepeatMode() {
        var chosenMode = RepeatMode.OFF
        uiState.update { state ->
            val nextMode = when (state.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            chosenMode = nextMode
            val label = when (nextMode) {
                RepeatMode.OFF -> "Repeat off."
                RepeatMode.ALL -> "Repeat all tracks."
                RepeatMode.ONE -> "Repeat current track."
            }
            state.copy(repeatMode = nextMode, toastMessage = label)
        }
        scope.launch { settingsRepository.setRepeatMode(chosenMode) }
        onSyncPlaybackNotification()
    }

    fun toggleAutoPlayNext() {
        var nextAuto = true
        uiState.update { state ->
            val nextVal = !state.autoPlayNext
            nextAuto = nextVal
            state.copy(
                autoPlayNext = nextVal,
                toastMessage = if (nextVal) "Auto-play next enabled." else "Auto-play next paused."
            )
        }
        scope.launch { settingsRepository.setAutoPlayNext(nextAuto) }
    }

    fun applyTrackPrefsOnOpen(record: AudioEntity?) {
        if (record == null) return
        val activePlaying = uiState.value.currentlyPlayingRecord
        if (activePlaying == null || activePlaying.id == record.id) {
            val clampedSpeed = record.playbackSpeed.coerceIn(0.5f, 3.0f)
            val clampedPitch = record.playbackPitch.coerceIn(0.5f, 2.5f)
            val loopStart = record.loopStartMs
            val loopEnd = record.loopEndMs
            val loopValid = loopStart != null && loopEnd != null && loopEnd > loopStart + 200L
            uiState.update {
                it.copy(
                    playbackSpeed = clampedSpeed,
                    playbackPitch = clampedPitch,
                    abLoopStartMs = loopStart,
                    abLoopEndMs = loopEnd,
                    isAbLoopEnabled = loopValid
                )
            }
        }
    }

    fun persistActiveTrackPrefs(targetId: Long? = null) {
        val state = uiState.value
        val record = state.currentlyPlayingRecord ?: state.selectedDetailRecord ?: return
        if (targetId != null && record.id != targetId) return
        val speed = state.playbackSpeed.coerceIn(0.5f, 3.0f)
        val pitch = state.playbackPitch.coerceIn(0.5f, 2.5f)
        val loopStart = state.abLoopStartMs
        val loopEnd = state.abLoopEndMs
        val updated = record.copy(
            playbackSpeed = speed,
            playbackPitch = pitch,
            loopStartMs = loopStart,
            loopEndMs = loopEnd
        )
        uiState.update { st ->
            st.copy(
                selectedDetailRecord = if (st.selectedDetailRecord?.id == record.id) updated else st.selectedDetailRecord,
                currentlyPlayingRecord = if (st.currentlyPlayingRecord?.id == record.id) updated else st.currentlyPlayingRecord
            )
        }
        scope.launch {
            audioRepository.updatePlaybackSettings(
                id = record.id,
                playbackSpeed = speed,
                playbackPitch = pitch,
                loopStartMs = loopStart,
                loopEndMs = loopEnd
            )
        }
    }

    fun setAbLoopStart() {
        val active = uiState.value.currentlyPlayingRecord ?: uiState.value.selectedDetailRecord ?: return
        val pos = uiState.value.currentPositionMs.coerceIn(0L, active.durationMs.coerceAtLeast(0L))
        uiState.update { state ->
            val end = state.abLoopEndMs
            val shouldEnable = end != null && end > pos + 200L
            state.copy(
                abLoopStartMs = pos,
                isAbLoopEnabled = if (end != null && end <= pos + 200L) false else shouldEnable || state.isAbLoopEnabled,
                toastMessage = "Loop Point A set @ ${AudioRepository.formatDuration(pos)}"
            )
        }
        persistActiveTrackPrefs(active.id)
    }

    fun setAbLoopEnd() {
        val active = uiState.value.currentlyPlayingRecord ?: uiState.value.selectedDetailRecord ?: return
        val pos = uiState.value.currentPositionMs.coerceIn(0L, active.durationMs.coerceAtLeast(0L))
        val start = uiState.value.abLoopStartMs ?: 0L
        if (pos <= start + 200L) {
            emitToast("Point B must be after Point A.", false)
            return
        }
        uiState.update {
            it.copy(
                abLoopStartMs = it.abLoopStartMs ?: 0L,
                abLoopEndMs = pos,
                isAbLoopEnabled = true,
                toastMessage = "A–B Loop active: ${AudioRepository.formatDuration(start)} – ${AudioRepository.formatDuration(pos)}"
            )
        }
        persistActiveTrackPrefs(active.id)
    }

    fun toggleAbLoop() {
        val state = uiState.value
        val start = state.abLoopStartMs
        val end = state.abLoopEndMs
        if (start == null || end == null || end <= start + 200L) {
            emitToast("Set both A and B points to loop.", false)
            return
        }
        val next = !state.isAbLoopEnabled
        uiState.update {
            it.copy(
                isAbLoopEnabled = next,
                toastMessage = if (next) "A–B Loop enabled." else "A–B Loop paused."
            )
        }
    }

    fun clearAbLoop() {
        uiState.update {
            it.copy(
                abLoopStartMs = null,
                abLoopEndMs = null,
                isAbLoopEnabled = false
            )
        }
        persistActiveTrackPrefs()
    }

    fun skipToNext(lastPlayedTrackId: Long) {
        val records = libraryRecords.value
        if (records.isEmpty()) return
        val state = uiState.value
        val activeId = state.currentlyPlayingRecord?.id
            ?: state.selectedDetailRecord?.id
            ?: records.firstOrNull { it.id == lastPlayedTrackId }?.id
            ?: records.first().id
        val queueIds = state.playbackQueueIds.ifEmpty { records.map { it.id } }
        val idx = queueIds.indexOf(activeId)
        val nextId = when {
            state.currentlyPlayingRecord == null && state.selectedDetailRecord == null && idx < 0 -> queueIds.first()
            idx in 0 until queueIds.lastIndex -> queueIds[idx + 1]
            state.repeatMode == RepeatMode.ALL && queueIds.isNotEmpty() -> queueIds.first()
            else -> return
        }
        val nextRecord = records.firstOrNull { it.id == nextId } ?: return
        val shouldUpdateDetail = state.selectedDetailRecord?.id == activeId
        onStartPlayRecord(nextRecord)
        if (shouldUpdateDetail) {
            uiState.update { it.copy(selectedDetailRecord = nextRecord) }
        }
    }

    fun skipToPrevious() {
        val state = uiState.value
        if (state.currentlyPlayingRecord != null && state.currentPositionMs > 3000L) {
            onSeekPlayback(0f)
            return
        }
        val records = libraryRecords.value
        if (records.isEmpty()) return
        val activeId = state.currentlyPlayingRecord?.id ?: state.selectedDetailRecord?.id ?: return
        val queueIds = state.playbackQueueIds.ifEmpty { records.map { it.id } }
        val idx = queueIds.indexOf(activeId)
        val prevId = when {
            idx > 0 -> queueIds[idx - 1]
            state.repeatMode == RepeatMode.ALL && queueIds.isNotEmpty() -> queueIds.last()
            else -> return
        }
        val prevRecord = records.firstOrNull { it.id == prevId } ?: return
        val shouldUpdateDetail = state.selectedDetailRecord?.id == activeId
        onStartPlayRecord(prevRecord)
        if (shouldUpdateDetail) {
            uiState.update { it.copy(selectedDetailRecord = prevRecord) }
        }
    }

    fun setSleepTimerDialogVisible(visible: Boolean) {
        uiState.update { it.copy(showSleepTimerDialog = visible) }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        val totalSeconds = minutes * 60L
        uiState.update {
            it.copy(
                sleepTimerRemainingSeconds = totalSeconds,
                showSleepTimerDialog = false,
                toastMessage = "Sleep timer set for $minutes min."
            )
        }

        sleepTimerJob = scope.launch {
            var remaining = totalSeconds
            while (remaining > 0) {
                delay(1000L)
                remaining--
                uiState.update { it.copy(sleepTimerRemainingSeconds = remaining) }

                if (remaining in 1..30) {
                    val fadeFraction = (remaining.toFloat() / 30f).coerceIn(0f, 1f)
                    onSetPlayerVolume(fadeFraction)
                }
            }

            onPausePlayback()
            onSetPlayerVolume(1.0f)

            uiState.update {
                it.copy(
                    sleepTimerRemainingSeconds = null,
                    toastMessage = "Sleep timer expired. Playback paused."
                )
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        onSetPlayerVolume(1.0f)
        uiState.update {
            it.copy(
                sleepTimerRemainingSeconds = null,
                showSleepTimerDialog = false,
                toastMessage = "Sleep timer cancelled."
            )
        }
    }

    fun playPlaylist(
        playlistWithTracks: PlaylistWithTracks,
        onTogglePlayFirst: (AudioEntity) -> Unit
    ) {
        val tracks = playlistWithTracks.tracks
        if (tracks.isEmpty()) {
            emitToast("Playlist has no tracks yet.", false)
            return
        }
        val ids = tracks.map { it.id }
        uiState.update {
            it.copy(
                baseQueueIds = ids,
                playbackQueueIds = if (it.isShuffleEnabled) PlaybackQueueHelper.buildShuffledQueue(ids, ids.first()) else ids
            )
        }
        onTogglePlayFirst(tracks.first())
    }

    fun playTracks(
        tracks: List<AudioEntity>,
        shuffle: Boolean,
        onStartPlay: (AudioEntity) -> Unit
    ) {
        if (tracks.isEmpty()) {
            emitToast("No tracks to play yet.", false)
            return
        }
        val ids = tracks.map { it.id }
        val nextQueue = if (shuffle) {
            PlaybackQueueHelper.buildShuffledQueue(ids, null)
        } else {
            ids
        }
        val firstTrack = tracks.firstOrNull { it.id == nextQueue.firstOrNull() } ?: tracks.first()
        uiState.update {
            it.copy(
                baseQueueIds = ids,
                playbackQueueIds = nextQueue,
                isShuffleEnabled = shuffle
            )
        }
        scope.launch { settingsRepository.setShuffleEnabled(shuffle) }
        onStartPlay(firstTrack)
        onSyncPlaybackNotification()
    }

    fun release() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
    }
}
