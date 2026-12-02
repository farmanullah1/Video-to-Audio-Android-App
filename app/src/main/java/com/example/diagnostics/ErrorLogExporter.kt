package com.example.diagnostics

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.ErrorLogEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ErrorLogExporter {

    private const val DIAGNOSTICS_CACHE_DIR = "diagnostics"

    fun buildJson(context: Context, entries: List<ErrorLogEntity>): String {
        val env = ErrorLogManager.captureEnvironment(context)
        val root = JSONObject().apply {
            put("schemaVersion", 1)
            put("exportedAtIso", formatIsoTimestamp(System.currentTimeMillis()))
            put("appVersion", env.appVersion)
            put("deviceModel", env.deviceModel)
            put("osVersion", env.osVersion)
            put("privacyRedacted", true)
            put("entryCount", entries.size)
        }

        val itemsArray = JSONArray()
        for (entry in entries) {
            itemsArray.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("timestampMs", entry.timestampMs)
                    put("timestampIso", formatIsoTimestamp(entry.timestampMs))
                    put("appVersion", PrivacyRedactor.redactText(entry.appVersion, 64))
                    put("deviceModel", PrivacyRedactor.redactText(entry.deviceModel, 100))
                    put("osVersion", PrivacyRedactor.redactText(entry.osVersion, 64))
                    put("severity", ErrorSeverity.fromRaw(entry.severity).label)
                    put("likelyCause", ErrorCause.fromRaw(entry.likelyCause).label)
                    put("causeReason", PrivacyRedactor.redactText(entry.causeReason, 240))
                    put("status", ErrorStatus.fromRaw(entry.status).label)
                    put("operationTag", PrivacyRedactor.redactText(entry.operationTag, 64))
                    put("errorTitle", PrivacyRedactor.redactText(entry.errorTitle, 180))
                    put("errorMessage", PrivacyRedactor.redactText(entry.errorMessage, PrivacyRedactor.MAX_MESSAGE_LENGTH))
                    put("context", parseRedactedContext(entry.contextSummary))
                    put("stepsToReproduce", PrivacyRedactor.redactText(entry.stepsToReproduce, PrivacyRedactor.MAX_CONTEXT_LENGTH))
                    put("userNote", PrivacyRedactor.redactText(entry.userNote, 600))
                    put("stackTrace", PrivacyRedactor.redactText(entry.stackTrace, PrivacyRedactor.MAX_TRACE_LENGTH))
                }
            )
        }
        root.put("entries", itemsArray)
        return root.toString(2)
    }

    fun buildPlainText(context: Context, entries: List<ErrorLogEntity>): String {
        val env = ErrorLogManager.captureEnvironment(context)
        return buildString {
            appendLine("====================================================")
            appendLine("Video to Audio Tool - Redacted Diagnostic Report")
            appendLine("Exported: ${formatIsoTimestamp(System.currentTimeMillis())}")
            appendLine("App Version: ${env.appVersion}")
            appendLine("Device: ${env.deviceModel} | ${env.osVersion}")
            appendLine("Total Entries: ${entries.size} (PII & file paths scrubbed)")
            appendLine("====================================================")
            appendLine()

            if (entries.isEmpty()) {
                appendLine("No error log entries included.")
                return@buildString
            }

            entries.forEachIndexed { index, entry ->
                val severity = ErrorSeverity.fromRaw(entry.severity).label
                val cause = ErrorCause.fromRaw(entry.likelyCause).label
                val status = ErrorStatus.fromRaw(entry.status).label

                appendLine("[#${index + 1}] ${PrivacyRedactor.redactText(entry.errorTitle, 180)}")
                appendLine("Timestamp     : ${formatIsoTimestamp(entry.timestampMs)}")
                appendLine("Severity      : $severity")
                appendLine("Status        : $status")
                appendLine("Likely Cause  : $cause (${PrivacyRedactor.redactText(entry.causeReason, 240)})")
                appendLine("Operation     : ${PrivacyRedactor.redactText(entry.operationTag, 64)}")
                appendLine("App / Device  : ${entry.appVersion} | ${entry.deviceModel} | ${entry.osVersion}")
                appendLine("Message       : ${PrivacyRedactor.redactText(entry.errorMessage, PrivacyRedactor.MAX_MESSAGE_LENGTH)}")

                val steps = PrivacyRedactor.redactText(entry.stepsToReproduce, PrivacyRedactor.MAX_CONTEXT_LENGTH)
                if (steps.isNotBlank()) {
                    appendLine("Steps to Reproduce:")
                    steps.lines().forEach { line -> appendLine("  $line") }
                }

                val note = PrivacyRedactor.redactText(entry.userNote, 600)
                if (note.isNotBlank()) {
                    appendLine("User Note     : $note")
                }

                val ctx = formatContextReadable(entry.contextSummary)
                if (ctx.isNotBlank()) {
                    appendLine("Context       : $ctx")
                }

                val trace = PrivacyRedactor.redactText(entry.stackTrace, PrivacyRedactor.MAX_TRACE_LENGTH)
                if (trace.isNotBlank()) {
                    appendLine("Stack Trace:")
                    appendLine(trace)
                }
                appendLine("----------------------------------------------------")
                appendLine()
            }
        }
    }

    fun writeZipBundle(context: Context, entries: List<ErrorLogEntity>, outStream: OutputStream) {
        val env = ErrorLogManager.captureEnvironment(context)
        val jsonBytes = buildJson(context, entries).toByteArray(Charsets.UTF_8)
        val txtBytes = buildPlainText(context, entries).toByteArray(Charsets.UTF_8)
        val envSummary = buildString {
            appendLine("Video to Audio Tool - Environment Summary")
            appendLine("Exported: ${formatIsoTimestamp(System.currentTimeMillis())}")
            appendLine("App Version: ${env.appVersion}")
            appendLine("Device Model: ${env.deviceModel}")
            appendLine("OS Version: ${env.osVersion}")
            appendLine("Network Posture: ${env.networkPosture}")
            appendLine("Storage Tier: ${env.storageTier}")
            appendLine("Log Count: ${entries.size}")
            appendLine("Privacy: Offline-only capture; emails, URIs, tokens, IPs, and media file paths scrubbed.")
        }.toByteArray(Charsets.UTF_8)

        ZipOutputStream(outStream).use { zip ->
            zip.putNextEntry(ZipEntry("error_logs.json"))
            zip.write(jsonBytes)
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("error_report.txt"))
            zip.write(txtBytes)
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("environment_summary.txt"))
            zip.write(envSummary)
            zip.closeEntry()
        }
    }

    fun writeToUri(
        context: Context,
        targetUri: Uri,
        entries: List<ErrorLogEntity>,
        format: ErrorExportFormat
    ): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            writeFormatToStream(context, entries, format, out)
        } ?: error("Unable to open destination file for writing.")
    }

    fun createShareIntent(
        context: Context,
        entries: List<ErrorLogEntity>,
        format: ErrorExportFormat
    ): Result<Intent> = runCatching {
        val dir = File(context.cacheDir, DIAGNOSTICS_CACHE_DIR).apply { mkdirs() }
        pruneOldExportFiles(dir)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(dir, "studio_error_logs_$stamp.${format.extension}")
        outFile.outputStream().use { out ->
            writeFormatToStream(context, entries, format, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", outFile)
        Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Video to Audio Tool - Diagnostic Log (${entries.size} entries)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun defaultExportFileName(format: ErrorExportFormat, singleEntry: Boolean = false): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val prefix = if (singleEntry) "error_entry" else "error_logs"
        return "Studio_${prefix}_$stamp.${format.extension}"
    }

    fun formatIsoTimestamp(timestampMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(timestampMs))
    }

    fun formatContextPairs(contextSummary: String): List<Pair<String, String>> {
        if (contextSummary.isBlank() || contextSummary == "{}") return emptyList()
        return runCatching {
            val obj = JSONObject(contextSummary)
            val list = mutableListOf<Pair<String, String>>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val valStr = PrivacyRedactor.redactText(obj.optString(key, ""), 240)
                if (valStr.isNotBlank()) {
                    list.add(key to valStr)
                }
            }
            list
        }.getOrElse {
            listOf("detail" to PrivacyRedactor.redactText(contextSummary, 240))
        }
    }

    private fun writeFormatToStream(
        context: Context,
        entries: List<ErrorLogEntity>,
        format: ErrorExportFormat,
        out: OutputStream
    ) {
        when (format) {
            ErrorExportFormat.JSON -> out.write(buildJson(context, entries).toByteArray(Charsets.UTF_8))
            ErrorExportFormat.TEXT -> out.write(buildPlainText(context, entries).toByteArray(Charsets.UTF_8))
            ErrorExportFormat.ZIP -> writeZipBundle(context, entries, out)
        }
    }

    private fun parseRedactedContext(raw: String): Any {
        return runCatching {
            val obj = JSONObject(raw)
            val cleaned = JSONObject()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                cleaned.put(k, PrivacyRedactor.redactText(obj.optString(k, ""), 240))
            }
            cleaned
        }.getOrElse { PrivacyRedactor.redactText(raw, 400) }
    }

    private fun formatContextReadable(raw: String): String {
        val pairs = formatContextPairs(raw)
        return pairs.joinToString(" | ") { (k, v) -> "$k=$v" }
    }

    private fun pruneOldExportFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        dir.listFiles()?.forEach { f ->
            if (f.isFile && f.lastModified() < cutoff) {
                runCatching { f.delete() }
            }
        }
    }
}
