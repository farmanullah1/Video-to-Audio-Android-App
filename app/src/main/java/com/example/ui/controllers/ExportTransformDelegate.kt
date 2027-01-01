package com.example.ui.controllers

import android.app.Application
import androidx.core.content.FileProvider
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.MediaProber
import com.example.data.OutputRepository
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorSeverity
import com.example.domain.Effects
import com.example.domain.EngineEvent
import com.example.domain.JobSpec
import com.example.domain.OutputFormat
import com.example.domain.QuickMasterPreset
import com.example.domain.RingtoneClipMath
import com.example.domain.Trim
import com.example.dsp.ChapterMarker
import com.example.dsp.LoudnessNormalizer
import com.example.dsp.SilenceDetector
import com.example.dsp.VoiceoverDuckingEngine
import com.example.dsp.VoiceoverDuckingResult
import com.example.dsp.VoiceoverDuckingSpec
import com.example.engine.EngineRouter
import com.example.export.AudioTagger
import com.example.export.RingtoneAssigner
import com.example.service.AudioExtractionService
import com.example.text.SrtCodec
import com.example.ui.StudioUiState
import com.example.ui.components.Tab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal class ExportTransformDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<StudioUiState>,
    private val audioRepository: AudioRepository,
    private val outputRepository: OutputRepository,
    private val engineRouter: EngineRouter,
    private val readCoverBytes: (String?) -> ByteArray?,
    private val refreshStorageStats: () -> Unit,
    private val emitToast: (String, Boolean) -> Unit
) {

    fun generateSpeechCues(record: AudioEntity) {
        val file = File(record.filePath)
        if (!file.exists()) {
            emitToast("Audio file missing on device.", false)
            return
        }
        if (uiState.value.isDetailBusy) return
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true) }
            try {
                val segments = SilenceDetector.detectSpeechCues(file, record.durationMs)
                if (segments.isEmpty()) {
                    emitToast("No distinct speech pauses detected.", false)
                    return@launch
                }
                val srtText = SrtCodec.formatSrt(segments)
                audioRepository.updateTranscript(record.id, srtText)
                uiState.update { state ->
                    state.copy(
                        selectedDetailRecord = if (state.selectedDetailRecord?.id == record.id) {
                            state.selectedDetailRecord.copy(transcriptText = srtText)
                        } else state.selectedDetailRecord
                    )
                }
                emitToast("Generated ${segments.size} timed speech cues.", false)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                emitToast("Could not detect speech cues: ${e.localizedMessage ?: "Decode error"}", false)
            } finally {
                uiState.update { it.copy(isDetailBusy = false) }
            }
        }
    }

    fun bakePlaybackEffects(record: AudioEntity) {
        val state = uiState.value
        if (state.isDetailBusy) return
        val trackEnvelope = state.gainEnvelopes[record.id] ?: com.example.dsp.GainEnvelopeConfig()
        val fx = Effects(
            eqBands = if (state.equalizerState.isEnabled) state.equalizerState.bandLevels else emptyList(),
            eqQFactors = if (state.equalizerState.isEnabled) state.equalizerState.bandQFactors else emptyList(),
            eqFilterTypes = if (state.equalizerState.isEnabled) state.equalizerState.bandFilterTypes else emptyList(),
            bassBoostStrength = if (state.equalizerState.isEnabled) state.equalizerState.bassBoostStrength else 0,
            vocalEnhancer = state.equalizerState.isEnabled && state.equalizerState.vocalEnhancer,
            bakeSpeed = state.playbackSpeed,
            bakePitch = state.playbackPitch,
            compressDynamics = state.masteringCompress,
            vocalRemover = state.masteringVocalRemover && record.channels >= 2,
            vocalRemoverStrength = state.masteringVocalRemoverStrength.coerceIn(0.2f, 1.0f),
            humNotchPreset = state.humNotchPreset,
            gainEnvelope = trackEnvelope,
            clarityDynamics = state.clarityDynamics,
            spatialReverb = state.spatialReverb
        )
        if (!fx.hasBakedEq() && !fx.hasBakedSpeedOrPitch() && !fx.hasMasteringFx()) {
            emitToast("Enable Speed, Pitch, Equalizer, Hum Notch, Envelope, Spatial, or Mastering FX before rendering.", false)
            return
        }
        val sourceFile = File(record.filePath)
        if (!sourceFile.exists()) {
            emitToast("Source audio file missing.", false)
            return
        }
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true) }
            emitToast("Rendering audio with Mastering & FX...", false)
            val targetFormat = OutputFormat.entries.firstOrNull {
                it.ext.equals(record.format, ignoreCase = true) && it != OutputFormat.ORIGINAL
            } ?: OutputFormat.M4A
            runAudioTransform(
                record = record,
                sourceFile = sourceFile,
                targetFormat = targetFormat,
                newTitle = "${record.title} (Studio FX)",
                trim = null,
                effects = fx,
                successMessage = "Rendered Studio FX copy saved to Library."
            )
        }
    }

    internal fun cleanPodcastEffects() = Effects(
        normalizeLoudness = true,
        noiseReduction = true,
        trimSilence = true,
        vocalEnhancer = true,
        compressDynamics = true,
        targetLufs = LoudnessNormalizer.TARGET_LUFS_SPEECH
    )

    fun masterCleanPodcast(record: AudioEntity) {
        val state = uiState.value
        if (state.isDetailBusy) return
        val sourceFile = File(record.filePath)
        if (!sourceFile.exists()) {
            emitToast("Source audio file missing.", false)
            return
        }
        val cleanFx = cleanPodcastEffects()
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true) }
            emitToast("Mastering Clean Podcast copy...", false)
            val targetFormat = OutputFormat.entries.firstOrNull {
                it.ext.equals(record.format, ignoreCase = true) && it != OutputFormat.ORIGINAL
            } ?: OutputFormat.M4A
            runAudioTransform(
                record = record,
                sourceFile = sourceFile,
                targetFormat = targetFormat,
                newTitle = "${record.title} (Clean Podcast)",
                trim = null,
                effects = cleanFx,
                channelsOverride = 1,
                successMessage = "Clean Podcast master saved to Library."
            )
        }
    }

    fun runQuickMaster(record: AudioEntity, preset: QuickMasterPreset) {
        val state = uiState.value
        if (state.isDetailBusy) return
        val sourceFile = File(record.filePath)
        if (!sourceFile.exists()) {
            emitToast("Source audio file missing.", false)
            return
        }
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true) }
            emitToast("Mastering ${preset.label} copy...", false)
            val targetFormat = OutputFormat.entries.firstOrNull {
                it.ext.equals(record.format, ignoreCase = true) && it != OutputFormat.ORIGINAL
            } ?: OutputFormat.M4A
            runAudioTransform(
                record = record,
                sourceFile = sourceFile,
                targetFormat = targetFormat,
                newTitle = "${record.title} (${preset.titleSuffix})",
                trim = null,
                effects = preset.toEffects(),
                channelsOverride = preset.channelsOverride,
                successMessage = "${preset.label} master saved to Library."
            )
        }
    }

    fun createRingtoneClip(
        record: AudioEntity,
        startMs: Long,
        endMs: Long,
        applyFade: Boolean,
        setAsRingtone: Boolean
    ) {
        val state = uiState.value
        if (state.isDetailBusy) return
        val sourceFile = File(record.filePath)
        if (!sourceFile.exists()) {
            emitToast("Source audio file missing.", false)
            return
        }
        val clipLen = (endMs - startMs).coerceAtLeast(0L)
        if (clipLen < RingtoneClipMath.MIN_CLIP_MS) {
            emitToast("Ringtone clip must be at least 1 second.", false)
            return
        }
        val fadeIn = if (applyFade) RingtoneClipMath.FADE_IN_MS.coerceAtMost(clipLen / 3L) else 0L
        val fadeOut = if (applyFade) RingtoneClipMath.FADE_OUT_MS.coerceAtMost(clipLen / 2L) else 0L
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true) }
            emitToast(if (setAsRingtone) "Creating & assigning ringtone..." else "Saving ringtone clip...", false)
            runAudioTransform(
                record = record,
                sourceFile = sourceFile,
                targetFormat = OutputFormat.M4A,
                newTitle = "${record.title} (Ringtone)",
                trim = Trim(startMs, endMs),
                effects = QuickMasterPreset.RINGTONE_READY.toEffects(fadeInMs = fadeIn, fadeOutMs = fadeOut),
                successMessage = if (setAsRingtone) "" else "Ringtone clip saved to Library.",
                onRecordSaved = if (setAsRingtone) { saved ->
                    val assignRes = RingtoneAssigner.assignAsRingtone(application, saved)
                    assignRes.onSuccess { msg ->
                        emitToast("$msg · Saved to Library", false)
                    }.onFailure { err ->
                        emitToast("Clip saved, but ringtone failed: ${err.localizedMessage ?: "Permission needed"}", false)
                    }
                } else null
            )
        }
    }

    fun removeDeadAirAndSave(record: AudioEntity) {
        if (uiState.value.isDetailBusy) return
        val sourceFile = File(record.filePath)
        if (!sourceFile.exists()) {
            emitToast("Source audio file missing.", false)
            return
        }
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true) }
            emitToast("Removing long dead-air pauses...", false)
            val tempOut = File(application.cacheDir, "dead_air_${System.currentTimeMillis()}.wav")
            val res = com.example.dsp.DeadAirFileProcessor.processToWav(sourceFile, tempOut)
            res.onSuccess { processed ->
                if (processed.cutCount == 0 || processed.removedMs < 150L) {
                    tempOut.delete()
                    uiState.update { it.copy(isDetailBusy = false) }
                    emitToast("No long dead-air pauses found to trim.", false)
                    return@onSuccess
                }
                val newTitle = "${record.title} (No Dead Air)"
                val safeName = newTitle.replace(Regex("""[^\w.-]"""), "_")
                val published = withContext(Dispatchers.IO) {
                    outputRepository.publish(
                        tempFile = processed.outputFile,
                        finalName = "${safeName}_${System.currentTimeMillis()}.wav",
                        mimeType = "audio/wav",
                        artist = record.artist,
                        album = record.album
                    )
                }.getOrNull()
                if (published != null) {
                    val savedEntity = AudioEntity(
                        title = newTitle,
                        artist = record.artist,
                        album = record.album,
                        genre = record.genre,
                        year = record.year,
                        albumArtUri = record.albumArtUri,
                        originalFileName = record.originalFileName,
                        outputFileName = published.file.name,
                        filePath = published.file.absolutePath,
                        uriString = published.uri.toString(),
                        format = "wav",
                        bitrateKbps = (processed.sampleRateHz * processed.channels * 16) / 1000,
                        sampleRateHz = processed.sampleRateHz,
                        channels = processed.channels,
                        durationMs = processed.durationMs,
                        fileSizeBytes = published.file.length(),
                        waveformPoints = processed.waveformPoints,
                        collectionName = record.collectionName
                    )
                    audioRepository.insertRecord(savedEntity)
                    refreshStorageStats()
                    val sec = String.format(java.util.Locale.US, "%.1f", processed.removedMs / 1000f)
                    emitToast("Saved copy: cut ${processed.cutCount} pause(s), saved ${sec}s.", false)
                } else {
                    tempOut.delete()
                    emitToast("Failed to save cleaned audio copy.", false)
                }
                uiState.update { it.copy(isDetailBusy = false) }
            }.onFailure { err ->
                tempOut.delete()
                uiState.update { it.copy(isDetailBusy = false) }
                emitToast("Dead-air removal failed: ${err.localizedMessage ?: "Unsupported format"}", false)
            }
        }
    }

    fun trimAndSaveRecord(record: AudioEntity, startMs: Long, endMs: Long) {
        if (uiState.value.isDetailBusy) return
        if (endMs - startMs < 500L) {
            emitToast("Trim selection must be at least 0.5 seconds.", false)
            return
        }
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true, toastMessage = "Trimming audio segment...", toastCanUndo = false) }
            val sourceFile = File(record.filePath)
            if (!sourceFile.exists()) {
                uiState.update { it.copy(isDetailBusy = false, toastMessage = "Source audio file missing.") }
                return@launch
            }

            val targetFormat = OutputFormat.entries.firstOrNull { it.ext.equals(record.format, ignoreCase = true) }
                ?: OutputFormat.M4A
            runAudioTransform(
                record = record,
                sourceFile = sourceFile,
                targetFormat = targetFormat,
                newTitle = "${record.title} (Trimmed)",
                trim = Trim(startMs, endMs),
                successMessage = "Trimmed clip saved to Library."
            )
        }
    }

    fun transcodeRecord(record: AudioEntity, targetFormat: OutputFormat) {
        if (uiState.value.isDetailBusy) return
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true, toastMessage = "Transcoding to ${targetFormat.label}...", toastCanUndo = false) }
            val sourceFile = File(record.filePath)
            if (!sourceFile.exists()) {
                uiState.update { it.copy(isDetailBusy = false, toastMessage = "Source audio file missing.") }
                return@launch
            }

            runAudioTransform(
                record = record,
                sourceFile = sourceFile,
                targetFormat = targetFormat,
                newTitle = "${record.title} (${targetFormat.name})",
                trim = null,
                successMessage = "Saved ${targetFormat.label} copy to Library."
            )
        }
    }

    fun runBatchTranscode(
        targets: List<AudioEntity>,
        targetFormat: OutputFormat,
        normalizeLufs: Boolean,
        nameTemplate: String = "{title} ({format})"
    ) {
        if (targets.isEmpty() || uiState.value.isDetailBusy) return
        scope.launch {
            uiState.update { it.copy(isDetailBusy = true, batchTranscodeTargets = null) }
            val fx = if (normalizeLufs) {
                Effects(normalizeLoudness = true, targetLufs = LoudnessNormalizer.TARGET_LUFS_MUSIC)
            } else {
                Effects()
            }
            var succeeded = 0
            try {
                targets.forEachIndexed { idx, record ->
                    val sourceFile = File(record.filePath)
                    if (!sourceFile.exists()) return@forEachIndexed
                    emitToast("Converting ${idx + 1}/${targets.size}: ${record.title}...", false)
                    val outTitle = com.example.ui.library.BatchNameTemplate.format(
                        template = nameTemplate,
                        title = record.title,
                        artist = record.artist,
                        format = targetFormat,
                        normalized = normalizeLufs
                    )
                    val ok = runAudioTransform(
                        record = record,
                        sourceFile = sourceFile,
                        targetFormat = targetFormat,
                        newTitle = outTitle,
                        trim = null,
                        effects = fx,
                        suppressUiFinish = true,
                        successMessage = ""
                    )
                    if (ok) succeeded++
                }
                refreshStorageStats()
                val label = if (normalizeLufs) "${targetFormat.label} (-14 LUFS)" else targetFormat.label
                emitToast("Batch converted $succeeded/${targets.size} tracks to $label.", false)
            } finally {
                uiState.update { it.copy(isDetailBusy = false) }
            }
        }
    }

    internal suspend fun runAudioTransform(
        record: AudioEntity,
        sourceFile: File,
        targetFormat: OutputFormat,
        newTitle: String,
        trim: Trim?,
        effects: Effects = Effects(),
        channelsOverride: Int? = null,
        collectionOverride: String? = null,
        suppressUiFinish: Boolean = false,
        successMessage: String,
        onRecordSaved: (suspend (AudioEntity) -> Unit)? = null
    ): Boolean {
        val jobId = UUID.randomUUID().toString()
        var tempFile: File? = null
        try {
            val sourceUri = FileProvider.getUriForFile(
                application,
                "${application.packageName}.provider",
                sourceFile
            )
            val probe = MediaProber.probe(application, sourceUri)
            if (!probe.isConvertible) {
                throw IllegalStateException(probe.probeError ?: "Audio stream could not be decoded.")
            }

            val baseName = newTitle.replace(Regex("""[^\w.-]"""), "_")
            val jobSpec = JobSpec(
                jobId = jobId,
                sourceId = sourceUri.toString(),
                format = targetFormat,
                bitrateKbps = if (targetFormat.hasBitrate) record.bitrateKbps.coerceAtLeast(128) else null,
                sampleRateHz = record.sampleRateHz,
                channels = channelsOverride ?: record.channels,
                selectedAudioTrackIndex = 0,
                trim = trim,
                effects = effects,
                outputBaseName = baseName,
                artist = record.artist,
                album = record.album
            )

            val engine = engineRouter.select(jobSpec, probe)
            val resolvedExt = engineRouter.resolveExtension(jobSpec, probe)
            val resolvedMime = engineRouter.resolveMime(jobSpec, probe)
            val resolvedTempFile = outputRepository.jobTempFile(jobId, resolvedExt)
            tempFile = resolvedTempFile

            var finishedEvent: EngineEvent.Finished? = null
            engine.run(application, jobSpec, probe, resolvedTempFile).collect { event ->
                if (event is EngineEvent.Finished) {
                    finishedEvent = event
                }
            }

            val finished = finishedEvent ?: throw IllegalStateException("Audio processing did not complete.")
            if (!outputRepository.verifyTemp(resolvedTempFile, finished.durationMs)) {
                throw IllegalStateException("Generated audio file failed verification.")
            }

            val coverBytes = withContext(Dispatchers.IO) { readCoverBytes(record.albumArtUri) }
            withContext(Dispatchers.IO) {
                AudioTagger.writeTags(
                    file = resolvedTempFile,
                    formatExt = resolvedExt,
                    title = newTitle,
                    artist = record.artist,
                    album = record.album,
                    genre = record.genre,
                    year = record.year,
                    coverBytes = coverBytes
                )
            }

            val published = outputRepository.publish(
                tempFile = resolvedTempFile,
                finalName = "${baseName}_${System.currentTimeMillis()}.$resolvedExt",
                mimeType = resolvedMime,
                artist = record.artist,
                album = record.album
            ).getOrThrow()

            val newRecord = AudioEntity(
                title = newTitle,
                artist = record.artist,
                album = record.album,
                genre = record.genre,
                year = record.year,
                albumArtUri = record.albumArtUri,
                originalFileName = record.originalFileName,
                outputFileName = published.file.name,
                filePath = published.file.absolutePath,
                uriString = published.uri.toString(),
                format = resolvedExt,
                bitrateKbps = finished.bitrateKbps,
                sampleRateHz = finished.sampleRate,
                channels = finished.channels,
                durationMs = finished.durationMs,
                fileSizeBytes = published.file.length(),
                waveformPoints = finished.waveformPoints,
                transcriptText = if (trim == null) record.transcriptText else "",
                lyricsText = if (trim == null) record.lyricsText else "",
                collectionName = collectionOverride ?: record.collectionName
            )

            audioRepository.insertRecord(newRecord)
            onRecordSaved?.invoke(newRecord)
            if (!suppressUiFinish) {
                refreshStorageStats()
                if (successMessage.isNotBlank()) emitToast(successMessage, false)
            }
            return true
        } catch (ce: CancellationException) {
            tempFile?.delete()
            throw ce
        } catch (e: Exception) {
            tempFile?.delete()
            ErrorLogManager.recordNonFatal(
                tag = "audio_transform",
                throwable = e,
                title = "Audio Transform Failed",
                severity = ErrorSeverity.ERROR,
                contextMap = mapOf("targetFormat" to targetFormat.name, "hasTrim" to (trim != null).toString())
            )
            if (!suppressUiFinish) {
                emitToast("Processing failed: ${e.localizedMessage ?: "Unsupported operation"}", false)
            }
            return false
        } finally {
            if (!suppressUiFinish) {
                uiState.update { it.copy(isDetailBusy = false) }
            }
        }
    }

    fun runVoiceoverDucking(
        voiceoverRecord: AudioEntity,
        musicBedRecord: AudioEntity,
        outputTitle: String,
        outputFormat: OutputFormat,
        duckDepthDb: Float,
        bedBaseGain: Float,
        threshold: Float,
        loopBed: Boolean
    ) {
        if (uiState.value.duckingProgress != null) return
        ErrorLogManager.recordBreadcrumb("Ducking", "Started voiceover ducking mix (${outputFormat.name})")
        scope.launch {
            val cleanTitle = outputTitle.trim().ifEmpty { "${voiceoverRecord.title} (Ducked Mix)" }
            val ext = if (outputFormat == OutputFormat.WAV) "wav" else "m4a"
            val tempOut = File(application.cacheDir, "duck_out_${System.currentTimeMillis()}.$ext")
            uiState.update { it.copy(duckingProgress = 0.05f, duckingStage = "Starting sidechain mixer...") }

            val res = VoiceoverDuckingEngine.mix(
                context = application,
                spec = VoiceoverDuckingSpec(
                    voiceoverFile = File(voiceoverRecord.filePath),
                    musicBedFile = File(musicBedRecord.filePath),
                    outFile = tempOut,
                    outputFormat = outputFormat,
                    duckDepthDb = duckDepthDb,
                    threshold = threshold,
                    bedBaseGain = bedBaseGain,
                    loopBedToMatchVoice = loopBed
                ),
                onProgress = { frac, stage ->
                    uiState.update { it.copy(duckingProgress = frac, duckingStage = stage) }
                }
            )

            res.onSuccess { mixed ->
                val coverBytes = withContext(Dispatchers.IO) { readCoverBytes(voiceoverRecord.albumArtUri) }
                withContext(Dispatchers.IO) {
                    AudioTagger.writeTags(
                        file = mixed.file,
                        formatExt = mixed.formatExt,
                        title = cleanTitle,
                        artist = voiceoverRecord.artist,
                        album = "Voiceover Studio",
                        genre = "Podcast",
                        year = "",
                        coverBytes = coverBytes
                    )
                }
                val safeName = cleanTitle.replace(Regex("""[^\w.-]"""), "_")
                val published = withContext(Dispatchers.IO) {
                    outputRepository.publish(
                        tempFile = mixed.file,
                        finalName = "${safeName}_${System.currentTimeMillis()}.${mixed.formatExt}",
                        mimeType = mixed.mimeType,
                        artist = voiceoverRecord.artist,
                        album = "Voiceover Studio"
                    )
                }.getOrNull()

                if (published != null) {
                    audioRepository.insertRecord(
                        AudioEntity(
                            title = cleanTitle,
                            artist = voiceoverRecord.artist,
                            album = "Voiceover Studio",
                            genre = "Podcast",
                            albumArtUri = voiceoverRecord.albumArtUri,
                            originalFileName = "${voiceoverRecord.title} + ${musicBedRecord.title}",
                            outputFileName = published.file.name,
                            filePath = published.file.absolutePath,
                            uriString = published.uri.toString(),
                            format = mixed.formatExt,
                            bitrateKbps = mixed.bitrateKbps,
                            sampleRateHz = mixed.sampleRateHz,
                            channels = mixed.channels,
                            durationMs = mixed.durationMs,
                            fileSizeBytes = published.file.length(),
                            waveformPoints = mixed.waveformPoints,
                            collectionName = "Voiceover Studio"
                        )
                    )
                    refreshStorageStats()
                    uiState.update {
                        it.copy(
                            showVoiceoverDuckSheet = false,
                            duckingProgress = null,
                            duckingStage = null,
                            activeTab = Tab.LIBRARY
                        )
                    }
                    emitToast("Voiceover ducked mix saved to Library.", false)
                } else {
                    tempOut.delete()
                    ErrorLogManager.recordNonFatal(
                        tag = "voiceover_duck_publish",
                        title = "Voiceover Mix Publish Failed",
                        message = "Failed to publish mixed audio.",
                        severity = ErrorSeverity.ERROR
                    )
                    uiState.update { it.copy(duckingProgress = null, duckingStage = null) }
                    emitToast("Failed to publish mixed audio.", false)
                }
            }.onFailure { err ->
                tempOut.delete()
                ErrorLogManager.recordNonFatal(
                    tag = "voiceover_duck",
                    throwable = err,
                    title = "Voiceover Ducking Mix Failed",
                    severity = ErrorSeverity.ERROR,
                    contextMap = mapOf("format" to outputFormat.name)
                )
                uiState.update { it.copy(duckingProgress = null, duckingStage = null) }
                emitToast("Ducking mix failed: ${err.localizedMessage ?: "Unsupported input"}", false)
            }
        }
    }

    fun saveMultiTrackMixResult(outputTitle: String, mixed: VoiceoverDuckingResult) {
        val cleanTitle = outputTitle.trim().ifEmpty { "Studio Mix" }
        scope.launch {
            val safeName = cleanTitle.replace(Regex("""[^\w.-]"""), "_")
            val published = withContext(Dispatchers.IO) {
                AudioTagger.writeTags(
                    file = mixed.file,
                    formatExt = mixed.formatExt,
                    title = cleanTitle,
                    artist = "AuraExtract Studio",
                    album = "Multi-Track Mixer",
                    genre = "Podcast",
                    year = "",
                    coverBytes = null
                )
                outputRepository.publish(
                    tempFile = mixed.file,
                    finalName = "${safeName}_${System.currentTimeMillis()}.${mixed.formatExt}",
                    mimeType = mixed.mimeType,
                    artist = "AuraExtract Studio",
                    album = "Multi-Track Mixer"
                )
            }.getOrNull()

            if (published != null) {
                audioRepository.insertRecord(
                    AudioEntity(
                        title = cleanTitle,
                        artist = "AuraExtract Studio",
                        album = "Multi-Track Mixer",
                        genre = "Podcast",
                        originalFileName = cleanTitle,
                        outputFileName = published.file.name,
                        filePath = published.file.absolutePath,
                        uriString = published.uri.toString(),
                        format = mixed.formatExt,
                        bitrateKbps = mixed.bitrateKbps,
                        sampleRateHz = mixed.sampleRateHz,
                        channels = mixed.channels,
                        durationMs = mixed.durationMs,
                        fileSizeBytes = published.file.length(),
                        waveformPoints = mixed.waveformPoints,
                        collectionName = "Multi-Track Mixer"
                    )
                )
                refreshStorageStats()
                uiState.update {
                    it.copy(
                        showMultiTrackMixerSheet = false,
                        pendingMixerPreloadRecord = null,
                        activeTab = Tab.LIBRARY
                    )
                }
                emitToast("Multi-track mix saved to Library.", false)
            } else {
                ErrorLogManager.recordNonFatal(
                    tag = "multitrack_mix_publish",
                    title = "Multi-Track Mix Publish Failed",
                    message = "Failed to publish bounced multi-track mix.",
                    severity = ErrorSeverity.ERROR
                )
                emitToast("Failed to save multi-track mix.", false)
            }
        }
    }
}
