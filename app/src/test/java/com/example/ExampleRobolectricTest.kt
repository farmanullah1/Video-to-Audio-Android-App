package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CaptureWorkflowMode
import com.example.data.SettingsRepository
import com.example.data.ShareWorkflowMode
import com.example.domain.AudioTrack
import com.example.domain.Effects
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.dsp.EqualizerState
import com.example.dsp.PlaybackSpectrumFeed
import com.example.dsp.RecorderState
import com.example.export.StudioBackupManager
import com.example.ui.RepeatMode
import com.example.ui.convert.ConvertScreen
import com.example.ui.convert.GlobalConversionOptions
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appContext_exposesAppNameResource() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue(appName.isNotBlank())
    }

    @Test
    fun workflowModes_exposeExpectedOptionsAndLabels() {
        assertEquals(3, CaptureWorkflowMode.entries.size)
        assertEquals(3, ShareWorkflowMode.entries.size)
        assertTrue(CaptureWorkflowMode.OPEN_EDITOR.label.isNotBlank())
        assertTrue(ShareWorkflowMode.AUTO_OPEN_AUDIO.subtitle.isNotBlank())
    }

    @Test
    fun effectsModel_tracksMasteringFxAndAnyState() {
        val dry = Effects()
        assertFalse(dry.hasMasteringFx())
        assertFalse(dry.any())

        val compressed = Effects(compressDynamics = true)
        assertTrue(compressed.hasMasteringFx())
        assertTrue(compressed.any())

        val karaoke = Effects(vocalRemover = true)
        assertTrue(karaoke.hasMasteringFx())
        assertTrue(karaoke.any())
    }

    @Test
    fun recorderStateAndFftMapping_produceExpectedBandsAndDefaults() {
        val initial = RecorderState()
        assertFalse(initial.isRecording)
        assertFalse(initial.isPaused)
        assertEquals(32, initial.amplitudeBars.size)

        val fft = ByteArray(128) { idx -> if (idx in 4..20) 40 else 0 }
        val bands = PlaybackSpectrumFeed.fftBytesToBands(fft, bandCount = 28)
        assertEquals(28, bands.size)
        assertTrue(bands.all { it in 0.06f..1.0f })
        assertTrue(bands.any { it > 0.2f })
    }

    @Test
    fun shareIntentHelper_validatesMediaSharesAndResolvesWildcardMime() {
        assertTrue(ShareIntentHelper.isSupportedShareActionAndType("android.intent.action.SEND", "video/mp4"))
        assertTrue(ShareIntentHelper.isSupportedShareActionAndType("android.intent.action.SEND_MULTIPLE", "audio/mpeg"))
        assertTrue(ShareIntentHelper.isSupportedShareActionAndType("android.intent.action.SEND", "*/*"))
        assertFalse(ShareIntentHelper.isSupportedShareActionAndType("android.intent.action.VIEW", "video/mp4"))
        assertFalse(ShareIntentHelper.isSupportedShareActionAndType("android.intent.action.SEND", "text/plain"))

        assertEquals("audio/m4a", ShareIntentHelper.resolveMimeType("audio/m4a", "video/mp4"))
        assertEquals("audio/ogg", ShareIntentHelper.resolveMimeType("*/*", "audio/ogg"))
        assertEquals("video/*", ShareIntentHelper.resolveMimeType("*/*", null))
    }

    @Test
    fun roomDatabaseAndBackupManager_roundTripsTracksPlaylistsBookmarksAndSettings() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val destDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val tempDir = File(context.cacheDir, "backup_test_${System.currentTimeMillis()}").apply { mkdirs() }
        val sampleAudio = File(tempDir, "sample_master.m4a").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6)) }
        val sampleCover = File(tempDir, "sample_cover.jpg").apply { writeBytes(byteArrayOf(9, 8, 7, 6)) }
        val archiveFile = File(tempDir, "studio_backup.vta")

        try {
            val sourceRepo = AudioRepository(context, sourceDb.audioRecordDao())
            val settingsRepo = SettingsRepository(context)

            settingsRepo.setAppearance(AppearanceMode.DARK)
            settingsRepo.setReduceMotion(true)
            settingsRepo.setAccentPalette(StudioAccentPalette.EMERALD)
            settingsRepo.setEqualizerState(
                EqualizerState(
                    isEnabled = true,
                    presetName = "Vocal Clarity",
                    bandLevels = listOf(-2, 1, 4, 3, 0),
                    bassBoostStrength = 350,
                    vocalEnhancer = true
                )
            )
            settingsRepo.setShuffleEnabled(true)
            settingsRepo.setRepeatMode(RepeatMode.ONE)
            settingsRepo.setCaptureWorkflowMode(CaptureWorkflowMode.OPEN_EDITOR)

            val trackId = sourceRepo.insertRecord(
                AudioEntity(
                    title = "Interview Episode 4",
                    artist = "Studio Host",
                    album = "Podcast Season 1",
                    genre = "Podcast",
                    albumArtUri = Uri.fromFile(sampleCover).toString(),
                    originalFileName = "interview.mp4",
                    outputFileName = "sample_master.m4a",
                    filePath = sampleAudio.absolutePath,
                    uriString = Uri.fromFile(sampleAudio).toString(),
                    format = "m4a",
                    bitrateKbps = 192,
                    sampleRateHz = 44100,
                    channels = 2,
                    durationMs = 90_000L,
                    fileSizeBytes = sampleAudio.length(),
                    favorite = true,
                    smartTags = "interview, audio",
                    aiSummary = "Discussion on acoustics."
                )
            )
            sourceRepo.addBookmark(trackId, 15_000L, "Key insight")
            sourceRepo.createPlaylist("Best Episodes", "Top cuts", "#30D158", listOf(trackId))

            val exportCount = StudioBackupManager.exportFullBackup(
                context = context,
                targetUri = Uri.fromFile(archiveFile),
                audioRepository = sourceRepo,
                settingsRepository = settingsRepo
            ).getOrThrow()
            assertEquals(1, exportCount)
            assertTrue(archiveFile.exists() && archiveFile.length() > 0L)

            // Reset settings before restoring to prove settings restore overwrites them
            settingsRepo.setAppearance(AppearanceMode.LIGHT)
            settingsRepo.setReduceMotion(false)
            settingsRepo.setShuffleEnabled(false)
            settingsRepo.setRepeatMode(RepeatMode.OFF)

            val summary = StudioBackupManager.restoreFullBackup(
                context = context,
                sourceUri = Uri.fromFile(archiveFile),
                db = destDb,
                settingsRepository = settingsRepo
            ).getOrThrow()

            assertEquals(1, summary.tracksImported)
            assertEquals(1, summary.playlistsImported)
            assertEquals(1, summary.bookmarksImported)

            val restoredTracks = destDb.audioRecordDao().getAllRecordsSnapshot()
            assertEquals(1, restoredTracks.size)
            assertEquals("Interview Episode 4", restoredTracks.first().title)
            assertTrue(File(restoredTracks.first().filePath).exists())
            assertNotNull(restoredTracks.first().albumArtUri)

            assertEquals(AppearanceMode.DARK, settingsRepo.appearance.first())
            assertTrue(settingsRepo.reduceMotion.first())
            assertEquals(StudioAccentPalette.EMERALD, settingsRepo.accentPalette.first())
            assertTrue(settingsRepo.isShuffleEnabled.first())
            assertEquals(RepeatMode.ONE, settingsRepo.repeatMode.first())
            assertEquals(CaptureWorkflowMode.OPEN_EDITOR, settingsRepo.captureWorkflowMode.first())
            val restoredEq = settingsRepo.equalizerState.first()
            assertTrue(restoredEq.isEnabled)
            assertEquals(listOf(-2, 1, 4, 3, 0), restoredEq.bandLevels)
            assertTrue(restoredEq.vocalEnhancer)
        } finally {
            sourceDb.close()
            destDb.close()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun convertScreen_queueCuj_triggersQuickFormatAndStartConversion() {
        var selectedFormat: OutputFormat? = null
        var convertClicked = false
        val probe = MediaProbe(
            uri = Uri.parse("content://media/external/video/42"),
            displayName = "concert_clip.mp4",
            sizeBytes = 12_000_000L,
            mimeType = "video/mp4",
            durationMs = 60_000L,
            container = "mp4",
            videoCodec = "avc",
            audioTracks = listOf(
                AudioTrack(
                    index = 0,
                    codec = "aac",
                    language = "en",
                    sampleRate = 48000,
                    channels = 2,
                    bitrate = 192_000L,
                    isDefault = true
                )
            )
        )

        composeTestRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT, reduceMotion = true) {
                ConvertScreen(
                    probes = listOf(probe),
                    customSettings = emptyMap(),
                    conversionErrors = emptyMap(),
                    globalOptions = GlobalConversionOptions(),
                    isProbing = false,
                    isLoadingSample = false,
                    isConverting = false,
                    progressFraction = null,
                    currentStage = null,
                    errorBanner = null,
                    bottomClearance = 0.dp,
                    onPickVideos = {},
                    onBrowseFiles = {},
                    onLoadSampleVideo = {},
                    onQuickFormatSelect = { selectedFormat = it },
                    onOpenOptions = {},
                    onOpenItemEdit = {},
                    onRemoveProbe = {},
                    onRemoveInvalid = {},
                    onClearAll = {},
                    onStartConversion = { convertClicked = true },
                    onRetryFailed = {},
                    onCancelConversion = {},
                    onDismissErrorBanner = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("concert_clip.mp4").assertIsDisplayed()
        composeTestRule.onNodeWithTag("queue_estimated_size").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("quick_format_WAV").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(OutputFormat.WAV, selectedFormat)
        composeTestRule.onNodeWithTag("start_convert_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(convertClicked)
    }
}
