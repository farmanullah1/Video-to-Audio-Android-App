package com.example.diagnostics

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.StatFs
import com.example.BuildConfig
import com.example.data.AppDatabase
import com.example.data.ErrorLogEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

object ErrorLogManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialized = AtomicBoolean(false)
    private val handlerInstalled = AtomicBoolean(false)
    private val nonFatalEnabled = AtomicBoolean(true)
    private val crashInProgress = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var repository: ErrorLogRepository? = null

    @Volatile
    private var currentScreenName: String = "Convert"

    private val dedupLock = Any()
    private var lastDedupSignature: String = ""
    private var lastDedupTimestampMs: Long = 0L

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (repository == null) {
            repository = ErrorLogRepository(app, AppDatabase.getInstance(app))
        }
        installCrashHandlerIfNeeded(app)
        if (initialized.compareAndSet(false, true)) {
            scope.launch {
                runCatching { repository?.ingestPendingCrashes() }
            }
        }
    }

    fun getRepository(context: Context): ErrorLogRepository {
        init(context)
        return repository ?: ErrorLogRepository(context.applicationContext)
    }

    fun setNonFatalCaptureEnabled(enabled: Boolean) {
        nonFatalEnabled.set(enabled)
    }

    fun isNonFatalCaptureEnabled(): Boolean = nonFatalEnabled.get()

    fun setCurrentScreen(screenName: String) {
        currentScreenName = screenName.ifBlank { "Studio" }
    }

    fun recordBreadcrumb(screen: String, action: String) {
        BreadcrumbRecorder.record(screen = screen, action = action)
    }

    fun recordNonFatal(
        tag: String,
        throwable: Throwable? = null,
        title: String,
        message: String? = null,
        severity: ErrorSeverity = ErrorSeverity.ERROR,
        contextMap: Map<String, String> = emptyMap()
    ) {
        val ctx = appContext ?: return
        if (!nonFatalEnabled.get() && severity != ErrorSeverity.FATAL) return

        val now = System.currentTimeMillis()
        val rawMsg = message?.takeIf { it.isNotBlank() }
            ?: throwable?.localizedMessage?.takeIf { it.isNotBlank() }
            ?: throwable?.javaClass?.simpleName
            ?: title

        val cleanTitle = PrivacyRedactor.redactText(title, 180).ifBlank { "Operation Error" }
        val cleanMsg = PrivacyRedactor.redactText(rawMsg, PrivacyRedactor.MAX_MESSAGE_LENGTH)

        val dedupKey = "$tag|$cleanTitle|$cleanMsg"
        synchronized(dedupLock) {
            if (dedupKey == lastDedupSignature && (now - lastDedupTimestampMs) < 2000L) {
                return
            }
            lastDedupSignature = dedupKey
            lastDedupTimestampMs = now
        }

        val env = captureEnvironment(ctx)
        val classification = CauseClassifier.classify(
            throwable = throwable,
            operationTag = tag,
            message = rawMsg,
            isOnline = env.isOnline,
            freeStorageBytes = env.freeStorageBytes
        )
        val enrichedContext = buildMap {
            put("screen", currentScreenName)
            put("operation", tag)
            put("network", env.networkPosture)
            put("storage", env.storageTier)
            putAll(contextMap)
        }
        val entity = ErrorLogEntity(
            timestampMs = now,
            appVersion = env.appVersion,
            deviceModel = env.deviceModel,
            osVersion = env.osVersion,
            severity = severity.name,
            likelyCause = classification.cause.name,
            causeReason = classification.reason,
            status = ErrorStatus.OPEN.name,
            operationTag = PrivacyRedactor.redactText(tag, 64),
            errorTitle = cleanTitle,
            errorMessage = cleanMsg,
            stackTrace = PrivacyRedactor.redactThrowableTrace(throwable),
            contextSummary = PrivacyRedactor.redactContextMap(enrichedContext),
            stepsToReproduce = BreadcrumbRecorder.snapshotSteps(),
            userNote = ""
        )

        val repo = repository ?: ErrorLogRepository(ctx)
        scope.launch {
            runCatching { repo.insertAndPrune(entity) }
        }
    }

    private fun installCrashHandlerIfNeeded(app: Context) {
        if (!handlerInstalled.compareAndSet(false, true)) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (crashInProgress.compareAndSet(false, true)) {
                runCatching {
                    writeStagedCrashSynchronously(app, thread.name, throwable)
                }
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    internal fun writeStagedCrashSynchronously(
        context: Context,
        threadName: String,
        throwable: Throwable
    ): File {
        val now = System.currentTimeMillis()
        val env = captureEnvironment(context)
        val rawMsg = throwable.localizedMessage?.takeIf { it.isNotBlank() }
            ?: throwable.message?.takeIf { it.isNotBlank() }
            ?: throwable.javaClass.simpleName
        val classification = CauseClassifier.classify(
            throwable = throwable,
            operationTag = "uncaught_crash",
            message = rawMsg,
            isOnline = env.isOnline,
            freeStorageBytes = env.freeStorageBytes
        )
        val contextMap = mapOf(
            "screen" to currentScreenName,
            "thread" to threadName,
            "network" to env.networkPosture,
            "storage" to env.storageTier
        )

        val json = JSONObject().apply {
            put("timestampMs", now)
            put("appVersion", env.appVersion)
            put("deviceModel", env.deviceModel)
            put("osVersion", env.osVersion)
            put("severity", ErrorSeverity.FATAL.name)
            put("likelyCause", classification.cause.name)
            put("causeReason", classification.reason)
            put("operationTag", "uncaught_crash")
            put("errorTitle", "Uncaught Crash (${throwable.javaClass.simpleName})")
            put("errorMessage", PrivacyRedactor.redactText(rawMsg, PrivacyRedactor.MAX_MESSAGE_LENGTH))
            put("stackTrace", PrivacyRedactor.redactThrowableTrace(throwable))
            put("contextSummary", PrivacyRedactor.redactContextMap(contextMap))
            put("stepsToReproduce", BreadcrumbRecorder.snapshotSteps())
        }

        val crashDir = File(context.filesDir, "diagnostics/pending_crashes").apply { mkdirs() }
        val fileName = "crash_${now}_${UUID.randomUUID().toString().take(8)}.json"
        val outFile = File(crashDir, fileName)
        outFile.writeText(json.toString(), Charsets.UTF_8)
        return outFile
    }

    fun captureEnvironment(context: Context): EnvironmentSnapshot {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val deviceLabel = when {
            model.isBlank() && manufacturer.isBlank() -> "Android Device"
            model.startsWith(manufacturer, ignoreCase = true) -> model
            manufacturer.isBlank() -> model
            else -> "$manufacturer $model"
        }
        val appVer = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        val osVer = "Android ${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT})"

        val online = runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork
            val caps = if (network != null) cm.getNetworkCapabilities(network) else null
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }.getOrDefault(false)

        val freeBytes = runCatching {
            StatFs(context.filesDir.absolutePath).availableBytes
        }.getOrDefault(-1L)

        return EnvironmentSnapshot(
            appVersion = appVer,
            deviceModel = deviceLabel,
            osVersion = osVer,
            isOnline = online,
            freeStorageBytes = freeBytes
        )
    }
}
