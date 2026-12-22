package com.example.export

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.room.withTransaction
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.BookmarkEntity
import com.example.data.CaptureWorkflowMode
import com.example.data.PlaylistEntity
import com.example.data.PlaylistTrackCrossRef
import com.example.data.SettingsRepository
import com.example.data.ShareWorkflowMode
import com.example.domain.OutputFormat
import com.example.dsp.EqualizerState
import com.example.ui.RepeatMode
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupRestoreSummary(
    val tracksImported: Int,
    val playlistsImported: Int,
    val bookmarksImported: Int
)

object StudioBackupManager {

    private const val MANIFEST_NAME = "studio_manifest.json"

    suspend fun exportFullBackup(
        context: Context,
        targetUri: Uri,
        audioRepository: AudioRepository,
        settingsRepository: SettingsRepository,
        onProgress: (Float) -> Unit = {}
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val records = audioRepository.getAllRecordsSnapshot()
            val bookmarks = audioRepository.getAllBookmarksSnapshot()
            val playlists = audioRepository.getAllPlaylistsSnapshot()
            val playlistItems = audioRepository.getAllPlaylistItemsSnapshot()

            val appearance = settingsRepository.appearance.first().name
            val reduceMotion = settingsRepository.reduceMotion.first()
            val reduceTransparency = settingsRepository.reduceTransparency.first()
            val accent = settingsRepository.accentPalette.first().name
            val dynamicTint = settingsRepository.dynamicArtworkTint.first()
            val naming = settingsRepository.namingTemplate.first()
            val defFmt = settingsRepository.defaultFormat.first().name
            val defPreset = settingsRepository.defaultPreset.first()
            val eqState = settingsRepository.equalizerState.first()
            val shuffle = settingsRepository.isShuffleEnabled.first()
            val repeatMode = settingsRepository.repeatMode.first().name
            val autoNext = settingsRepository.autoPlayNext.first()
            val captureMode = settingsRepository.captureWorkflowMode.first().name
            val shareMode = settingsRepository.shareWorkflowMode.first().name

            val manifest = JSONObject().apply {
                put("version", 2)
                put("exportedAtMs", System.currentTimeMillis())
                put("settings", JSONObject().apply {
                    put("appearance", appearance)
                    put("reduceMotion", reduceMotion)
                    put("reduceTransparency", reduceTransparency)
                    put("accentPalette", accent)
                    put("dynamicArtworkTint", dynamicTint)
                    put("namingTemplate", naming)
                    put("defaultFormat", defFmt)
                    put("defaultPreset", defPreset)
                    put("eqEnabled", eqState.isEnabled)
                    put("eqPreset", eqState.presetName)
                    put("eqBands", eqState.bandLevels.joinToString(","))
                    put("eqBassBoost", eqState.bassBoostStrength)
                    put("eqVocalEnhancer", eqState.vocalEnhancer)
                    put("playbackShuffle", shuffle)
                    put("playbackRepeat", repeatMode)
                    put("playbackAutoNext", autoNext)
                    put("captureWorkflowMode", captureMode)
                    put("shareWorkflowMode", shareMode)
                })
            }

            val tracksArr = JSONArray()
            val usedAudioEntries = mutableSetOf<String>()
            val usedCoverEntries = mutableSetOf<String>()

            context.contentResolver.openOutputStream(targetUri)?.use { rawOut ->
                ZipOutputStream(rawOut).use { zos ->
                    val totalItems = (records.size + 1).coerceAtLeast(1)

                    records.forEachIndexed { idx, rec ->
                        val syncId = rec.effectiveSyncId()
                        val audioFile = File(rec.filePath)
                        var audioEntryPath = ""
                        if (audioFile.exists() && audioFile.isFile) {
                            val candidate = "audio/${sanitizeZipName(rec.outputFileName.ifBlank { "${syncId}.${rec.format}" })}"
                            audioEntryPath = uniqueZipEntry(candidate, usedAudioEntries)
                            zos.putNextEntry(ZipEntry(audioEntryPath))
                            FileInputStream(audioFile).use { it.copyTo(zos) }
                            zos.closeEntry()
                        }

                        var coverEntryPath = ""
                        if (!rec.albumArtUri.isNullOrBlank()) {
                            val uri = rec.albumArtUri.toUri()
                            val uriPath = uri.path
                            if (uri.scheme == "file" && !uriPath.isNullOrBlank()) {
                                val coverFile = File(uriPath)
                                if (coverFile.exists() && coverFile.isFile) {
                                    val cCandidate = "covers/${sanitizeZipName(coverFile.name)}"
                                    coverEntryPath = uniqueZipEntry(cCandidate, usedCoverEntries)
                                    zos.putNextEntry(ZipEntry(coverEntryPath))
                                    FileInputStream(coverFile).use { it.copyTo(zos) }
                                    zos.closeEntry()
                                }
                            } else if (uri.scheme == "content") {
                                runCatching {
                                    context.contentResolver.openInputStream(uri)?.use { coverIn ->
                                        val cCandidate = "covers/${sanitizeZipName("${syncId}_cover.jpg")}"
                                        coverEntryPath = uniqueZipEntry(cCandidate, usedCoverEntries)
                                        zos.putNextEntry(ZipEntry(coverEntryPath))
                                        coverIn.copyTo(zos)
                                        zos.closeEntry()
                                    }
                                }
                            }
                        }

                        tracksArr.put(JSONObject().apply {
                            put("oldId", rec.id)
                            put("syncId", syncId)
                            put("title", rec.title)
                            put("artist", rec.artist)
                            put("album", rec.album)
                            put("genre", rec.genre)
                            put("year", rec.year)
                            put("originalFileName", rec.originalFileName)
                            put("outputFileName", rec.outputFileName)
                            put("format", rec.format)
                            put("bitrateKbps", rec.bitrateKbps)
                            put("sampleRateHz", rec.sampleRateHz)
                            put("channels", rec.channels)
                            put("durationMs", rec.durationMs)
                            put("fileSizeBytes", rec.fileSizeBytes)
                            put("favorite", rec.favorite)
                            put("timestamp", rec.timestamp)
                            put("updatedAtMs", rec.updatedAtMs)
                            put("waveformPoints", rec.waveformPoints)
                            put("transcriptText", rec.transcriptText)
                            put("lyricsText", rec.lyricsText)
                            put("collectionName", rec.collectionName)
                            put("smartTags", rec.smartTags)
                            put("aiSummary", rec.aiSummary)
                            put("audioEntry", audioEntryPath)
                            put("coverEntry", coverEntryPath)
                            put("playbackSpeed", rec.playbackSpeed.toDouble())
                            put("playbackPitch", rec.playbackPitch.toDouble())
                            if (rec.loopStartMs != null) put("loopStartMs", rec.loopStartMs)
                            if (rec.loopEndMs != null) put("loopEndMs", rec.loopEndMs)
                        })
                        onProgress(((idx + 1).toFloat() / totalItems) * 0.9f)
                    }

                    val bookmarksArr = JSONArray()
                    bookmarks.forEach { bm ->
                        bookmarksArr.put(JSONObject().apply {
                            put("oldRecordId", bm.recordId)
                            put("positionMs", bm.positionMs)
                            put("label", bm.label)
                            put("createdAt", bm.createdAt)
                            put("syncId", bm.syncId)
                        })
                    }

                    val playlistsArr = JSONArray()
                    val itemsByPl = playlistItems.groupBy { it.playlistId }
                    playlists.forEach { pl ->
                        val refIds = itemsByPl[pl.id].orEmpty().sortedBy { it.sortOrder }.map { it.recordId }
                        playlistsArr.put(JSONObject().apply {
                            put("name", pl.name)
                            put("description", pl.description)
                            put("accentHex", pl.accentHex)
                            put("syncId", pl.effectiveSyncId())
                            put("createdAtMs", pl.createdAtMs)
                            put("updatedAtMs", pl.updatedAtMs)
                            put("oldRecordIds", JSONArray(refIds))
                        })
                    }

                    manifest.put("tracks", tracksArr)
                    manifest.put("bookmarks", bookmarksArr)
                    manifest.put("playlists", playlistsArr)

                    zos.putNextEntry(ZipEntry(MANIFEST_NAME))
                    zos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
            } ?: error("Unable to open backup destination.")
            onProgress(1f)
            records.size
        }
    }

