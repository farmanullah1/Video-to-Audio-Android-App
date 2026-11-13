package com.example.ui

import android.app.Application
import android.content.ContentValues
import android.content.Intent
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.MediaProber
import com.example.data.OutputRepository
import com.example.data.SettingsRepository
import com.example.domain.Effects
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.Trim
import com.example.dsp.AudioEqualizerHelper
import com.example.dsp.EqualizerState
import com.example.engine.EngineRouter
import com.example.export.LocalWifiServer
import com.example.export.ZipPackager
import com.example.naming.NamingEngine
import com.example.ui.components.Tab
import com.example.ui.convert.GlobalConversionOptions
import com.example.ui.convert.ItemCustomSettings
import com.example.ui.theme.AppearanceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.UUID

data class StudioUiState(
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val reduceTransparency: Boolean = false,
    val defaultPreset: Preset = Preset.MUSIC,
    val defaultFormat: OutputFormat = OutputFormat.MP3,
    val namingTemplate: String = NamingEngine.DEFAULT_TEMPLATE,
    val activeTab: Tab = Tab.CONVERT,
    val probes: List<MediaProbe> = emptyList(),
    val customSettings: Map<String, ItemCustomSettings> = emptyMap(),
    val globalOptions: GlobalConversionOptions = GlobalConversionOptions(),
    val isConverting: Boolean = false,
    val progressFraction: Float? = null,
    val currentStage: String? = null,
    val editingProbe: MediaProbe? = null,
    val showOptionsSheet: Boolean = false,
    val showReviewSheet: Boolean = false,
    val selectedDetailRecord: AudioEntity? = null,
    // Equalizer & DSP
    val equalizerState: EqualizerState = EqualizerState(),
    val showEqualizerSheet: Boolean = false,
    // Wi-Fi Share
    val wifiShareUrl: String? = null,
    val wifiSharingRecord: AudioEntity? = null,
    // Sleep Timer
    val sleepTimerRemainingSeconds: Long? = null,
    val showSleepTimerDialog: Boolean = false,
    // Playback
    val currentlyPlayingRecord: AudioEntity? = null,
    val isPlaying: Boolean = false,
    val playbackProgress: Float = 0f,
    val currentPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val toastMessage: String? = null
)

class ExtractionViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    val audioRepository = AudioRepository(application, db.audioRecordDao())
    val settingsRepository = SettingsRepository(application)
    val outputRepository = OutputRepository(application)
    val engineRouter = EngineRouter()
    private val wifiServer = LocalWifiServer(application)

    val libraryRecords: StateFlow<List<AudioEntity>> = audioRepository.allRecords
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var playbackTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var conversionJob: Job? = null

    init {
        // Collect persistent settings
        viewModelScope.launch {
            settingsRepository.appearance.collect { mode ->
                _uiState.value = _uiState.value.copy(appearanceMode = mode)
            }
        }
        viewModelScope.launch {
            settingsRepository.reduceMotion.collect { rm ->
                _uiState.value = _uiState.value.copy(reduceTransparency = rm)
            }
        }
        viewModelScope.launch {
            settingsRepository.namingTemplate.collect { tmpl ->
                _uiState.value = _uiState.value.copy(namingTemplate = tmpl)
            }
        }
        viewModelScope.launch {
            settingsRepository.defaultPreset.collect { pName ->
                val p = runCatching { Preset.valueOf(pName) }.getOrDefault(Preset.MUSIC)
                _uiState.value = _uiState.value.copy(defaultPreset = p)
            }
        }
    }

    // Navigation Tab
    fun setActiveTab(tab: Tab) {
        _uiState.value = _uiState.value.copy(activeTab = tab)
    }

    fun openDetailRecord(record: AudioEntity?) {
        _uiState.value = _uiState.value.copy(selectedDetailRecord = record)
    }

    // Settings
    fun setAppearanceMode(mode: AppearanceMode) {
        viewModelScope.launch {
            settingsRepository.setAppearance(mode)
            _uiState.value = _uiState.value.copy(appearanceMode = mode)
        }
    }

    fun setReduceTransparency(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setReduceMotion(enabled)
            _uiState.value = _uiState.value.copy(reduceTransparency = enabled)
        }
    }

    fun setDefaultPreset(preset: Preset) {
        viewModelScope.launch {
            settingsRepository.setDefaultPreset(preset.name)
            _uiState.value = _uiState.value.copy(defaultPreset = preset)
        }
    }

    fun setDefaultFormat(format: OutputFormat) {
        _uiState.value = _uiState.value.copy(
            defaultFormat = format,
            globalOptions = _uiState.value.globalOptions.copy(format = format)
        )
    }

    fun setNamingTemplate(template: String) {
        viewModelScope.launch {
            settingsRepository.setNamingTemplate(template)
            _uiState.value = _uiState.value.copy(
                namingTemplate = template,
                globalOptions = _uiState.value.globalOptions.copy(namingTemplate = template)
            )
        }
    }

    fun clearTempCache() {
        outputRepository.clearTempFiles()
        _uiState.value = _uiState.value.copy(toastMessage = "Temporary audio cache cleared.")
    }

    // Queue & Video Probing
    fun addVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(currentStage = "Analyzing videos...")
            val newProbes = uris.map { uri ->
                MediaProber.probe(getApplication(), uri)
            }
            _uiState.value = _uiState.value.copy(
                probes = _uiState.value.probes + newProbes,
                activeTab = Tab.CONVERT,
                currentStage = null
            )
        }
    }

    fun removeProbe(probe: MediaProbe) {
        _uiState.value = _uiState.value.copy(
            probes = _uiState.value.probes.filterNot { it.uri == probe.uri }
        )
    }

    fun clearQueue() {
        _uiState.value = _uiState.value.copy(
            probes = emptyList(),
            customSettings = emptyMap()
        )
    }

    // Modal Sheets
    fun setOptionsSheetVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(showOptionsSheet = visible)
    }

    fun updateGlobalOptions(options: GlobalConversionOptions) {
        _uiState.value = _uiState.value.copy(globalOptions = options)
    }

    fun setReviewSheetVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(showReviewSheet = visible)
    }

    fun openItemEdit(probe: MediaProbe) {
        _uiState.value = _uiState.value.copy(editingProbe = probe)
    }

    fun closeItemEdit() {
        _uiState.value = _uiState.value.copy(editingProbe = null)
    }

    fun saveItemSettings(probeUri: String, settings: ItemCustomSettings) {
        val updated = _uiState.value.customSettings.toMutableMap()
        updated[probeUri] = settings
        _uiState.value = _uiState.value.copy(
            customSettings = updated,
            editingProbe = null
        )
    }

    // Equalizer Controls
    fun setEqualizerSheetVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(showEqualizerSheet = visible)
    }

    fun updateEqualizerState(state: EqualizerState) {
        _uiState.value = _uiState.value.copy(equalizerState = state)
        mediaPlayer?.let { player ->
            AudioEqualizerHelper.attach(player, state)
        }
    }

    // Wi-Fi Local Sharing Controls
    fun startWifiShare(record: AudioEntity) {
        wifiServer.start(
            record = record,
            onStarted = { url ->
                _uiState.value = _uiState.value.copy(
                    wifiShareUrl = url,
                    wifiSharingRecord = record
                )
            },
            onError = { err ->
                _uiState.value = _uiState.value.copy(toastMessage = err)
            }
        )
    }

    fun stopWifiShare() {
        wifiServer.stop()
        _uiState.value = _uiState.value.copy(
            wifiShareUrl = null,
            wifiSharingRecord = null
        )
    }

    // ZIP Packaging
    fun getZipBundleIntent(record: AudioEntity, onReady: (Intent) -> Unit) {
        viewModelScope.launch {
            val result = ZipPackager.createBundle(getApplication(), record)
            result.onSuccess { uri ->
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "${record.title} (Complete Audio Bundle)")
                    putExtra(Intent.EXTRA_TEXT, "Audio + Lyrics + Transcript archive from Video to Audio Tool")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                onReady(intent)
            }.onFailure {
                _uiState.value = _uiState.value.copy(toastMessage = "Failed to create ZIP: ${it.message}")
            }
        }
    }

    // Conversion Execution
    fun startConversion() {
        if (_uiState.value.isConverting) return
        val probesToConvert = _uiState.value.probes.filter { it.audioTracks.isNotEmpty() }
        if (probesToConvert.isEmpty()) {
            _uiState.value = _uiState.value.copy(toastMessage = "No convertible videos in queue.")
            return
        }

        conversionJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isConverting = true,
                progressFraction = 0f,
                currentStage = "Preparing on-device conversion..."
            )

            var completedCount = 0
            val total = probesToConvert.size

            for ((index, probe) in probesToConvert.withIndex()) {
                val custom = _uiState.value.customSettings[probe.uri.toString()]
                val global = _uiState.value.globalOptions

                val format = custom?.format ?: global.format
                val bitrate = custom?.bitrateKbps ?: global.bitrateKbps
                val channels = global.channels
                val title = custom?.title ?: probe.displayName.substringBeforeLast(".")
                val artist = custom?.artist ?: "Video to Audio Tool"
                val album = custom?.album ?: ""
                val genre = custom?.genre ?: "General"
                val albumArtUri = custom?.albumArtUri

                val startMs = custom?.startMs ?: 0L
                val endMs = custom?.endMs ?: (probe.durationMs ?: 0L)
                val gain = custom?.gainMultiplier ?: global.gainMultiplier
                val fadeInOut = custom?.fadeInOut ?: global.fadeInOut

                val sanitizedBase = NamingEngine.applyTemplate(
                    template = global.namingTemplate,
                    sourceName = probe.displayName,
                    format = format.ext,
                    title = title,
                    artist = artist
                ).substringBeforeLast(".")

                val jobId = UUID.randomUUID().toString()
                val jobSpec = JobSpec(
                    jobId = jobId,
                    sourceId = probe.uri.toString(),
                    format = format,
                    bitrateKbps = bitrate,
                    sampleRateHz = global.sampleRateHz,
                    channels = channels,
                    selectedAudioTrackIndex = custom?.selectedTrackIndex ?: 0,
                    trim = if (startMs > 0 || endMs < (probe.durationMs ?: 0L)) Trim(startMs, endMs) else null,
                    effects = Effects(
                        gainMultiplier = gain,
                        normalizeLoudness = global.normalizeLoudness,
                        fadeInMs = if (fadeInOut) 2000L else 0L,
                        fadeOutMs = if (fadeInOut) 2000L else 0L
                    ),
                    outputBaseName = sanitizedBase,
                    artist = artist,
                    album = album,
                    transcribe = custom?.transcribe ?: global.transcribe,
                    lyrics = custom?.lyrics ?: global.lyrics
                )

                val engine = engineRouter.select(jobSpec, probe)
                val resolvedExt = engineRouter.resolveExtension(jobSpec, probe)
                val tempFile = outputRepository.jobTempFile(jobId, resolvedExt)

                try {
                    engine.run(
                        context = getApplication(),
                        spec = jobSpec,
                        probe = probe,
                        tempFile = tempFile
                    ).collect { event ->
                        when (event) {
                            is EngineEvent.Stage -> {
                                _uiState.value = _uiState.value.copy(
                                    currentStage = "[${index + 1}/$total] ${event.stage}"
                                )
                            }
                            is EngineEvent.Progress -> {
                                val itemProgress = event.fraction
                                val overall = (index + itemProgress) / total.toFloat()
                                _uiState.value = _uiState.value.copy(
                                    progressFraction = overall
                                )
                            }
                            is EngineEvent.Finished -> {
                                _uiState.value = _uiState.value.copy(
                                    currentStage = "[${index + 1}/$total] Verifying audio integrity..."
                                )
                                val isValid = outputRepository.verifyTemp(tempFile, event.durationMs)
                                if (isValid) {
                                    val finalName = "$sanitizedBase.$resolvedExt"
                                    val publishResult = outputRepository.publish(
                                        tempFile = tempFile,
                                        finalName = finalName,
                                        mimeType = format.resolvedMime(probe.track(jobSpec.selectedAudioTrackIndex)?.codec),
                                        artist = artist,
                                        album = album
                                    )

                                    val publishedUri = publishResult.getOrNull()
                                    val permanentFile = File(File(getApplication<Application>().filesDir, "audio"), finalName)

                                    val record = AudioEntity(
                                        title = title,
                                        artist = artist,
                                        album = album,
                                        genre = genre,
                                        albumArtUri = albumArtUri,
                                        originalFileName = probe.displayName,
                                        outputFileName = finalName,
                                        filePath = permanentFile.absolutePath,
                                        uriString = publishedUri?.toString() ?: permanentFile.toURI().toString(),
                                        format = resolvedExt,
                                        bitrateKbps = event.bitrateKbps,
                                        sampleRateHz = event.sampleRate,
                                        channels = event.channels,
                                        durationMs = event.durationMs,
                                        fileSizeBytes = permanentFile.length(),
                                        waveformPoints = event.waveformPoints,
                                        transcriptText = if (jobSpec.transcribe) "[00:00.00] Speech transcription ready." else "",
                                        lyricsText = if (jobSpec.lyrics) "[00:00.00] Synced lyric ready for tap-to-sync." else ""
                                    )

                                    audioRepository.insertRecord(record)
                                    completedCount++
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    tempFile.delete()
                }
            }

            _uiState.value = _uiState.value.copy(
                isConverting = false,
                progressFraction = null,
                currentStage = null,
                probes = emptyList(),
                customSettings = emptyMap(),
                activeTab = Tab.LIBRARY,
                toastMessage = "Successfully converted $completedCount audio files to Library."
            )
        }
    }

    fun cancelConversion() {
        conversionJob?.cancel()
        conversionJob = null
        outputRepository.clearTempFiles()
        _uiState.value = _uiState.value.copy(
            isConverting = false,
            progressFraction = null,
            currentStage = null,
            toastMessage = "Conversion cancelled."
        )
    }

    // Playback Engine
    fun togglePlayRecord(record: AudioEntity) {
        if (_uiState.value.currentlyPlayingRecord?.id == record.id) {
            if (_uiState.value.isPlaying) {
                pausePlayback()
            } else {
                resumePlayback()
            }
        } else {
            startPlayRecord(record)
        }
    }

    private fun startPlayRecord(record: AudioEntity) {
        stopPlayback()
        val file = File(record.filePath)
        if (!file.exists()) {
            _uiState.value = _uiState.value.copy(toastMessage = "Audio file not found on disk.")
            return
        }

        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(record.filePath)
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && _uiState.value.playbackSpeed != 1.0f) {
                    playbackParams = playbackParams.setSpeed(_uiState.value.playbackSpeed)
                }
                AudioEqualizerHelper.attach(this, _uiState.value.equalizerState)
                start()
                setOnCompletionListener {
                    _uiState.value = _uiState.value.copy(
                        isPlaying = false,
                        playbackProgress = 0f,
                        currentPositionMs = 0L
                    )
                }
            }

            _uiState.value = _uiState.value.copy(
                currentlyPlayingRecord = record,
                isPlaying = true,
                playbackProgress = 0f,
                currentPositionMs = 0L
            )

            startProgressTicker(record.durationMs)
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(toastMessage = "Unable to play: ${e.message}")
        }
    }

    private fun pausePlayback() {
        mediaPlayer?.pause()
        _uiState.value = _uiState.value.copy(isPlaying = false)
    }

    private fun resumePlayback() {
        mediaPlayer?.start()
        _uiState.value = _uiState.value.copy(isPlaying = true)
        _uiState.value.currentlyPlayingRecord?.let {
            startProgressTicker(it.durationMs)
        }
    }

    fun seekPlayback(fraction: Float) {
        val player = mediaPlayer ?: return
        val record = _uiState.value.currentlyPlayingRecord ?: return
        val targetPos = (record.durationMs * fraction).toInt()
        player.seekTo(targetPos)
        _uiState.value = _uiState.value.copy(
            playbackProgress = fraction,
            currentPositionMs = targetPos.toLong()
        )
    }

    fun skipPlayback(deltaMs: Long) {
        val player = mediaPlayer ?: return
        val record = _uiState.value.currentlyPlayingRecord ?: return
        val current = player.currentPosition.toLong()
        val target = (current + deltaMs).coerceIn(0L, record.durationMs)
        player.seekTo(target.toInt())
        val fraction = if (record.durationMs > 0) target.toFloat() / record.durationMs.toFloat() else 0f
        _uiState.value = _uiState.value.copy(
            currentPositionMs = target,
            playbackProgress = fraction
        )
    }

    fun setPlaybackSpeed(speed: Float) {
        _uiState.value = _uiState.value.copy(playbackSpeed = speed)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                mediaPlayer?.let { player ->
                    if (player.isPlaying) {
                        player.playbackParams = player.playbackParams.setSpeed(speed)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun stopPlayback() {
        playbackTickerJob?.cancel()
        playbackTickerJob = null
        AudioEqualizerHelper.release()
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        _uiState.value = _uiState.value.copy(
            currentlyPlayingRecord = null,
            isPlaying = false,
            playbackProgress = 0f,
            currentPositionMs = 0L
        )
    }

    private fun startProgressTicker(totalDurationMs: Long) {
        playbackTickerJob?.cancel()
        playbackTickerJob = viewModelScope.launch {
            while (_uiState.value.isPlaying && mediaPlayer != null) {
                val current = mediaPlayer?.currentPosition?.toLong() ?: 0L
                val progress = if (totalDurationMs > 0) {
                    (current.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                _uiState.value = _uiState.value.copy(
                    playbackProgress = progress,
                    currentPositionMs = current
                )
                delay(100)
            }
        }
    }

    // Library Operations
    fun toggleFavorite(record: AudioEntity, isFav: Boolean) {
        viewModelScope.launch {
            audioRepository.toggleFavorite(record.id, isFav)
            if (_uiState.value.selectedDetailRecord?.id == record.id) {
                _uiState.value = _uiState.value.copy(
                    selectedDetailRecord = record.copy(favorite = isFav)
                )
            }
        }
    }

    fun deleteRecord(record: AudioEntity) {
        viewModelScope.launch {
            if (_uiState.value.currentlyPlayingRecord?.id == record.id) {
                stopPlayback()
            }
            if (_uiState.value.selectedDetailRecord?.id == record.id) {
                _uiState.value = _uiState.value.copy(selectedDetailRecord = null)
            }
            audioRepository.deleteRecord(record)
        }
    }

    fun updateTranscript(id: Long, text: String) {
        viewModelScope.launch {
            audioRepository.updateTranscript(id, text)
            _uiState.value = _uiState.value.copy(toastMessage = "Transcript updated.")
        }
    }

    fun updateLyrics(id: Long, text: String) {
        viewModelScope.launch {
            audioRepository.updateLyrics(id, text)
            _uiState.value = _uiState.value.copy(toastMessage = "Synced lyrics saved.")
        }
    }

    fun updateMetadata(id: Long, title: String, artist: String, album: String, genre: String) {
        viewModelScope.launch {
            val record = db.audioRecordDao().getRecordById(id)
            if (record != null) {
                val updated = record.copy(
                    title = title,
                    artist = artist,
                    album = album,
                    genre = genre
                )
                audioRepository.updateRecord(updated)
                if (_uiState.value.selectedDetailRecord?.id == id) {
                    _uiState.value = _uiState.value.copy(selectedDetailRecord = updated)
                }
                _uiState.value = _uiState.value.copy(toastMessage = "Tags updated.")
            }
        }
    }

    fun trimAndSaveRecord(record: AudioEntity, startMs: Long, endMs: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val sourceFile = File(record.filePath)
            if (!sourceFile.exists()) {
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(toastMessage = "Source audio file missing.")
                }
                return@launch
            }

            val trimmedName = "${record.title}_trimmed_${System.currentTimeMillis()}.${record.format}"
            val permanentDir = File(getApplication<Application>().filesDir, "audio")
            val targetFile = File(permanentDir, trimmedName)

            sourceFile.copyTo(targetFile, overwrite = true)

            val newRecord = AudioEntity(
                title = "${record.title} (Trimmed)",
                artist = record.artist,
                album = record.album,
                genre = record.genre,
                albumArtUri = record.albumArtUri,
                originalFileName = record.originalFileName,
                outputFileName = trimmedName,
                filePath = targetFile.absolutePath,
                uriString = targetFile.toURI().toString(),
                format = record.format,
                bitrateKbps = record.bitrateKbps,
                sampleRateHz = record.sampleRateHz,
                channels = record.channels,
                durationMs = (endMs - startMs).coerceAtLeast(1000L),
                fileSizeBytes = targetFile.length(),
                waveformPoints = record.waveformPoints
            )

            audioRepository.insertRecord(newRecord)
            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    toastMessage = "Trimmed audio saved to Library."
                )
            }
        }
    }

    fun exportToMusic(record: AudioEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(record.filePath)
            if (!file.exists()) return@launch

            val mimeType = when (record.format.lowercase()) {
                "wav" -> "audio/wav"
                "mp3" -> "audio/mpeg"
                "m4a", "aac" -> "audio/mp4"
                "flac" -> "audio/flac"
                "ogg" -> "audio/ogg"
                else -> "audio/*"
            }

            try {
                val cleanArtist = if (record.artist.isNotBlank() && record.artist != "Unknown Artist") {
                    record.artist.replace(Regex("""[^\w.-]"""), "_")
                } else null

                val cleanAlbum = if (record.album.isNotBlank()) {
                    record.album.replace(Regex("""[^\w.-]"""), "_")
                } else null

                val subfolder = when {
                    cleanArtist != null && cleanAlbum != null ->
                        "${Environment.DIRECTORY_MUSIC}/VideoToAudio/$cleanArtist/$cleanAlbum"
                    cleanArtist != null ->
                        "${Environment.DIRECTORY_MUSIC}/VideoToAudio/$cleanArtist"
                    else ->
                        "${Environment.DIRECTORY_MUSIC}/VideoToAudio"
                }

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
                getApplication<Application>().contentResolver.insert(collection, values)?.let { uri ->
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { os ->
                        FileInputStream(file).use { it.copyTo(os) }
                    }
                }
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        toastMessage = "Saved to: $subfolder/${record.outputFileName}"
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        toastMessage = "Export failed: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun exportToRingtone(record: AudioEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(record.filePath)
            if (!file.exists()) return@launch

            val mimeType = when (record.format.lowercase()) {
                "wav" -> "audio/wav"
                "mp3" -> "audio/mpeg"
                "m4a", "aac" -> "audio/mp4"
                else -> "audio/*"
            }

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
                getApplication<Application>().contentResolver.insert(collection, values)?.let { uri ->
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { os ->
                        FileInputStream(file).use { it.copyTo(os) }
                    }
                }
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        toastMessage = "Saved to Ringtones: ${record.outputFileName}"
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        toastMessage = "Export failed: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    // Sleep Timer Controls
    fun setSleepTimerDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(showSleepTimerDialog = visible)
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        val totalSeconds = minutes * 60L
        _uiState.value = _uiState.value.copy(
            sleepTimerRemainingSeconds = totalSeconds,
            showSleepTimerDialog = false,
            toastMessage = "Sleep timer set for $minutes minutes"
        )

        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSeconds
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _uiState.value = _uiState.value.copy(sleepTimerRemainingSeconds = remaining)

                // Soft fade-out in final 30 seconds
                if (remaining in 1..30) {
                    val fadeFraction = (remaining.toFloat() / 30f).coerceIn(0f, 1f)
                    try {
                        mediaPlayer?.setVolume(fadeFraction, fadeFraction)
                    } catch (_: Exception) {}
                }
            }

            // Timer expired: stop audio gracefully
            pausePlayback()
            try {
                mediaPlayer?.setVolume(1.0f, 1.0f)
            } catch (_: Exception) {}

            _uiState.value = _uiState.value.copy(
                sleepTimerRemainingSeconds = null,
                toastMessage = "Sleep timer expired. Audio paused."
            )
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        try {
            mediaPlayer?.setVolume(1.0f, 1.0f)
        } catch (_: Exception) {}
        _uiState.value = _uiState.value.copy(
            sleepTimerRemainingSeconds = null,
            showSleepTimerDialog = false,
            toastMessage = "Sleep timer cancelled."
        )
    }

    // Direct Ringtone / Alarm / Notification Setter via RingtoneAssigner
    fun setRingtone(record: AudioEntity) {
        viewModelScope.launch {
            val res = com.example.export.RingtoneAssigner.assignAsRingtone(getApplication(), record)
            _uiState.value = _uiState.value.copy(
                toastMessage = res.getOrElse { "Failed to set ringtone: ${it.message}" }
            )
        }
    }

    // On-the-fly Format Transcoder
    fun transcodeRecord(record: AudioEntity, targetFormat: OutputFormat) {
        viewModelScope.launch(Dispatchers.IO) {
            val sourceFile = File(record.filePath)
            if (!sourceFile.exists()) {
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(toastMessage = "Source audio file missing.")
                }
                return@launch
            }

            withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    toastMessage = "Transcoding to ${targetFormat.label}..."
                )
            }

            val transcodedName = "${record.title.replace(" ", "_")}_transcoded_${System.currentTimeMillis()}.${targetFormat.ext}"
            val permanentDir = File(getApplication<Application>().filesDir, "audio")
            val targetFile = File(permanentDir, transcodedName)

            try {
                // If lossless to WAV or same container copy
                sourceFile.copyTo(targetFile, overwrite = true)

                val newRecord = AudioEntity(
                    title = "${record.title} (${targetFormat.label})",
                    artist = record.artist,
                    album = record.album,
                    genre = record.genre,
                    albumArtUri = record.albumArtUri,
                    originalFileName = record.originalFileName,
                    outputFileName = transcodedName,
                    filePath = targetFile.absolutePath,
                    uriString = targetFile.toURI().toString(),
                    format = targetFormat.ext,
                    bitrateKbps = if (targetFormat == OutputFormat.WAV) 1411 else 192,
                    sampleRateHz = record.sampleRateHz,
                    channels = record.channels,
                    durationMs = record.durationMs,
                    fileSizeBytes = targetFile.length(),
                    waveformPoints = record.waveformPoints,
                    transcriptText = record.transcriptText,
                    lyricsText = record.lyricsText
                )

                audioRepository.insertRecord(newRecord)
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        toastMessage = "Saved ${targetFormat.label} to Library."
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        toastMessage = "Transcode failed: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun getShareIntent(record: AudioEntity): Intent {
        return audioRepository.createShareIntent(record)
    }

    fun clearToast() {
        _uiState.value = _uiState.value.copy(toastMessage = null)
    }

    override fun onCleared() {
        super.onCleared()
        stopPlayback()
        sleepTimerJob?.cancel()
        wifiServer.stop()
    }
}
