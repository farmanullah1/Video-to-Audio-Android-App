package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.data.CaptureWorkflowMode
import com.example.data.ErrorLogEntity
import com.example.data.PlaylistEntity
import com.example.data.PlaylistWithTracks
import com.example.data.SettingsRepository
import com.example.data.ShareWorkflowMode
import com.example.domain.AudioTrack
import com.example.domain.Effects
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.domain.Preset
import com.example.domain.StorageStats
import com.example.dsp.EqualizerState
import com.example.dsp.LoudnessNormalizer
import com.example.dsp.PlaybackSpectrumFeed
import com.example.dsp.RecorderState
import com.example.engine.CapabilityProber
import com.example.export.StudioBackupManager
import com.example.ai.CoverArtStyle
import com.example.ui.RepeatMode
import com.example.ui.components.PlaybackQueueSheet
import com.example.ui.convert.ConvertScreen
import com.example.ui.convert.GlobalConversionOptions
import com.example.ui.library.DetailInfoExportSection
import com.example.ui.library.DetailPlayerSection
import com.example.ui.library.LibraryScreen
import com.example.ui.library.PlaylistDetailSheet
import com.example.ui.settings.ErrorLogSheet
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioAccentPalette
import com.example.ui.theme.StudioTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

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

    @Test
    fun loudnessNormalizer_mixChannels_downmixes6chAnd8chSurroundSafely() {
        fun makeSurroundPcm(channels: Int, frames: Int): ByteArray {
            val out = ByteArray(frames * channels * 2)
            val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            for (f in 0 until frames) {
                for (c in 0 until channels) {
                    val sample = (((f + 1) * (c + 1) * 900) % 16000).toShort()
                    buf.put(sample)
                }
            }
            return out
        }

        val pcm6 = makeSurroundPcm(channels = 6, frames = 8)
        val stereo6 = LoudnessNormalizer.mixChannels(pcm6, inputChannels = 6, targetChannels = 2)
        assertEquals(8 * 2 * 2, stereo6.size)
        val mono6 = LoudnessNormalizer.mixChannels(pcm6, inputChannels = 6, targetChannels = 1)
        assertEquals(8 * 2, mono6.size)

        val pcm8 = makeSurroundPcm(channels = 8, frames = 10)
        val stereo8 = LoudnessNormalizer.mixChannels(pcm8, inputChannels = 8, targetChannels = 2)
        assertEquals(10 * 2 * 2, stereo8.size)
        val mono8 = LoudnessNormalizer.mixChannels(pcm8, inputChannels = 8, targetChannels = 1)
        assertEquals(10 * 2, mono8.size)

        // Short chunk under 1 frame should safely return without throwing
        val tiny = byteArrayOf(1, 2, 3)
        assertEquals(3, LoudnessNormalizer.mixChannels(tiny, inputChannels = 6, targetChannels = 2).size)
    }

    @Test
    fun capabilityProber_probeCachesAndAlwaysIncludesBaselineFormats() {
        val first = CapabilityProber.probe()
        val second = CapabilityProber.probe()
        assertSame(first, second)
        assertTrue(first.supportedFormats.contains(OutputFormat.ORIGINAL))
        assertTrue(first.supportedFormats.contains(OutputFormat.WAV))
        assertTrue(first.supportedFormats.contains(OutputFormat.M4A))
    }

    @Test
    fun playbackQueueAndPlaylistSheets_renderSafelyWithDuplicateRecordIds() {
        val duplicateTrack = AudioEntity(
            id = 42L,
            title = "Repeated Intro Stinger",
            artist = "Studio Host",
            originalFileName = "intro.mp4",
            outputFileName = "intro.m4a",
            filePath = "/tmp/intro.m4a",
            uriString = "file:///tmp/intro.m4a",
            format = "m4a",
            bitrateKbps = 192,
            sampleRateHz = 44100,
            channels = 2,
            durationMs = 18_000L,
            fileSizeBytes = 256_000L
        )
        val duplicatedList = listOf(duplicateTrack, duplicateTrack)
        val playlistWithDuplicates = PlaylistWithTracks(
            playlist = PlaylistEntity(id = 7L, name = "Loop Mix", description = "Duplicate test"),
            tracks = duplicatedList
        )

        composeTestRule.setContent {
            StudioTheme(mode = AppearanceMode.DARK, reduceMotion = true) {
                PlaybackQueueSheet(
                    queueRecords = duplicatedList,
                    currentlyPlayingId = 42L,
                    isPlaying = true,
                    isShuffleEnabled = false,
                    repeatMode = RepeatMode.ALL,
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onPlayRecord = {},
                    onMoveItem = { _, _ -> },
                    onRemoveFromQueue = {},
                    onDismiss = {}
                )
                PlaylistDetailSheet(
                    playlistWithTracks = playlistWithDuplicates,
                    allLibraryRecords = duplicatedList,
                    onPlayAll = {},
                    onPlayTrack = {},
                    onMoveTrack = { _, _ -> },
                    onRemoveTrack = {},
                    onAddTracks = {},
                    onRenamePlaylist = { _, _, _ -> },
                    onDeletePlaylist = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Up Next Queue").assertIsDisplayed()
        composeTestRule.onNodeWithText("Loop Mix").assertIsDisplayed()
    }

    private fun buildSampleTrack() = AudioEntity(
        id = 101L,
        title = "Very Long Acoustic Guitar Field Recording Session Take Four",
        artist = "Ambient Ensemble",
        album = "Studio Sessions",
        genre = "Acoustic",
        originalFileName = "session_4.mp4",
        outputFileName = "session_4.m4a",
        filePath = "/tmp/session_4.m4a",
        uriString = "file:///tmp/session_4.m4a",
        format = "m4a",
        bitrateKbps = 256,
        sampleRateHz = 48000,
        channels = 2,
        durationMs = 185_000L,
        fileSizeBytes = 4_200_000L,
        waveformPoints = "0.2,0.5,0.8,0.4,0.9,0.3,0.6"
    )

    @Test
    fun narrow320dpAndLargeFontScale_libraryScreenRendersCleanly() {
        val sampleTrack = buildSampleTrack()
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.5f)
            ) {
                StudioTheme(mode = AppearanceMode.LIGHT, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                        LibraryScreen(
                            records = listOf(sampleTrack),
                            currentlyPlayingId = sampleTrack.id,
                            isPlaying = true,
                            playbackProgress = 0.35f,
                            bottomClearance = 80.dp,
                            onSelectRecord = {},
                            onTogglePlay = {},
                            onToggleFavorite = { _, _ -> },
                            onShare = {},
                            onExportToMusic = {},
                            onDelete = {},
                            onBatchFavorite = { _, _ -> },
                            onBatchExportToMusic = {},
                            onBatchDelete = {},
                            onNavigateToConvert = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_card_101").assertIsDisplayed()
    }

    @Test
    fun narrow320dpAndLargeFontScale_detailPlayerRendersCleanly() {
        val sampleTrack = buildSampleTrack()
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.5f)
            ) {
                StudioTheme(mode = AppearanceMode.DARK, reduceMotion = true) {
                    Box(
                        modifier = Modifier
                            .width(320.dp)
                            .height(640.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        DetailPlayerSection(
                            record = sampleTrack,
                            isPlaying = false,
                            playbackProgress = 0.4f,
                            currentPositionMs = 74_000L,
                            playbackSpeed = 1.0f,
                            playbackPitch = 1.0f,
                            canSkipPrevious = true,
                            canSkipNext = true,
                            autoPlayNext = true,
                            isShuffleEnabled = true,
                            repeatMode = RepeatMode.ALL,
                            abLoopStartMs = 10_000L,
                            abLoopEndMs = 45_000L,
                            isAbLoopEnabled = true,
                            onTogglePlay = {},
                            onSeek = {},
                            onSkip = {},
                            onSkipPrevious = {},
                            onSkipNext = {},
                            onToggleAutoPlayNext = {},
                            onToggleShuffle = {},
                            onCycleRepeat = {},
                            onOpenQueue = {},
                            onSpeedChange = {},
                            onPitchChange = {},
                            onOpenEqualizer = {},
                            onSetAbLoopStart = {},
                            onSetAbLoopEnd = {},
                            onToggleAbLoop = {},
                            onClearAbLoop = {},
                            spectrumBands = List(24) { 0.4f },
                            bookmarks = emptyList(),
                            onAddBookmark = {},
                            onDeleteBookmark = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_play_pause").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun narrow320dpAndLargeFontScale_settingsAndErrorLogRenderCleanly() {
        val sampleError = ErrorLogEntity(
            id = 5L,
            appVersion = "1.0",
            deviceModel = "Pixel",
            osVersion = "Android 15",
            severity = "ERROR",
            likelyCause = "APP",
            causeReason = "Codec timeout",
            status = "OPEN",
            operationTag = "CONVERT_M4A",
            errorTitle = "Hardware Encoder Timeout",
            errorMessage = "AudioTrack encoder timed out while flushing final buffer.",
            stackTrace = "at com.example.engine.MuxedAudioEngine.extract(MuxedAudioEngine.kt:120)",
            contextSummary = "format=m4a;bitrate=192",
            stepsToReproduce = "Opened Convert -> Start Conversion"
        )

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.5f)
            ) {
                StudioTheme(mode = AppearanceMode.LIGHT, reduceMotion = true) {
                    Box(modifier = Modifier.width(320.dp).height(640.dp)) {
                        SettingsScreen(
                            appearanceMode = AppearanceMode.SYSTEM,
                            reduceTransparency = false,
                            defaultPreset = Preset.MUSIC,
                            defaultFormat = OutputFormat.M4A,
                            namingTemplate = "{source_name_clean}_{format}",
                            storageStats = StorageStats(
                                libraryBytes = 42_000_000L,
                                cacheBytes = 5_000_000L,
                                availableBytes = 12_000_000_000L,
                                trackCount = 12
                            ),
                            openErrorCount = 1,
                            totalErrorCount = 1,
                            bottomClearance = 80.dp,
                            onAppearanceChange = {},
                            onReduceTransparencyChange = {},
                            onDefaultPresetChange = {},
                            onDefaultFormatChange = {},
                            onNamingTemplateChange = {},
                            onClearTempCache = {}
                        )
                    }
                    ErrorLogSheet(
                        logs = listOf(sampleError),
                        onUpdateStatus = { _, _ -> },
                        onMarkAllOpenAcknowledged = {},
                        onSaveUserNote = { _, _ -> },
                        onDeleteEntry = {},
                        onClearResolved = {},
                        onClearAll = {},
                        onShareLogs = { _, _ -> },
                        onSaveLogsToFile = { _, _ -> },
                        onCopiedTrace = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("error_log_item_5").assertIsDisplayed()
    }

    @Test
    fun settingsScreen_livePreviewAndNamingTokens_insertTokenCleanly() {
        var latestTemplate = "{source_name_clean}"
        composeTestRule.setContent {
            StudioTheme(mode = AppearanceMode.DARK, accentPalette = StudioAccentPalette.VIOLET, reduceMotion = true) {
                SettingsScreen(
                    appearanceMode = AppearanceMode.DARK,
                    accentPalette = StudioAccentPalette.VIOLET,
                    reduceTransparency = false,
                    defaultPreset = Preset.MUSIC,
                    defaultFormat = OutputFormat.M4A,
                    namingTemplate = "{source_name_clean}",
                    storageStats = StorageStats(
                        libraryBytes = 10_000_000L,
                        cacheBytes = 1_000_000L,
                        availableBytes = 10_000_000_000L,
                        trackCount = 4
                    ),
                    bottomClearance = 0.dp,
                    onAppearanceChange = {},
                    onReduceTransparencyChange = {},
                    onDefaultPresetChange = {},
                    onDefaultFormatChange = {},
                    onNamingTemplateChange = { latestTemplate = it },
                    onClearTempCache = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_expand_workflows_btn"))
        composeTestRule.onNodeWithTag("settings_expand_workflows_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("naming_token_artist"))
        composeTestRule.onNodeWithTag("naming_token_artist").performClick()
        composeTestRule.waitForIdle()
        assertEquals("{source_name_clean}_{artist}", latestTemplate)
    }

    @Test
    fun libraryScreen_filterNoMatch_showsResetFiltersAndRecovers() {
        val sampleTrack = buildSampleTrack()
        composeTestRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT, reduceMotion = true) {
                LibraryScreen(
                    records = listOf(sampleTrack),
                    currentlyPlayingId = null,
                    isPlaying = false,
                    playbackProgress = 0f,
                    bottomClearance = 0.dp,
                    onSelectRecord = {},
                    onTogglePlay = {},
                    onToggleFavorite = { _, _ -> },
                    onShare = {},
                    onExportToMusic = {},
                    onDelete = {},
                    onBatchFavorite = { _, _ -> },
                    onBatchExportToMusic = {},
                    onBatchDelete = {},
                    onNavigateToConvert = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_card_101").assertIsDisplayed()
        composeTestRule.onNodeWithTag("library_search_input").performTextInput("zzznomatch")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("library_reset_filters_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_card_101").assertIsDisplayed()
    }

    @Test
    fun detailInfoExportSection_nanoBananaCoverStudio_selectsStyleModelAndTriggersGenerate() {
        var capturedStyle: CoverArtStyle? = null
        var capturedPrompt: String? = null
        var capturedPro: Boolean? = null
        var capturedRemix: Boolean? = null
        val trackWithArt = buildSampleTrack().copy(albumArtUri = "file:///tmp/existing_cover.jpg")

        composeTestRule.setContent {
            StudioTheme(mode = AppearanceMode.DARK, reduceMotion = true) {
                Box(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    DetailInfoExportSection(
                        record = trackWithArt,
                        isBusy = false,
                        hasActiveFx = false,
                        playbackSpeed = 1.0f,
                        playbackPitch = 1.0f,
                        masteringCompress = false,
                        masteringVocalRemover = false,
                        onMasteringCompressChange = {},
                        onMasteringVocalRemoverChange = {},
                        onUpdateCoverArt = {},
                        aiCoverErrorMessage = "Quota test notice",
                        onGenerateAiCoverArt = { style, prompt, usePro, remix ->
                            capturedStyle = style
                            capturedPrompt = prompt
                            capturedPro = usePro
                            capturedRemix = remix
                        },
                        onUpdateMetadata = { _, _, _, _, _ -> },
                        onExportAudiogram = {},
                        onSetRingtone = {},
                        onTranscodeFormat = {},
                        onBakePlaybackEffects = {},
                        onShareZipBundle = {},
                        onStartWifiShare = {},
                        onExportToMusic = {},
                        onShare = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_cover_error_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("remix_ai_cover_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_cover_style_neon_synth").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("ai_cover_prompt_input").performScrollTo().performTextInput("Midnight synth aura")
        composeTestRule.onNodeWithTag("generate_ai_cover_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(CoverArtStyle.NEON_SYNTH, capturedStyle)
        assertEquals("Midnight synth aura", capturedPrompt)
        assertEquals(true, capturedPro)
        assertEquals(false, capturedRemix)

        composeTestRule.onNodeWithTag("ai_cover_model_toggle").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("remix_ai_cover_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(false, capturedPro)
        assertEquals(true, capturedRemix)
    }
}
