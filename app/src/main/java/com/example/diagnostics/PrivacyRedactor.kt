package com.example.diagnostics

import org.json.JSONObject
import java.io.PrintWriter
import java.io.StringWriter

object PrivacyRedactor {

    const val MAX_MESSAGE_LENGTH = 1000
    const val MAX_TRACE_LENGTH = 12_000
    const val MAX_CONTEXT_LENGTH = 2000

    private val emailRegex = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val jwtRegex = Regex("""\beyJ[A-Za-z0-9_\-]{8,}\.[A-Za-z0-9_\-]{8,}\.[A-Za-z0-9_\-]{8,}\b""")
    private val googleApiKeyRegex = Regex("""\bAIza[0-9A-Za-z_\-]{20,}\b""")
    private val oauthTokenRegex = Regex("""\bya29\.[0-9A-Za-z_\-\.]{16,}\b""")
    private val bearerRegex = Regex("""(?i)\b(?:authorization\s*[:=]\s*(?:bearer\s+)?|bearer\s+)[^\s,;\"']+""")
    private val secretAssignRegex = Regex("""(?i)(token|api_?key|secret|password|passwd|uid|user_?id|auth_?code)\s*[:=]\s*\"?[^\s,;\"'\}]{4,}\"?""")
    private val ipv4Regex = Regex("""\b(?:(?:25[0-5]|2[0-4]\d|[01]?\d\d?)\.){3}(?:25[0-5]|2[0-4]\d|[01]?\d\d?)\b""")
    private val contentUriRegex = Regex("""content://[^\s,;\"'()<>]+""")
    private val fileUriRegex = Regex("""file://[^\s,;\"'()<>]+""")
    private val externalStoragePathRegex = Regex("""(?:/storage/emulated/\d+|/sdcard|/mnt/[^\s/:]+)(?:/[^\s,;\"'()<>:]+)+""")
    private val appPrivateFileRegex = Regex("""/data/(?:user/\d+|data)/[A-Za-z0-9._]+/(?:files|cache|databases|shared_prefs|app_[^\s/]+)(?:/[^\s,;\"'()<>:]+)+""")

    private val blockedContextKeys = setOf(
        "email", "user_email", "uid", "userid", "user_id", "token", "id_token",
        "access_token", "refresh_token", "api_key", "secret", "password",
        "auth", "authorization", "uri", "filepath", "file_path", "path",
        "filename", "file_name", "title", "transcript", "lyrics", "displayname",
        "display_name", "account", "providerdata"
    )

    fun redactText(raw: String?, maxLength: Int = MAX_MESSAGE_LENGTH): String {
        if (raw.isNullOrBlank()) return ""
        var cleaned = raw.trim()
        cleaned = emailRegex.replace(cleaned, "[REDACTED_EMAIL]")
        cleaned = jwtRegex.replace(cleaned, "[REDACTED_JWT]")
        cleaned = googleApiKeyRegex.replace(cleaned, "[REDACTED_API_KEY]")
        cleaned = oauthTokenRegex.replace(cleaned, "[REDACTED_OAUTH_TOKEN]")
        cleaned = bearerRegex.replace(cleaned, "Bearer [REDACTED_TOKEN]")
        cleaned = secretAssignRegex.replace(cleaned) { match ->
            val key = match.groupValues.getOrNull(1)?.ifBlank { "credential" } ?: "credential"
            "$key=[REDACTED]"
        }
        cleaned = contentUriRegex.replace(cleaned, "[REDACTED_URI]")
        cleaned = fileUriRegex.replace(cleaned) { match ->
            redactPathPreservingExt(match.value.removePrefix("file://"))
        }
        cleaned = appPrivateFileRegex.replace(cleaned) { match ->
            redactPathPreservingExt(match.value)
        }
        cleaned = externalStoragePathRegex.replace(cleaned) { match ->
            redactPathPreservingExt(match.value)
        }
        cleaned = ipv4Regex.replace(cleaned, "[REDACTED_IP]")

        val safeMax = maxLength.coerceAtLeast(0)
        return when {
            cleaned.length <= safeMax -> cleaned
            safeMax <= 18 -> cleaned.take(safeMax)
            else -> cleaned.take(safeMax - 18) + "... [truncated]"
        }
    }

    fun redactThrowableTrace(throwable: Throwable?): String {
        if (throwable == null) return ""
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        return redactText(sw.toString(), MAX_TRACE_LENGTH)
    }

    fun redactContextMap(context: Map<String, String>): String {
        if (context.isEmpty()) return "{}"
        val json = JSONObject()
        for ((rawKey, rawVal) in context) {
            val key = rawKey.trim()
            if (key.isEmpty()) continue
            val normalizedKey = key.lowercase().replace("-", "_")
            if (normalizedKey in blockedContextKeys ||
                normalizedKey.contains("token") ||
                normalizedKey.contains("secret") ||
                normalizedKey.contains("email") ||
                normalizedKey.contains("password")
            ) {
                json.put(key, "[REDACTED]")
            } else {
                json.put(key, redactText(rawVal, maxLength = 240))
            }
        }
        val rendered = json.toString()
        return if (rendered.length > MAX_CONTEXT_LENGTH) {
            rendered.take(MAX_CONTEXT_LENGTH - 16) + "...[truncated]}"
        } else {
            rendered
        }
    }

    private fun redactPathPreservingExt(path: String): String {
        val lastSegment = path.substringAfterLast('/', "")
        val ext = lastSegment.substringAfterLast('.', "")
        return if (ext.isNotEmpty() && ext.length <= 6 && ext.all { it.isLetterOrDigit() }) {
            "[REDACTED_PATH/*.$ext]"
        } else {
            "[REDACTED_PATH]"
        }
    }
}