    suspend fun restoreFullBackup(
        context: Context,
        sourceUri: Uri,
        db: AppDatabase,
        settingsRepository: SettingsRepository,
        onProgress: (Float) -> Unit = {}
    ): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        val tempExtractDir = File(context.cacheDir, "restore_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            var manifestJson: JSONObject? = null
            val extractedEntries = mutableMapOf<String, File>()
            val copyBuf = ByteArray(32 * 1024)
            var totalExtractedBytes = 0L
            val maxArchiveBytes = 4L * 1024L * 1024L * 1024L // 4 GB safety guard
            val maxManifestBytes = 16 * 1024 * 1024

            context.contentResolver.openInputStream(sourceUri)?.use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        coroutineContext.ensureActive()
                        val name = entry.name
                        if (!entry.isDirectory && name.isNotBlank()) {
                            if (name == MANIFEST_NAME) {
                                val manifestFile = File(tempExtractDir, MANIFEST_NAME)
                                var manifestTotal = 0
                                FileOutputStream(manifestFile).use { out ->
                                    while (true) {
                                        val r = zis.read(copyBuf)
                                        if (r <= 0) break
                                        manifestTotal += r
                                        if (manifestTotal > maxManifestBytes) {
                                            error("Backup manifest exceeds allowed size.")
                                        }
                                        out.write(copyBuf, 0, r)
                                    }
                                }
                                manifestJson = JSONObject(manifestFile.readText(Charsets.UTF_8))
                            } else {
                                val target = File(tempExtractDir, name)
                                val canonicalBase = tempExtractDir.canonicalPath + File.separator
                                if (target.canonicalPath.startsWith(canonicalBase)) {
                                    target.parentFile?.mkdirs()
                                    FileOutputStream(target).use { out ->
                                        while (true) {
                                            val r = zis.read(copyBuf)
                                            if (r <= 0) break
                                            totalExtractedBytes += r
                                            if (totalExtractedBytes > maxArchiveBytes) {
                                                error("Backup archive exceeds supported size limit.")
                                            }
                                            out.write(copyBuf, 0, r)
                                        }
                                    }
                                    extractedEntries[name] = target
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: error("Unable to open backup file.")

            val manifest = manifestJson ?: error("Selected archive is missing $MANIFEST_NAME.")
            onProgress(0.35f)

            val audioDir = File(context.filesDir, "audio").apply { if (!exists()) mkdirs() }
            val coverDir = File(context.filesDir, "covers").apply { if (!exists()) mkdirs() }
            val dao = db.audioRecordDao()

            var tracksAdded = 0
            var playlistsAdded = 0
            var bookmarksAdded = 0

            val oldIdToNewId = mutableMapOf<Long, Long>()

            db.withTransaction {
                val tracksArr = manifest.optJSONArray("tracks") ?: JSONArray()
                for (i in 0 until tracksArr.length()) {
                    val tObj = tracksArr.optJSONObject(i) ?: continue
                    val oldId = tObj.optLong("oldId", -1L)
                    val syncId = tObj.optString("syncId", "")
                    val existing = if (syncId.isNotBlank()) dao.getRecordBySyncId(syncId) else null
                    if (existing != null) {
                        if (oldId > 0) oldIdToNewId[oldId] = existing.id
                        continue
                    }

                    val audioEntryName = tObj.optString("audioEntry", "")
                    val extractedAudio = extractedEntries[audioEntryName]
                    if (extractedAudio == null || !extractedAudio.exists()) continue

                    val outName = tObj.optString("outputFileName", "restored_$i.m4a").ifBlank { "restored_$i.m4a" }
                    val destAudio = uniqueFile(audioDir, outName)
                    extractedAudio.copyTo(destAudio, overwrite = false)

                    val coverEntryName = tObj.optString("coverEntry", "")
                    val extractedCover = extractedEntries[coverEntryName]
                    val destCoverUri = if (extractedCover != null && extractedCover.exists()) {
                        val destCover = uniqueFile(coverDir, extractedCover.name)
                        extractedCover.copyTo(destCover, overwrite = false)
                        Uri.fromFile(destCover).toString()
                    } else null

                    val newId = dao.insertRecord(
                        AudioEntity(
                            title = tObj.optString("title", "Restored Track"),
                            artist = tObj.optString("artist", "Video to Audio Tool"),
                            album = tObj.optString("album", ""),
                            genre = tObj.optString("genre", "General"),
                            year = tObj.optString("year", ""),
                            albumArtUri = destCoverUri,
                            originalFileName = tObj.optString("originalFileName", outName),
                            outputFileName = destAudio.name,
                            filePath = destAudio.absolutePath,
                            uriString = Uri.fromFile(destAudio).toString(),
                            format = tObj.optString("format", "m4a"),
                            bitrateKbps = tObj.optInt("bitrateKbps", 192),
                            sampleRateHz = tObj.optInt("sampleRateHz", 44100),
                            channels = tObj.optInt("channels", 2),
                            durationMs = tObj.optLong("durationMs", 0L),
                            fileSizeBytes = destAudio.length(),
                            favorite = tObj.optBoolean("favorite", false),
                            timestamp = tObj.optLong("timestamp", System.currentTimeMillis()),
                            waveformPoints = tObj.optString("waveformPoints", ""),
                            transcriptText = tObj.optString("transcriptText", ""),
                            lyricsText = tObj.optString("lyricsText", ""),
                            collectionName = tObj.optString("collectionName", ""),
                            smartTags = tObj.optString("smartTags", ""),
                            aiSummary = tObj.optString("aiSummary", ""),
                            syncId = syncId,
                            updatedAtMs = tObj.optLong("updatedAtMs", System.currentTimeMillis()),
                            playbackSpeed = tObj.optDouble("playbackSpeed", 1.0).toFloat().coerceIn(0.5f, 3.0f),
                            playbackPitch = tObj.optDouble("playbackPitch", 1.0).toFloat().coerceIn(0.5f, 2.5f),
                            loopStartMs = if (tObj.has("loopStartMs") && !tObj.isNull("loopStartMs")) tObj.optLong("loopStartMs") else null,
                            loopEndMs = if (tObj.has("loopEndMs") && !tObj.isNull("loopEndMs")) tObj.optLong("loopEndMs") else null
                        )
                    )
                    if (oldId > 0) oldIdToNewId[oldId] = newId
                    tracksAdded++
                }

                val bookmarksArr = manifest.optJSONArray("bookmarks") ?: JSONArray()
                for (i in 0 until bookmarksArr.length()) {
                    val bObj = bookmarksArr.optJSONObject(i) ?: continue
                    val mappedRecId = oldIdToNewId[bObj.optLong("oldRecordId", -1L)] ?: continue
                    dao.insertBookmark(
                        BookmarkEntity(
                            recordId = mappedRecId,
                            positionMs = bObj.optLong("positionMs", 0L),
                            label = bObj.optString("label", ""),
                            createdAt = bObj.optLong("createdAt", System.currentTimeMillis()),
                            syncId = bObj.optString("syncId", "")
                        )
                    )
                    bookmarksAdded++
                }

                val existingPlaylists = dao.getAllPlaylistsSnapshot().map { it.syncId }.filter { it.isNotBlank() }.toSet()
                val playlistsArr = manifest.optJSONArray("playlists") ?: JSONArray()
                for (i in 0 until playlistsArr.length()) {
                    val pObj = playlistsArr.optJSONObject(i) ?: continue
                    val pSync = pObj.optString("syncId", "")
                    if (pSync.isNotBlank() && pSync in existingPlaylists) continue

                    val newPlId = dao.insertPlaylist(
                        PlaylistEntity(
                            name = pObj.optString("name", "Restored Playlist"),
                            description = pObj.optString("description", ""),
                            accentHex = pObj.optString("accentHex", "#007AFF"),
                            syncId = pSync,
                            createdAtMs = pObj.optLong("createdAtMs", System.currentTimeMillis()),
                            updatedAtMs = pObj.optLong("updatedAtMs", System.currentTimeMillis())
                        )
                    )
                    val recIds = pObj.optJSONArray("oldRecordIds") ?: JSONArray()
                    var order = 0
                    for (j in 0 until recIds.length()) {
                        val mappedId = oldIdToNewId[recIds.optLong(j, -1L)] ?: continue
                        dao.insertPlaylistItem(
                            PlaylistTrackCrossRef(
                                playlistId = newPlId,
                                recordId = mappedId,
                                sortOrder = order++
                            )
                        )
                    }
                    playlistsAdded++
                }
            }

            // Restore Studio settings if present
            manifest.optJSONObject("settings")?.let { s ->
                runCatching {
                    AppearanceMode.valueOf(s.optString("appearance", "SYSTEM"))
                }.getOrNull()?.let { settingsRepository.setAppearance(it) }
                if (s.has("reduceMotion")) {
                    settingsRepository.setReduceMotion(s.optBoolean("reduceMotion", false))
                }
                if (s.has("reduceTransparency")) {
                    settingsRepository.setReduceTransparency(s.optBoolean("reduceTransparency", false))
                } else if (s.has("reduceMotion")) {
                    settingsRepository.setReduceTransparency(s.optBoolean("reduceMotion", false))
                }
                StudioAccentPalette.entries.firstOrNull { it.name == s.optString("accentPalette", "") }
                    ?.let { settingsRepository.setAccentPalette(it) }
                if (s.has("dynamicArtworkTint")) {
                    settingsRepository.setDynamicArtworkTint(s.optBoolean("dynamicArtworkTint", true))
                }
                val tmpl = s.optString("namingTemplate", "")
                if (tmpl.isNotBlank()) settingsRepository.setNamingTemplate(tmpl)
                runCatching {
                    OutputFormat.valueOf(s.optString("defaultFormat", "M4A"))
                }.getOrNull()?.let { settingsRepository.setDefaultFormat(it) }
                val preset = s.optString("defaultPreset", "")
                if (preset.isNotBlank()) settingsRepository.setDefaultPreset(preset)
                if (s.has("eqEnabled") || s.has("eqPreset") || s.has("eqBands")) {
                    val bands = s.optString("eqBands", "0,0,0,0,0")
                        .split(",")
                        .mapNotNull { it.toIntOrNull() }
                        .take(5)
                        .let { if (it.size == 5) it else listOf(0, 0, 0, 0, 0) }
                    settingsRepository.setEqualizerState(
                        EqualizerState(
                            isEnabled = s.optBoolean("eqEnabled", false),
                            presetName = s.optString("eqPreset", "Flat").ifBlank { "Flat" },
                            bandLevels = bands,
                            bassBoostStrength = s.optInt("eqBassBoost", 0).coerceIn(0, 1000),
                            vocalEnhancer = s.optBoolean("eqVocalEnhancer", false)
                        )
                    )
                }
                if (s.has("playbackShuffle")) {
                    settingsRepository.setShuffleEnabled(s.optBoolean("playbackShuffle", false))
                }
                runCatching {
                    RepeatMode.valueOf(s.optString("playbackRepeat", RepeatMode.OFF.name))
                }.getOrNull()?.let { settingsRepository.setRepeatMode(it) }
                if (s.has("playbackAutoNext")) {
                    settingsRepository.setAutoPlayNext(s.optBoolean("playbackAutoNext", true))
                }
                runCatching {
                    CaptureWorkflowMode.valueOf(s.optString("captureWorkflowMode", ""))
                }.getOrNull()?.let { settingsRepository.setCaptureWorkflowMode(it) }
                runCatching {
                    ShareWorkflowMode.valueOf(s.optString("shareWorkflowMode", ""))
                }.getOrNull()?.let { settingsRepository.setShareWorkflowMode(it) }
            }

            onProgress(1f)
            Result.success(
                BackupRestoreSummary(
                    tracksImported = tracksAdded,
                    playlistsImported = playlistsAdded,
                    bookmarksImported = bookmarksAdded
                )
            )
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            Result.failure(t)
        } finally {
            runCatching { tempExtractDir.deleteRecursively() }
        }
    }

    private fun sanitizeZipName(raw: String): String =
        raw.replace(Regex("""[^\w.-]"""), "_").ifBlank { "file" }

    private fun uniqueZipEntry(candidate: String, used: MutableSet<String>): String {
        if (used.add(candidate)) return candidate
        val base = candidate.substringBeforeLast('.', candidate)
        val ext = candidate.substringAfterLast('.', "")
        var i = 1
        while (true) {
            val next = if (ext.isNotEmpty()) "${base}_$i.$ext" else "${base}_$i"
            if (used.add(next)) return next
            i++
        }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, sanitizeZipName(name))
        if (!f.exists()) return f
        val base = f.nameWithoutExtension
        val ext = f.extension
        var idx = 1
        while (f.exists()) {
            f = File(dir, if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx")
            idx++
        }
        return f
    }
}
