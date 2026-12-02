package com.example.cloud

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.PlaylistWithTracks
import com.example.data.SettingsRepository
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.ui.theme.StudioAccentPalette
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CloudStreamState<out T> {
    data object Loading : CloudStreamState<Nothing>
    data class Success<T>(val data: T) : CloudStreamState<T>
    data class Error(val message: String) : CloudStreamState<Nothing>
}

data class CloudSyncSnapshot(
    val profile: CloudUserProfile? = null,
    val tracks: List<CloudTrack> = emptyList(),
    val playlists: List<CloudPlaylist> = emptyList(),
    val bookmarks: List<CloudBookmark> = emptyList()
)

data class CloudSyncStatus(
    val isSyncing: Boolean = false,
    val lastSyncedMs: Long = 0L,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class CloudSyncViewModel(
    private val repository: CloudSyncRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _syncStatus = MutableStateFlow(CloudSyncStatus())
    val syncStatus: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

    val cloudSnapshot: StateFlow<CloudStreamState<CloudSyncSnapshot>> = combine(
        repository.observeUserProfile(currentUserId),
        repository.observeTracks(currentUserId),
        repository.observePlaylists(currentUserId),
        repository.observeBookmarks(currentUserId)
    ) { profile, tracks, playlists, bookmarks ->
        CloudSyncSnapshot(
            profile = profile,
            tracks = tracks,
            playlists = playlists,
            bookmarks = bookmarks
        )
    }
        .map<CloudSyncSnapshot, CloudStreamState<CloudSyncSnapshot>> { CloudStreamState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Cloud sync stream error", rootError)
            ErrorLogManager.recordNonFatal(
                tag = "cloud_sync_stream",
                throwable = rootError,
                title = "Cloud Sync Listener Error",
                message = rootError.message ?: "Unable to connect to Cloud Sync",
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("stage" to "snapshot_listener")
            )
            emit(CloudStreamState.Error(rootError.message ?: "Unable to connect to Cloud Sync"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CloudStreamState.Loading
        )

    fun syncNow(
        displayName: String,
        audioRepository: AudioRepository,
        settingsRepository: SettingsRepository,
        accentPalette: StudioAccentPalette,
        dynamicArtworkTint: Boolean,
        defaultFormat: OutputFormat,
        defaultPreset: Preset,
        onCompleteMessage: (String) -> Unit
    ) {
        if (_syncStatus.value.isSyncing) return
        ErrorLogManager.recordBreadcrumb("Settings", "Started manual Cloud Sync")
        viewModelScope.launch {
            _syncStatus.update { it.copy(isSyncing = true, errorMessage = null, statusMessage = "Syncing library...") }
            try {
                // 1. Push profile preferences
                repository.upsertUserProfile(
                    CloudUserProfile(
                        userId = currentUserId,
                        displayName = displayName,
                        accentTheme = accentPalette.name,
                        dynamicArtworkTint = dynamicArtworkTint,
                        defaultFormat = defaultFormat.name,
                        defaultPreset = defaultPreset.name
                    )
                ).getOrThrow()

                val localRecords = audioRepository.getAllRecordsSnapshot()
                val localPlaylists = audioRepository.playlistsWithTracks.first()
                val localBookmarks = audioRepository.getAllBookmarksSnapshot()
                val currentCloud = (cloudSnapshot.value as? CloudStreamState.Success)?.data ?: CloudSyncSnapshot()

                // 2. Push local tracks
                val syncIdByLocalId = mutableMapOf<Long, String>()
                var pushedTracks = 0
                for (rec in localRecords) {
                    val syncId = sanitizeFirestoreId(rec.effectiveSyncId())
                    syncIdByLocalId[rec.id] = syncId
                    val cloudMatch = currentCloud.tracks.firstOrNull { it.id == syncId }
                    val cloudUpdatedMs = cloudMatch?.updatedAt?.toDate()?.time ?: 0L

                    if (cloudMatch != null && cloudUpdatedMs > rec.updatedAtMs + 2000L) {
                        // Cloud copy is newer: pull metadata, AI insights, transcripts, lyrics into Room
                        audioRepository.updateRecord(
                            rec.copy(
                                title = cloudMatch.title.ifBlank { rec.title },
                                artist = cloudMatch.artist.ifBlank { rec.artist },
                                album = cloudMatch.album,
                                genre = cloudMatch.genre.ifBlank { rec.genre },
                                collectionName = cloudMatch.collectionName,
                                favorite = cloudMatch.favorite,
                                smartTags = cloudMatch.smartTags.joinToString(", "),
                                aiSummary = cloudMatch.aiSummary,
                                transcriptText = cloudMatch.transcriptText,
                                lyricsText = cloudMatch.lyricsText,
                                syncId = syncId,
                                updatedAtMs = cloudUpdatedMs
                            )
                        )
                    } else {
                        repository.upsertTrack(
                            syncId,
                            CloudTrack(
                                userId = currentUserId,
                                title = rec.title,
                                artist = rec.artist,
                                album = rec.album,
                                genre = rec.genre,
                                collectionName = rec.collectionName,
                                format = rec.format,
                                bitrateKbps = rec.bitrateKbps.toLong(),
                                sampleRateHz = rec.sampleRateHz.toLong(),
                                channels = rec.channels.toLong(),
                                durationMs = rec.durationMs,
                                fileSizeBytes = rec.fileSizeBytes,
                                favorite = rec.favorite,
                                smartTags = rec.smartTagList,
                                aiSummary = rec.aiSummary,
                                transcriptText = rec.transcriptText,
                                lyricsText = rec.lyricsText,
                                outputFileName = rec.outputFileName
                            )
                        ).getOrThrow()
                        pushedTracks++
                    }
                }

                // 3. Push local playlists
                var pushedPlaylists = 0
                for (plWithTracks: PlaylistWithTracks in localPlaylists) {
                    val pl = plWithTracks.playlist
                    val plSyncId = sanitizeFirestoreId(pl.effectiveSyncId())
                    val trackIds = plWithTracks.tracks.map { sanitizeFirestoreId(it.effectiveSyncId()) }
                    repository.upsertPlaylist(
                        plSyncId,
                        CloudPlaylist(
                            userId = currentUserId,
                            name = pl.name,
                            description = pl.description,
                            accentHex = pl.accentHex,
                            trackSyncIds = trackIds
                        )
                    ).getOrThrow()
                    pushedPlaylists++
                }

                // 4. Pull remote playlists whose referenced local tracks exist on this device
                val localBySyncId = localRecords.associateBy { sanitizeFirestoreId(it.effectiveSyncId()) }
                val existingPlSyncIds = localPlaylists.map { sanitizeFirestoreId(it.playlist.effectiveSyncId()) }.toSet()
                for (remotePl in currentCloud.playlists) {
                    if (remotePl.id !in existingPlSyncIds) {
                        val matchedTrackIds = remotePl.trackSyncIds.mapNotNull { localBySyncId[it]?.id }
                        if (matchedTrackIds.isNotEmpty() || remotePl.trackSyncIds.isEmpty()) {
                            audioRepository.createPlaylist(
                                name = remotePl.name,
                                description = remotePl.description,
                                accentHex = remotePl.accentHex,
                                initialTrackIds = matchedTrackIds
                            )
                        }
                    }
                }

                // 5. Push bookmarks
                for (bm in localBookmarks) {
                    val trackSync = syncIdByLocalId[bm.recordId] ?: continue
                    val bmSyncId = sanitizeFirestoreId(bm.effectiveSyncId(trackSync))
                    repository.upsertBookmark(
                        bmSyncId,
                        CloudBookmark(
                            userId = currentUserId,
                            trackSyncId = trackSync,
                            positionMs = bm.positionMs,
                            label = bm.label
                        )
                    ).getOrThrow()
                }

                val now = System.currentTimeMillis()
                settingsRepository.setLastCloudSyncMs(now)
                val summary = "Synced $pushedTracks track${if (pushedTracks == 1) "" else "s"} & $pushedPlaylists playlist${if (pushedPlaylists == 1) "" else "s"}"
                _syncStatus.update {
                    it.copy(
                        isSyncing = false,
                        lastSyncedMs = now,
                        statusMessage = summary,
                        errorMessage = null
                    )
                }
                onCompleteMessage(summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Cloud sync failed", e)
                ErrorLogManager.recordNonFatal(
                    tag = "cloud_sync_push",
                    throwable = e,
                    title = "Cloud Sync Failed",
                    message = e.localizedMessage ?: "Cloud sync failed.",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("stage" to "sync_now")
                )
                val err = e.localizedMessage ?: "Cloud sync failed."
                _syncStatus.update { it.copy(isSyncing = false, errorMessage = err, statusMessage = null) }
                onCompleteMessage("Sync error: $err")
            }
        }
    }

    private companion object {
        const val TAG = "CloudSyncVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
