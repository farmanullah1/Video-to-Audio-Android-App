package com.example.diagnostics

enum class ErrorSeverity(val label: String, val priority: Int) {
    FATAL("Fatal", 4),
    ERROR("Error", 3),
    WARNING("Warning", 2),
    INFO("Info", 1);

    companion object {
        fun fromRaw(raw: String?): ErrorSeverity =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ERROR
    }
}

enum class ErrorCause(val label: String, val shortLabel: String) {
    APP("App", "App"),
    DEVICE("Device", "Device"),
    NETWORK("Network", "Network"),
    THIRD_PARTY_SERVICE("Third-Party Service", "3rd-Party"),
    UNKNOWN("Unknown", "Unknown");

    companion object {
        fun fromRaw(raw: String?): ErrorCause =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: UNKNOWN
    }
}

enum class ErrorStatus(val label: String) {
    OPEN("Open"),
    ACKNOWLEDGED("Acknowledged"),
    RESOLVED("Resolved");

    companion object {
        fun fromRaw(raw: String?): ErrorStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

enum class ErrorExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val description: String
) {
    JSON(
        label = "Redacted JSON",
        extension = "json",
        mimeType = "application/json",
        description = "Structured machine-readable diagnostics log"
    ),
    TEXT(
        label = "Plain-Text Report",
        extension = "txt",
        mimeType = "text/plain",
        description = "Readable bug report with metadata & steps"
    ),
    ZIP(
        label = "Diagnostic ZIP Bundle",
        extension = "zip",
        mimeType = "application/zip",
        description = "Compressed JSON, text report & environment summary"
    )
}

data class EnvironmentSnapshot(
    val appVersion: String,
    val deviceModel: String,
    val osVersion: String,
    val isOnline: Boolean,
    val freeStorageBytes: Long
) {
    val networkPosture: String
        get() = if (isOnline) "Online" else "Offline"

    val storageTier: String
        get() = when {
            freeStorageBytes < 0L -> "Unknown"
            freeStorageBytes < 100L * 1024L * 1024L -> "Critical (<100 MB free)"
            freeStorageBytes < 500L * 1024L * 1024L -> "Low (<500 MB free)"
            else -> "Healthy (>=500 MB free)"
        }
}
