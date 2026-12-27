package com.example.ui.controllers

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CoverHistoryEntry
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.domain.BatchCleanupPreviewItem
import com.example.export.AudioTagger
import com.example.export.LocalWifiServer
import com.example.export.RingtoneAssigner
import com.example.export.ZipPackager
import com.example.ui.ErrorBannerState
import com.example.ui.StudioUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

internal class ExportShareAndCoverDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val libraryRecords: StateFlow<List<AudioEntity>>,
    private val db: AppDatabase,
    private val audioRepository: AudioRepository,
    private val wifiServer: LocalWifiServer,
    private val refreshDynamicArtworkAccent: () -> Unit,
    private val syncPlaybackNotification: () -> Unit,
    private val emitToast: (String, Boolean) -> Unit
) {
    private val coverDelegate = ExportCoverArtDelegate(
        application = application,
        scope = scope,
        uiState = uiState,
        db = db,
        audioRepository = audioRepository,
        refreshDynamicArtworkAccent = refreshDynamicArtworkAccent,
        syncPlaybackNotification = syncPlaybackNotification,
        emitToast = emitToast
    )

    fun readCoverBytes(artUri: String?): ByteArray? = coverDelegate.readCoverBytes(artUri)

    fun startWifiShare(record: AudioEntity) {
        ErrorLogManager.recordBreadcrumb("TrackDetail", "Started local Wi-Fi share")
        val file = File(record.filePath)
        if (!file.exists()) {
            ErrorLogManager.recordNonFatal(
                tag = "wifi_share",
                title = "Wi-Fi Share Source Missing",
                message = "Audio file missing on device.",
                severity = ErrorSeverity.WARNING,
                contextMap = mapOf("format" to record.format)
            )
            uiState.update { it.copy(toastMessage = "Audio file missing on device.") }
            return
        }
        wifiServer.start(
            record = record,
            onStarted = { session ->
                uiState.update {
                    it.copy(
                        wifiShareUrl = session.baseUrl,
                        wifiShareQrUrl = session.qrUrl,
                        wifiSharePin = session.pin,
                        wifiSharingRecord = record
                    )
                }
            },
            onIdleTimeout = {
                uiState.update {
                    it.copy(
                        wifiShareUrl = null,
                        wifiShareQrUrl = null,
                        wifiSharePin = null,
                        wifiSharingRecord = null,
                        toastMessage = "Wi-Fi transfer stopped after 5 minutes of inactivity."
                    )
                }
            },
            onError = { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "wifi_share",
                    title = "Wi-Fi Share Server Error",
                    message = err,
                    severity = ErrorSeverity.ERROR
                )
                uiState.update {
                    it.copy(
                        errorBanner = ErrorBannerState("Wi-Fi Share Unavailable", err),
                        toastMessage = "Wi-Fi Share unavailable: $err"
                    )
                }
            }
        )
    }

    fun stopWifiShare() {
        if (wifiServer.isRunning || uiState.value.wifiShareUrl != null) {
            wifiServer.stop()
            uiState.update {
                it.copy(
                    wifiShareUrl = null,
                    wifiShareQrUrl = null,
                    wifiSharePin = null,
                    wifiSharingRecord = null
                )
            }
        }
    }

    fun getZipBundleIntent(
        record: AudioEntity,
        chapters: List<com.example.dsp.ChapterMarker> = emptyList(),
        onReady: (Intent) -> Unit
    ) {
        scope.launch {
            val result = ZipPackager.createBundle(application, record, chapters)
            result.onSuccess { uri ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "${record.title} (Complete Audio Bundle)")
                    putExtra(Intent.EXTRA_TEXT, "Audio + Lyrics + Transcript archive from Video to Audio Tool")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                onReady(intent)
            }.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "zip_bundle",
                    throwable = err,
                    title = "ZIP Bundle Creation Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("format" to record.format)
                )
                uiState.update {
                    it.copy(toastMessage = "Failed to create ZIP: ${err.localizedMessage ?: "Unknown error"}")
                }
            }
        }
    }

    fun getBatchZipBundleIntent(ids: Set<Long>, onReady: (Intent) -> Unit) {
        if (ids.isEmpty()) return
        val targets = libraryRecords.value.filter { it.id in ids }
        scope.launch {
            val result = ZipPackager.createBatchBundle(application, targets)
            result.onSuccess { uri ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Video to Audio Tool (${targets.size} tracks)")
                    putExtra(Intent.EXTRA_TEXT, "Batch audio archive from Video to Audio Tool")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                onReady(intent)
            }.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "zip_batch_bundle",
                    throwable = err,
                    title = "Batch ZIP Creation Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("trackCount" to targets.size.toString())
                )
                uiState.update {
                    it.copy(toastMessage = "Batch ZIP failed: ${err.localizedMessage ?: "Unknown error"}")
                }
            }
        }
    }

    fun updateMetadata(
        id: Long,
        title: String,
        artist: String,
        album: String,
        genre: String,
        collectionName: String = ""
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            emitToast("Title cannot be empty.", false)
            return
        }
        scope.launch {
            val record = db.audioRecordDao().getRecordById(id) ?: return@launch
            val cleanArtist = artist.trim().ifEmpty { "Video to Audio Tool" }
            val cleanAlbum = album.trim()
            val cleanGenre = genre.trim().ifEmpty { "General" }
            val cleanCollection = collectionName.trim()
            val coverBytes = withContext(Dispatchers.IO) { readCoverBytes(record.albumArtUri) }
            val audioFile = File(record.filePath)
            withContext(Dispatchers.IO) {
                AudioTagger.writeTags(
                    file = audioFile,
                    formatExt = record.format,
                    title = cleanTitle,
                    artist = cleanArtist,
                    album = cleanAlbum,
                    genre = cleanGenre,
                    year = record.year,
                    coverBytes = coverBytes
                )
            }
            val updatedSize = if (audioFile.exists()) audioFile.length() else record.fileSizeBytes
            val updated = record.copy(
                title = cleanTitle,
                artist = cleanArtist,
                album = cleanAlbum,
                genre = cleanGenre,
                collectionName = cleanCollection,
                fileSizeBytes = updatedSize
            )
            audioRepository.updateRecord(updated)
            uiState.update { state ->
                state.copy(
                    selectedDetailRecord = if (state.selectedDetailRecord?.id == id) updated else state.selectedDetailRecord,
                    currentlyPlayingRecord = if (state.currentlyPlayingRecord?.id == id) updated else state.currentlyPlayingRecord
                )
            }
            if (uiState.value.currentlyPlayingRecord?.id == id) {
                syncPlaybackNotification()
            }
            emitToast("Metadata tags embedded & saved.", false)
        }
    }

    fun batchUpdateCollectionAndTags(
        ids: Set<Long>,
        collectionName: String,
        artist: String,
        album: String,
        genre: String
    ) {
        if (ids.isEmpty()) return
        scope.launch {
            val cleanCollection = collectionName.trim()
            val cleanArtist = artist.trim()
            val cleanAlbum = album.trim()
            val cleanGenre = genre.trim()

            if (cleanCollection.isNotEmpty()) {
                audioRepository.updateCollectionBatch(ids, cleanCollection)
            }
            val targets = libraryRecords.value.filter { it.id in ids }
            withContext(Dispatchers.IO) {
                targets.forEach { record ->
                    val nextArtist = cleanArtist.ifEmpty { record.artist }
                    val nextAlbum = cleanAlbum.ifEmpty { record.album }
                    val nextGenre = cleanGenre.ifEmpty { record.genre }
                    val nextCollection = cleanCollection.ifEmpty { record.collectionName }
                    val coverBytes = readCoverBytes(record.albumArtUri)
                    val file = File(record.filePath)
                    if (cleanArtist.isNotEmpty() || cleanAlbum.isNotEmpty() || cleanGenre.isNotEmpty()) {
                        AudioTagger.writeTags(
                            file = file,
                            formatExt = record.format,
                            title = record.title,
                            artist = nextArtist,
                            album = nextAlbum,
                            genre = nextGenre,
                            year = record.year,
                            coverBytes = coverBytes
                        )
                    }
                    audioRepository.updateRecord(
                        record.copy(
                            artist = nextArtist,
                            album = nextAlbum,
                            genre = nextGenre,
                            collectionName = nextCollection,
                            fileSizeBytes = if (file.exists()) file.length() else record.fileSizeBytes
                        )
                    )
                }
            }
            emitToast("Updated ${targets.size} track${if (targets.size == 1) "" else "s"}.", false)
        }
    }

    fun batchApplyMetadataCleanup(items: List<BatchCleanupPreviewItem>) {
        val changed = items.filter { it.hasChanged }
        if (changed.isEmpty()) return
        scope.launch {
            var updatedCount = 0
            val byId = changed.associateBy { it.recordId }
            val targets = libraryRecords.value.filter { it.id in byId.keys }
            val updatedMap = mutableMapOf<Long, AudioEntity>()
            withContext(Dispatchers.IO) {
                targets.forEach { record ->
                    val item = byId[record.id] ?: return@forEach
                    val cleanTitle = item.newTitle.trim().ifEmpty { record.title }
                    val cleanArtist = item.newArtist.trim().ifEmpty { record.artist }
                    val cleanAlbum = item.newAlbum.trim()
                    val cleanGenre = item.newGenre.trim().ifEmpty { record.genre }
                    val cleanCollection = item.newCollection.trim()
                    val coverBytes = readCoverBytes(record.albumArtUri)
                    val file = File(record.filePath)
                    if (file.exists()) {
                        AudioTagger.writeTags(
                            file = file,
                            formatExt = record.format,
                            title = cleanTitle,
                            artist = cleanArtist,
                            album = cleanAlbum,
                            genre = cleanGenre,
                            year = record.year,
                            coverBytes = coverBytes
                        )
                    }
                    val updated = record.copy(
                        title = cleanTitle,
                        artist = cleanArtist,
                        album = cleanAlbum,
                        genre = cleanGenre,
                        collectionName = cleanCollection,
                        fileSizeBytes = if (file.exists()) file.length() else record.fileSizeBytes
                    )
                    audioRepository.updateRecord(updated)
                    updatedMap[record.id] = updated
                    updatedCount++
                }
            }
            if (updatedMap.isNotEmpty()) {
                uiState.update { state ->
                    state.copy(
                        selectedDetailRecord = state.selectedDetailRecord?.let { updatedMap[it.id] ?: it },
                        currentlyPlayingRecord = state.currentlyPlayingRecord?.let { updatedMap[it.id] ?: it }
                    )
                }
                if (uiState.value.currentlyPlayingRecord?.id in updatedMap.keys) {
                    syncPlaybackNotification()
                }
            }
            emitToast("Cleaned tags on $updatedCount track${if (updatedCount == 1) "" else "s"}.", false)
        }
    }

    fun updateCoverArt(recordId: Long, pickedUri: Uri?) =
        coverDelegate.updateCoverArt(recordId, pickedUri)

    fun selectCoverFromHistory(record: AudioEntity, entry: CoverHistoryEntry) =
        coverDelegate.selectCoverFromHistory(record, entry)

    fun deleteCoverHistoryEntry(record: AudioEntity, entry: CoverHistoryEntry) =
        coverDelegate.deleteCoverHistoryEntry(record, entry)

    suspend fun applyPersistedCoverArt(
        record: AudioEntity,
        newArtUri: String?,
        toastMessage: String,
        styleLabel: String = "Cover",
        isAiGenerated: Boolean = false
    ) = coverDelegate.applyPersistedCoverArt(record, newArtUri, toastMessage, styleLabel, isAiGenerated)

    fun batchExportToMusic(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val targets = libraryRecords.value.filter { it.id in ids }
        scope.launch(Dispatchers.IO) {
            var exported = 0
            var missing = 0
            for (record in targets) {
                val result = exportToMusicInternal(record)
                if (result.isSuccess) exported++ else missing++
            }
            withContext(Dispatchers.Main) {
                uiState.update {
                    it.copy(
                        toastMessage = if (missing == 0) {
                            "Exported $exported track(s) to Music/VideoToAudio."
                        } else {
                            "Exported $exported track(s), $missing failed."
                        }
                    )
                }
            }
        }
    }

    fun exportToMusic(record: AudioEntity) {
        scope.launch(Dispatchers.IO) {
            val res = exportToMusicInternal(record)
            res.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "export_music_mediastore",
                    throwable = err,
                    title = "Export to Music Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("format" to record.format)
                )
            }
            withContext(Dispatchers.Main) {
                uiState.update {
                    it.copy(
                        toastMessage = res.getOrElse { err ->
                            "Export failed: ${err.localizedMessage ?: "File missing"}"
                        }
                    )
                }
            }
        }
    }

    private fun exportToMusicInternal(record: AudioEntity): Result<String> = runCatching {
        val file = File(record.filePath)
        if (!file.exists()) throw IllegalStateException("Audio file missing on device.")
        val mimeType = mimeForAudioFormat(record.format)
        val folderTemplate = uiState.value.customizationConfig.exportMusicFolderTemplate
        val subfolder = com.example.domain.ExportFolderSanitizer.resolveRelativeSubfolder(
            baseDirectory = Environment.DIRECTORY_MUSIC,
            template = folderTemplate,
            artist = record.artist,
            album = record.album,
            genre = record.genre,
            format = record.format,
            fallbackFolder = com.example.domain.StudioCustomizationConfig.DEFAULT_MUSIC_FOLDER
        )
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, record.outputFileName)
            put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            if (record.artist.isNotBlank()) put(MediaStore.Audio.Media.ARTIST, record.artist)
            if (record.album.isNotBlank()) put(MediaStore.Audio.Media.ALBUM, record.album)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Audio.Media.RELATIVE_PATH, subfolder)
            }
        }
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val uri = application.contentResolver.insert(collection, values)
            ?: throw IllegalStateException("Could not create MediaStore entry.")
        application.contentResolver.openOutputStream(uri)?.use { os ->
            FileInputStream(file).use { it.copyTo(os) }
        } ?: throw IllegalStateException("Could not open MediaStore stream.")
        "Saved to $subfolder/${record.outputFileName}"
    }

    fun exportToRingtone(record: AudioEntity) {
        scope.launch(Dispatchers.IO) {
            val file = File(record.filePath)
            if (!file.exists()) {
                withContext(Dispatchers.Main) {
                    uiState.update { it.copy(toastMessage = "Audio file missing on device.") }
                }
                return@launch
            }
            val mimeType = mimeForAudioFormat(record.format)
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, record.outputFileName)
                    put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Audio.Media.IS_RINGTONE, 1)
                    put(MediaStore.Audio.Media.IS_NOTIFICATION, 1)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
                    }
                }
                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
                application.contentResolver.insert(collection, values)?.let { uri ->
                    application.contentResolver.openOutputStream(uri)?.use { os ->
                        FileInputStream(file).use { it.copyTo(os) }
                    }
                }
                withContext(Dispatchers.Main) {
                    uiState.update { it.copy(toastMessage = "Saved to Ringtones: ${record.outputFileName}") }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    uiState.update {
                        it.copy(toastMessage = "Export failed: ${e.localizedMessage ?: "Permission denied"}")
                    }
                }
            }
        }
    }

    fun setRingtone(record: AudioEntity) {
        scope.launch {
            val res = RingtoneAssigner.assignAsRingtone(application, record)
            res.onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "ringtone_assign",
                    throwable = err,
                    title = "Ringtone Assignment Failed",
                    severity = ErrorSeverity.WARNING
                )
            }
            uiState.update {
                it.copy(toastMessage = res.getOrElse { err -> "Failed to set ringtone: ${err.localizedMessage}" })
            }
        }
    }

    fun createShareIntentSafe(record: AudioEntity): Result<Intent> =
        runCatching { audioRepository.createShareIntent(record) }
            .onFailure { err ->
                ErrorLogManager.recordNonFatal(
                    tag = "audio_share_intent",
                    throwable = err,
                    title = "Audio Share Failed",
                    severity = ErrorSeverity.WARNING,
                    contextMap = mapOf("format" to record.format)
                )
                uiState.update {
                    it.copy(toastMessage = err.localizedMessage ?: "Cannot share missing audio file.")
                }
            }

    private fun mimeForAudioFormat(format: String): String = when (format.lowercase()) {
        "wav" -> "audio/wav"
        "mp3" -> "audio/mpeg"
        "m4a", "aac" -> "audio/mp4"
        "flac" -> "audio/flac"
        "ogg" -> "audio/ogg"
        else -> "audio/*"
    }
}
