package com.example

import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiAudioAssistant
import com.example.cloud.CloudSyncViewModel
import com.example.cloud.CloudTrack
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.SettingsRepository
import com.example.domain.AudioTrack
import com.example.domain.JobSpec
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.StorageStats
import com.example.engine.MuxedAudioEngine
import com.example.engine.StreamCopyEngine
import com.example.engine.WavEngine
import com.example.export.AudioTagger
import com.example.export.LocalWifiServer
import com.example.export.StudioBackupManager
import com.example.export.WifiShareSession
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioTheme
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Implements(android.media.MediaExtractor::class)
class ShadowTrackingMediaExtractor {
    @Implementation
    fun __constructor__() {
        constructedCount.incrementAndGet()
    }

    @Implementation
    fun setDataSource(fd: FileDescriptor) {
        if (throwOnSetDataSource) {
            throw IllegalStateException("Injected extractor failure for release() verification")
        }
    }

    @Implementation
    fun release() {
        releaseCount.incrementAndGet()
    }

    companion object {
        val constructedCount = AtomicInteger(0)
        val releaseCount = AtomicInteger(0)
        @Volatile
        var throwOnSetDataSource = false

        fun reset() {
            constructedCount.set(0)
            releaseCount.set(0)
            throwOnSetDataSource = false
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhaseFourVerificationTests {

    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun cleanUpShadows() {
        ShadowTrackingMediaExtractor.reset()
    }

    @Test
    @Config(sdk = [36], shadows = [ShadowTrackingMediaExtractor::class])
    fun engines_releaseExtractorInFinallyBlockWhenSourceOpenOrExtractorFails() = runBlocking {
        ShadowTrackingMediaExtractor.reset()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceFile = File.createTempFile("engine_err_src_", ".mp4", context.cacheDir)
        sourceFile.writeBytes(byteArrayOf(0, 0, 0, 24))
        val outFile = File.createTempFile("engine_err_out_", ".tmp", context.cacheDir)

        try {
            val probe = MediaProbe(
                uri = Uri.fromFile(sourceFile),
                displayName = "broken.mp4",
                sizeBytes = sourceFile.length(),
                mimeType = "video/mp4",
                durationMs = 5_000L,
                container = "mp4",
                videoCodec = "avc",
                audioTracks = listOf(AudioTrack(0, "aac", "en", 44100, 2, 128_000L, true))
            )

            ShadowTrackingMediaExtractor.throwOnSetDataSource = true

            val engines = listOf(
                MuxedAudioEngine() to OutputFormat.M4A,
                WavEngine() to OutputFormat.WAV,
                StreamCopyEngine() to OutputFormat.ORIGINAL
            )

            engines.forEachIndexed { idx, (engine, format) ->
                val spec = JobSpec(jobId = "err-$idx", sourceId = probe.uri.toString(), format = format)
                val result = runCatching { engine.run(context, spec, probe, outFile).collect() }
                assertTrue("${engine.id} should fail when extractor throws", result.isFailure)
            }

            assertEquals(3, ShadowTrackingMediaExtractor.constructedCount.get())
            assertEquals(3, ShadowTrackingMediaExtractor.releaseCount.get())
        } finally {
            sourceFile.delete()
            outFile.delete()
        }
    }

    @Test
    fun audioTagger_rejectsMalformedAndTruncatedContainersWithoutLeavingTempFiles() {
        val tempDir = createTempDirCompat("tagger_malformed_")
        try {
            listOf("wav", "mp3", "m4a", "flac", "ogg").forEach { ext ->
                val corrupt = File(tempDir, "truncated.$ext")
                corrupt.writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04, 0x05))
                val wrote = AudioTagger.writeTags(
                    file = corrupt,
                    formatExt = ext,
                    title = "Should Fail",
                    artist = "Tester"
                )
                assertFalse("Truncated $ext must fail safely", wrote)
                assertFalse(
                    "Temp file should be cleaned up on failure for $ext",
                    File(tempDir, "${corrupt.name}.tag.tmp").exists()
                )
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun studioBackupManager_rejectsCorruptAndMissingManifestZips_andPreservesPerTrackPlaybackPrefs() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val destDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settingsRepo = SettingsRepository(context)
        val tempDir = createTempDirCompat("backup_p4_")

        try {
            // 1. Corrupt non-ZIP bytes fail gracefully
            val corruptZip = File(tempDir, "not_a_zip.zip").apply {
                writeText("corrupted payload bytes")
            }
            val missingManifestResult = StudioBackupManager.restoreFullBackup(
                context = context,
                sourceUri = Uri.fromFile(corruptZip),
                db = destDb,
                settingsRepository = settingsRepo
            )
            assertTrue(missingManifestResult.isFailure)

            // 2. Valid ZIP without studio_manifest.json also fails cleanly
            val manifestlessZip = File(tempDir, "no_manifest.zip")
            ZipOutputStream(FileOutputStream(manifestlessZip)).use { zos ->
                zos.putNextEntry(ZipEntry("audio/hello.txt"))
                zos.write("hello".toByteArray())
                zos.closeEntry()
            }
            val noManifestRes = StudioBackupManager.restoreFullBackup(
                context = context,
                sourceUri = Uri.fromFile(manifestlessZip),
                db = destDb,
                settingsRepository = settingsRepo
            )
            assertTrue(noManifestRes.isFailure)
            assertTrue(
                noManifestRes.exceptionOrNull()?.message.orEmpty().contains("studio_manifest.json")
            )

            // 3. Valid round-trip preserves per-track speed, pitch, and A-B loop bounds
            val sampleAudio = File(tempDir, "track_prefs.m4a").apply {
                writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70))
            }
            val sourceRepo = AudioRepository(context, sourceDb.audioRecordDao())
            val id = sourceRepo.insertRecord(
                AudioEntity(
                    title = "Practice Loop",
                    artist = "Guitarist",
                    originalFileName = "riff.mp4",
                    outputFileName = "track_prefs.m4a",
                    filePath = sampleAudio.absolutePath,
                    uriString = Uri.fromFile(sampleAudio).toString(),
                    format = "m4a",
                    bitrateKbps = 192,
                    sampleRateHz = 44100,
                    channels = 2,
                    durationMs = 120_000L,
                    fileSizeBytes = sampleAudio.length(),
                    playbackSpeed = 1.25f,
                    playbackPitch = 0.9f,
                    loopStartMs = 14_500L,
                    loopEndMs = 38_000L
                )
            )
            assertTrue(id > 0L)

            val fullBackup = File(tempDir, "valid_backup.zip")
            StudioBackupManager.exportFullBackup(
                context = context,
                targetUri = Uri.fromFile(fullBackup),
                audioRepository = sourceRepo,
                settingsRepository = settingsRepo
            ).getOrThrow()

            val restoredSummary = StudioBackupManager.restoreFullBackup(
                context = context,
                sourceUri = Uri.fromFile(fullBackup),
                db = destDb,
                settingsRepository = settingsRepo
            ).getOrThrow()
            assertEquals(1, restoredSummary.tracksImported)

            val restoredTrack = destDb.audioRecordDao().getAllRecordsSnapshot().single()
            assertEquals(1.25f, restoredTrack.playbackSpeed, 0.001f)
            assertEquals(0.9f, restoredTrack.playbackPitch, 0.001f)
            assertEquals(14_500L, restoredTrack.loopStartMs)
            assertEquals(38_000L, restoredTrack.loopEndMs)
        } finally {
            sourceDb.close()
            destDb.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun localWifiServer_enforcesPinOnLiveHttpSocketAndShutsDownCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempFile = File.createTempFile("wifi_share_live_", ".m4a", context.cacheDir)
        val expectedBytes = "LIVE_M4A_AUDIO_STREAM_PAYLOAD".toByteArray(Charsets.UTF_8)
        tempFile.writeBytes(expectedBytes)

        val record = AudioEntity(
            id = 99L,
            title = "LAN Master",
            artist = "Studio",
            originalFileName = "lan.mp4",
            outputFileName = "lan_master.m4a",
            filePath = tempFile.absolutePath,
            uriString = Uri.fromFile(tempFile).toString(),
            format = "m4a",
            bitrateKbps = 192,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 12_000L,
            fileSizeBytes = expectedBytes.size.toLong(),
            transcriptText = "1\n00:00:01,000 --> 00:00:02,000\nHello LAN"
        )

        val server = LocalWifiServer(context, java.net.InetAddress.getLoopbackAddress())
        assertTrue(server.resolveWifiIpv4Address() is java.net.Inet4Address)
        val startedLatch = CountDownLatch(1)
        var startedSession: WifiShareSession? = null
        var startError: String? = null

        try {
            server.start(
                record = record,
                port = 18080,
                onStarted = { session ->
                    startedSession = session
                    startedLatch.countDown()
                },
                onError = { err ->
                    startError = err
                    startedLatch.countDown()
                }
            )
            val deadline = System.currentTimeMillis() + 5_000L
            while (startedLatch.count > 0 && System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                if (startedLatch.await(25, TimeUnit.MILLISECONDS)) break
            }
            assertTrue("Server did not invoke start callback", startedLatch.count == 0L)
            val session = startedSession
            assertNotNull("Expected WifiShareSession, got error: $startError", session)
            requireNotNull(session)
            assertTrue(session.pin.matches(Regex("\\d{4}")))
            assertTrue(session.qrUrl.endsWith("/?pin=${session.pin}"))
            assertTrue(server.isRunning)

            // 1. Unauthenticated /download -> 401
            assertEquals(401, httpStatus("${session.baseUrl}/download"))
            // 2. Wrong PIN -> 401
            val wrongPin = if (session.pin == "0000") "9999" else "0000"
            assertEquals(401, httpStatus("${session.baseUrl}/download?pin=$wrongPin"))
            // 3. Unauthenticated /bundle.zip -> 401
            assertEquals(401, httpStatus("${session.baseUrl}/bundle.zip"))

            // 4. Landing without PIN shows prompt, NOT download URL
            val pinGateHtml = httpGetText("${session.baseUrl}/")
            assertTrue(pinGateHtml.contains("Unlock Local Transfer"))
            assertFalse(pinGateHtml.contains("/download?pin=${session.pin}"))

            // 5. Landing with valid PIN shows download actions
            val unlockedHtml = httpGetText(session.qrUrl)
            assertTrue(unlockedHtml.contains("/download?pin=${session.pin}"))
            assertTrue(unlockedHtml.contains("/bundle.zip?pin=${session.pin}"))

            // 6. Authenticated /download returns exact bytes
            val downloaded = httpGetBytes("${session.baseUrl}/download?pin=${session.pin}")
            assertEquals(expectedBytes.toList(), downloaded.toList())

            // 7. Authenticated /bundle.zip streams valid zip
            val zipBytes = httpGetBytes("${session.baseUrl}/bundle.zip?pin=${session.pin}")
            val entryNames = mutableListOf<String>()
            ZipInputStream(zipBytes.inputStream()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    entryNames.add(entry.name)
                    zis.closeEntry()
                }
            }
            assertTrue("lan_master.m4a" in entryNames)
            assertTrue("metadata.txt" in entryNames)

            server.stop()
            assertFalse(server.isRunning)
        } finally {
            server.stop()
            tempFile.delete()
        }
    }

    @Test
    fun cloudSyncAndAiErrorMapping_resolveConflictsAndExplainAppCheckAndBlazeQuota() {
        val localOlder = AudioEntity(
            id = 5L,
            title = "Local Title",
            artist = "Local Artist",
            genre = "Podcast",
            originalFileName = "ep.mp4",
            outputFileName = "ep.m4a",
            filePath = "/tmp/ep.m4a",
            uriString = "file:///tmp/ep.m4a",
            format = "m4a",
            bitrateKbps = 192,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 60_000L,
            fileSizeBytes = 100_000L,
            syncId = "track-5",
            updatedAtMs = 100_000L
        )
        val cloudNewer = CloudTrack(
            id = "track-5",
            userId = "uid-1",
            title = "Edited On Tablet",
            artist = "Host",
            genre = "Interview",
            favorite = true,
            smartTags = listOf("cloud", "edited"),
            aiSummary = "Updated cloud summary.",
            updatedAt = Timestamp(105, 0) // 105,000 ms > 100,000 + 2,000 skew
        )

        val pullDecision = CloudSyncViewModel.resolveTrackSyncDecision(
            local = localOlder,
            cloudMatch = cloudNewer,
            syncId = "track-5",
            currentUserId = "uid-1"
        )
        assertTrue(pullDecision is CloudSyncViewModel.TrackSyncDecision.PullRemote)
        val mergedLocal = (pullDecision as CloudSyncViewModel.TrackSyncDecision.PullRemote).updatedLocal
        assertEquals("Edited On Tablet", mergedLocal.title)
        assertTrue(mergedLocal.favorite)
        assertEquals("cloud, edited", mergedLocal.smartTags)
        assertEquals(105_000L, mergedLocal.updatedAtMs)

        // When local edit is within skew or newer than cloud, local pushes instead of getting overwritten
        val localNewer = localOlder.copy(title = "Fresh Local Edit", updatedAtMs = 104_500L)
        val pushDecision = CloudSyncViewModel.resolveTrackSyncDecision(
            local = localNewer,
            cloudMatch = cloudNewer,
            syncId = "track-5",
            currentUserId = "uid-1"
        )
        assertTrue(pushDecision is CloudSyncViewModel.TrackSyncDecision.PushLocal)
        assertEquals(
            "Fresh Local Edit",
            (pushDecision as CloudSyncViewModel.TrackSyncDecision.PushLocal).cloudTrack.title
        )

        // Explicit Firestore / App Check / Blaze Quota error messages
        val permMsg = CloudSyncViewModel.mapCloudSyncError(
            FirebaseFirestoreException("Denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        )
        assertTrue(permMsg.contains("permission denied", ignoreCase = true))

        val quotaMsg = CloudSyncViewModel.mapCloudSyncError(
            FirebaseFirestoreException("Exhausted", FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED)
        )
        assertTrue(quotaMsg.contains("Blaze", ignoreCase = true))

        val appCheckFsMsg = CloudSyncViewModel.mapCloudSyncError(
            IllegalStateException("HTTP 403 App Check token missing")
        )
        assertTrue(appCheckFsMsg.contains("App Check", ignoreCase = true))

        val aiAppCheckMsg = AiAudioAssistant.mapAiErrorMessage(
            IllegalStateException("401 Firebase App Check attestation rejected")
        )
        assertTrue(aiAppCheckMsg.contains("App Check", ignoreCase = true))

        val aiBlazeMsg = AiAudioAssistant.mapAiErrorMessage(
            IllegalStateException("429 RESOURCE_EXHAUSTED: quota exceeded"),
            isImage = true
        )
        assertTrue(aiBlazeMsg.contains("Blaze", ignoreCase = true))
    }

    @Test
    fun settingsRepository_migratesLegacyReduceMotionAndKeepsSwitchesIndependent() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)

        // First write only populates REDUCE_MOTION (REDUCE_TRANSPARENCY absent -> simulates legacy store)
        repo.setReduceMotion(true)
        repo.migrateReducePreferencesIfNeeded()
        assertTrue(repo.reduceMotion.first())
        assertTrue(repo.reduceTransparency.first())

        // Toggling Reduce Motion OFF must NOT toggle Reduce Transparency OFF
        repo.setReduceMotion(false)
        assertFalse(repo.reduceMotion.first())
        assertTrue(repo.reduceTransparency.first())

        // Toggling Reduce Transparency OFF then Reduce Motion ON preserves independence
        repo.setReduceTransparency(false)
        repo.setReduceMotion(true)
        assertTrue(repo.reduceMotion.first())
        assertFalse(repo.reduceTransparency.first())

        // Reset clean
        repo.setReduceMotion(false)
        repo.setReduceTransparency(false)
    }

    @Test
    fun audioRepository_persistsAndClearsPerTrackPlaybackSettings() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = AudioRepository(context, db.audioRecordDao())
            val id = repo.insertRecord(
                AudioEntity(
                    title = "Speed Test",
                    artist = "Host",
                    originalFileName = "in.mp4",
                    outputFileName = "out.m4a",
                    filePath = "/tmp/out.m4a",
                    uriString = "file:///tmp/out.m4a",
                    format = "m4a",
                    bitrateKbps = 192,
                    sampleRateHz = 44100,
                    channels = 2,
                    durationMs = 60_000L,
                    fileSizeBytes = 1024L
                )
            )
            repo.updatePlaybackSettings(
                id = id,
                playbackSpeed = 1.5f,
                playbackPitch = 1.1f,
                loopStartMs = 8_000L,
                loopEndMs = 22_000L
            )
            val saved = db.audioRecordDao().getRecordById(id)
            assertNotNull(saved)
            assertEquals(1.5f, saved!!.playbackSpeed, 0.001f)
            assertEquals(1.1f, saved.playbackPitch, 0.001f)
            assertEquals(8_000L, saved.loopStartMs)
            assertEquals(22_000L, saved.loopEndMs)

            repo.updatePlaybackSettings(
                id = id,
                playbackSpeed = 1.0f,
                playbackPitch = 1.0f,
                loopStartMs = null,
                loopEndMs = null
            )
            val cleared = db.audioRecordDao().getRecordById(id)!!
            assertEquals(1.0f, cleared.playbackSpeed, 0.001f)
            assertEquals(1.0f, cleared.playbackPitch, 0.001f)
            assertEquals(null, cleared.loopStartMs)
            assertEquals(null, cleared.loopEndMs)
        } finally {
            db.close()
        }
    }

    @Test
    fun settingsScreen_reduceMotionAndReduceTransparencyTogglesOperateIndependently() {
        var motionState = false
        var transparencyState = false

        composeTestRule.setContent {
            StudioTheme(
                mode = AppearanceMode.LIGHT,
                accentPalette = StudioAccentPalette.AZURE,
                reduceMotion = motionState,
                reduceTransparency = transparencyState
            ) {
                SettingsScreen(
                    appearanceMode = AppearanceMode.LIGHT,
                    accentPalette = StudioAccentPalette.AZURE,
                    reduceTransparency = transparencyState,
                    reduceMotion = motionState,
                    defaultPreset = Preset.MUSIC,
                    defaultFormat = OutputFormat.M4A,
                    namingTemplate = "{source_name_clean}",
                    storageStats = StorageStats(),
                    bottomClearance = androidx.compose.ui.unit.Dp(0f),
                    onAppearanceChange = {},
                    onReduceTransparencyChange = { transparencyState = it },
                    onReduceMotionChange = { motionState = it },
                    onDefaultPresetChange = {},
                    onDefaultFormatChange = {},
                    onNamingTemplateChange = {},
                    onClearTempCache = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("reduce_transparency_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("reduce_motion_switch").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("reduce_transparency_switch").performClick()
        assertTrue(transparencyState)
        assertFalse(motionState)

        composeTestRule.onNodeWithTag("reduce_motion_switch").performClick()
        assertTrue(motionState)
        assertTrue(transparencyState)
    }

    private fun httpStatus(urlString: String): Int {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3000
            readTimeout = 3000
            requestMethod = "GET"
        }
        return try {
            conn.responseCode
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetText(urlString: String): String =
        String(httpGetBytes(urlString), Charsets.UTF_8)

    private fun httpGetBytes(urlString: String): ByteArray {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3000
            readTimeout = 5000
            requestMethod = "GET"
        }
        return try {
            assertEquals(200, conn.responseCode)
            val baos = ByteArrayOutputStream()
            conn.inputStream.use { it.copyTo(baos) }
            baos.toByteArray()
        } finally {
            conn.disconnect()
        }
    }

    private fun createTempDirCompat(prefix: String): File {
        val base = File(System.getProperty("java.io.tmpdir"), "${prefix}${System.nanoTime()}")
        base.mkdirs()
        return base
    }
}
