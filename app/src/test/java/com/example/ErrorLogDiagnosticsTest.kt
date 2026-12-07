package com.example

import android.content.Context
import android.system.ErrnoException
import android.system.OsConstants
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.ErrorLogEntity
import com.example.diagnostics.BreadcrumbRecorder
import com.example.diagnostics.CauseClassifier
import com.example.diagnostics.ErrorCause
import com.example.diagnostics.ErrorLogExporter
import com.example.diagnostics.ErrorLogManager
import com.example.diagnostics.ErrorLogRepository
import com.example.diagnostics.ErrorSeverity
import com.example.diagnostics.ErrorStatus
import com.example.diagnostics.PrivacyRedactor
import com.example.ui.settings.ErrorLogSheet
import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.StudioTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.SocketTimeoutException
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ErrorLogDiagnosticsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun setUp() {
        BreadcrumbRecorder.clear()
    }

    @After
    fun tearDown() {
        BreadcrumbRecorder.clear()
    }

    @Test
    fun privacyRedactor_scrubsPiiTokensUrisPathsAndSensitiveContextKeys() {
        val raw = "Failed for user@example.com with key AIzaSyD1234567890ABCDEFGHIJKLMN " +
            "oauth ya29.a0AfH6SMBx99999999999999 and Bearer super_secret_token_99 " +
            "at 192.168.1.44 reading content://media/external/video/media/9123 " +
            "and /storage/emulated/0/Download/private_meeting.mp4"

        val redacted = PrivacyRedactor.redactText(raw)
        assertFalse(redacted.contains("user@example.com"))
        assertFalse(redacted.contains("AIzaSyD1234567890"))
        assertFalse(redacted.contains("ya29.a0AfH6SM"))
        assertFalse(redacted.contains("super_secret_token_99"))
        assertFalse(redacted.contains("192.168.1.44"))
        assertFalse(redacted.contains("content://media/external"))
        assertFalse(redacted.contains("private_meeting.mp4"))

        assertTrue(redacted.contains("[REDACTED_EMAIL]"))
        assertTrue(redacted.contains("[REDACTED_API_KEY]"))
        assertTrue(redacted.contains("[REDACTED_OAUTH_TOKEN]"))
        assertTrue(redacted.contains("[REDACTED_URI]"))
        assertTrue(redacted.contains("[REDACTED_PATH/*.mp4]"))
        assertTrue(redacted.contains("[REDACTED_IP]"))

        val contextJson = PrivacyRedactor.redactContextMap(
            mapOf(
                "user_email" to "alice@domain.org",
                "filePath" to "/storage/emulated/0/Music/voice.m4a",
                "format" to "m4a",
                "bitrate_kbps" to "192"
            )
        )
        val parsed = JSONObject(contextJson)
        assertEquals("[REDACTED]", parsed.getString("user_email"))
        assertEquals("[REDACTED]", parsed.getString("filePath"))
        assertEquals("m4a", parsed.getString("format"))
        assertEquals("192", parsed.getString("bitrate_kbps"))

        assertEquals("Error: fa", PrivacyRedactor.redactText("Error: failed", maxLength = 9))
        assertEquals("", PrivacyRedactor.redactText("Error: failed", maxLength = 0))
    }

    @Test
    fun causeClassifier_classifiesNetworkThirdPartyDeviceAppAndUnknown() {
        val networkResult = CauseClassifier.classify(
            throwable = SocketTimeoutException("connect timed out"),
            operationTag = "wifi_share",
            message = "timed out",
            isOnline = false,
            freeStorageBytes = 500_000_000L
        )
        assertEquals(ErrorCause.NETWORK, networkResult.cause)

        val thirdPartyResult = CauseClassifier.classify(
            throwable = RuntimeException("Gemini quota exceeded HTTP 429"),
            operationTag = "ai_transcribe",
            message = "Gemini quota exceeded",
            isOnline = true,
            freeStorageBytes = 500_000_000L
        )
        assertEquals(ErrorCause.THIRD_PARTY_SERVICE, thirdPartyResult.cause)

        val deviceStorageResult = CauseClassifier.classify(
            throwable = ErrnoException("write", OsConstants.ENOSPC),
            operationTag = "audio_extract",
            message = "No space left",
            isOnline = true,
            freeStorageBytes = 1024L
        )
        assertEquals(ErrorCause.DEVICE, deviceStorageResult.cause)

        val appResult = CauseClassifier.classify(
            throwable = IllegalStateException("Queue item index out of sync"),
            operationTag = "queue_update",
            message = "Invalid state",
            isOnline = true,
            freeStorageBytes = 500_000_000L
        )
        assertEquals(ErrorCause.APP, appResult.cause)

        val unknownResult = CauseClassifier.classify(
            throwable = null,
            operationTag = "misc_op",
            message = "Something unexpected happened",
            isOnline = true,
            freeStorageBytes = 500_000_000L
        )
        assertEquals(ErrorCause.UNKNOWN, unknownResult.cause)
    }

    @Test
    fun breadcrumbRecorder_capsAt15RedactsAndFormatsReproductionSteps() {
        for (i in 1..20) {
            BreadcrumbRecorder.record(
                screen = "Convert",
                action = "Step $i on /storage/emulated/0/Movies/clip_$i.mp4",
                timestampMs = 1_700_000_000_000L + (i * 2_000L)
            )
        }

        val steps = BreadcrumbRecorder.snapshotSteps()
        val lines = steps.lines()
        assertEquals(15, lines.size)
        assertFalse(steps.contains("clip_1.mp4"))
        assertFalse(steps.contains("/storage/emulated"))
        assertTrue(steps.contains("[REDACTED_PATH/*.mp4]"))
        assertTrue(lines.first().startsWith("1. ["))
        assertTrue(lines.last().contains("Step 20"))
    }

    @Test
    fun errorLogRepository_ingestsStagedCrashAndEnforces200EntryRollingCap() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val repo = ErrorLogRepository(context, db, db.errorLogDao())
            repo.clearAll()

            // Stage a synthetic uncaught crash JSON with PII inside message
            BreadcrumbRecorder.record("Editor", "Applied Voiceover Ducking", 1_700_000_001_000L)
            val crashFile = ErrorLogManager.writeStagedCrashSynchronously(
                context = context,
                threadName = "main",
                throwable = IllegalStateException("Crash reading /storage/emulated/0/Movies/secret.mp4 for bob@test.com")
            )
            assertTrue(crashFile.exists())

            val ingestedCount = repo.ingestPendingCrashes()
            assertEquals(1, ingestedCount)
            assertFalse(crashFile.exists())

            val afterCrash = repo.getAllSnapshot()
            assertEquals(1, afterCrash.size)
            val crashEntry = afterCrash.first()
            assertEquals(ErrorSeverity.FATAL.name, crashEntry.severity)
            assertEquals(ErrorStatus.OPEN.name, crashEntry.status)
            assertEquals(ErrorCause.APP.name, crashEntry.likelyCause)
            assertFalse(crashEntry.errorMessage.contains("bob@test.com"))
            assertFalse(crashEntry.errorMessage.contains("secret.mp4"))
            assertTrue(crashEntry.stepsToReproduce.contains("Applied Voiceover Ducking"))

            // Insert 205 additional logs: first 10 marked RESOLVED so pruning should drop RESOLVED first
            for (i in 1..205) {
                val status = if (i <= 10) ErrorStatus.RESOLVED.name else ErrorStatus.OPEN.name
                repo.insertAndPrune(
                    ErrorLogEntity(
                        timestampMs = 1_700_000_010_000L + i,
                        appVersion = "1.0 (1)",
                        deviceModel = "Test Pixel",
                        osVersion = "Android 15 (API 36)",
                        severity = ErrorSeverity.ERROR.name,
                        likelyCause = ErrorCause.APP.name,
                        causeReason = "Test reason",
                        status = status,
                        operationTag = "test_op_$i",
                        errorTitle = "Error #$i",
                        errorMessage = "Message $i",
                        stackTrace = "",
                        contextSummary = "{}",
                        stepsToReproduce = "",
                        userNote = ""
                    )
                )
            }

            val retained = repo.getAllSnapshot()
            assertEquals(ErrorLogRepository.MAX_LOG_ENTRIES, retained.size)
            // The FATAL OPEN crash entry + remaining OPEN entries should be preserved over RESOLVED entries
            assertTrue(retained.any { it.severity == ErrorSeverity.FATAL.name })
            assertEquals(4, retained.count { it.status == ErrorStatus.RESOLVED.name })
        } finally {
            db.close()
        }
    }

    @Test
    fun errorLogExporter_buildsRedactedJsonPlainTextAndZipBundle() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val entries = listOf(
            ErrorLogEntity(
                id = 7L,
                timestampMs = 1_700_000_500_000L,
                appVersion = "1.0 (1)",
                deviceModel = "Google Pixel",
                osVersion = "Android 15 (API 36)",
                severity = ErrorSeverity.ERROR.name,
                likelyCause = ErrorCause.THIRD_PARTY_SERVICE.name,
                causeReason = "External AI request failed.",
                status = ErrorStatus.OPEN.name,
                operationTag = "ai_transcribe",
                errorTitle = "Transcription Failed",
                errorMessage = "Token ya29.a0AfH6SM1234567890abcdef rejected for user@test.com",
                stackTrace = "java.lang.RuntimeException: Auth failed at /storage/emulated/0/Audio/clip.m4a",
                contextSummary = """{"screen":"Editor","email":"user@test.com"}""",
                stepsToReproduce = "1. [12:00:00 • Editor] Started AI Transcription",
                userNote = "Happened right after tapping Transcribe"
            )
        )

        val jsonText = ErrorLogExporter.buildJson(context, entries)
        val root = JSONObject(jsonText)
        assertTrue(root.getBoolean("privacyRedacted"))
        assertEquals(1, root.getInt("entryCount"))
        assertFalse(jsonText.contains("user@test.com"))
        assertFalse(jsonText.contains("ya29.a0AfH6SM"))
        assertFalse(jsonText.contains("/storage/emulated/0/Audio/clip.m4a"))

        val plainText = ErrorLogExporter.buildPlainText(context, entries)
        assertTrue(plainText.contains("Transcription Failed"))
        assertTrue(plainText.contains("Third-Party Service"))
        assertTrue(plainText.contains("Started AI Transcription"))
        assertFalse(plainText.contains("user@test.com"))

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ErrorLogExporter.writeZipBundle(context, entries, baos)
            baos.toByteArray()
        }
        val entryNames = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var zipEntry = zis.nextEntry
            while (zipEntry != null) {
                entryNames.add(zipEntry.name)
                zis.closeEntry()
                zipEntry = zis.nextEntry
            }
        }
        assertEquals(
            setOf("error_logs.json", "error_report.txt", "environment_summary.txt"),
            entryNames
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
    fun errorLogSheet_filtersByCauseSeveritySearchAndOpensDetailSheet() {
        val sampleLogs = listOf(
            ErrorLogEntity(
                id = 1L,
                timestampMs = 1_700_001_000_000L,
                appVersion = "1.0 (1)",
                deviceModel = "Pixel",
                osVersion = "Android 15 (API 36)",
                severity = ErrorSeverity.FATAL.name,
                likelyCause = ErrorCause.DEVICE.name,
                causeReason = "Hardware MediaCodec failure.",
                status = ErrorStatus.OPEN.name,
                operationTag = "audio_extract",
                errorTitle = "Codec Crashed During Extraction",
                errorMessage = "MediaCodec configure rejected sample rate",
                stackTrace = "android.media.MediaCodec\$CodecException",
                contextSummary = """{"screen":"Convert"}""",
                stepsToReproduce = "1. [10:00:00 • Convert] Selected 1 video",
                userNote = ""
            ),
            ErrorLogEntity(
                id = 2L,
                timestampMs = 1_700_000_900_000L,
                appVersion = "1.0 (1)",
                deviceModel = "Pixel",
                osVersion = "Android 15 (API 36)",
                severity = ErrorSeverity.WARNING.name,
                likelyCause = ErrorCause.NETWORK.name,
                causeReason = "Device was offline during sync.",
                status = ErrorStatus.RESOLVED.name,
                operationTag = "cloud_sync",
                errorTitle = "Cloud Sync Timed Out",
                errorMessage = "SocketTimeoutException after 10s",
                stackTrace = "java.net.SocketTimeoutException",
                contextSummary = """{"screen":"Settings"}""",
                stepsToReproduce = "",
                userNote = ""
            )
        )

        var updatedStatus: Pair<Long, ErrorStatus>? = null

        composeTestRule.setContent {
            StudioTheme(mode = AppearanceMode.LIGHT, reduceMotion = true) {
                ErrorLogSheet(
                    logs = sampleLogs,
                    onUpdateStatus = { id, st -> updatedStatus = id to st },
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

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Codec Crashed During Extraction").assertIsDisplayed()
        composeTestRule.onNodeWithTag("error_log_list")
            .performScrollToNode(hasText("Cloud Sync Timed Out"))
        composeTestRule.onNodeWithText("Cloud Sync Timed Out").assertIsDisplayed()

        // Filter by Network cause chip
        composeTestRule.onNodeWithTag("error_log_filter_row")
            .performScrollToNode(hasTestTag("filter_cause_network"))
        composeTestRule.onNodeWithTag("filter_cause_network").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Cloud Sync Timed Out").assertIsDisplayed()
        composeTestRule.onNodeWithText("Codec Crashed During Extraction").assertDoesNotExist()

        // Reset filter & search by text
        composeTestRule.onNodeWithTag("error_log_filter_row")
            .performScrollToNode(hasTestTag("filter_reset_button"))
        composeTestRule.onNodeWithTag("filter_reset_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("error_log_search_field").performTextInput("MediaCodec")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Codec Crashed During Extraction").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cloud Sync Timed Out").assertDoesNotExist()

        // Open detail sheet and mark Acknowledged
        composeTestRule.onNodeWithTag("error_log_item_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Hardware MediaCodec failure.").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("error_status_acknowledged").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1L to ErrorStatus.ACKNOWLEDGED, updatedStatus)
    }
}
