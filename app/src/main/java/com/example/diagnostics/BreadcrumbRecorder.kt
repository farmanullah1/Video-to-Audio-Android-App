package com.example.diagnostics

import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

data class Breadcrumb(
    val timestampMs: Long,
    val screen: String,
    val action: String
)

object BreadcrumbRecorder {
    private const val MAX_BREADCRUMBS = 15
    private val lock = Any()
    private val buffer = ArrayDeque<Breadcrumb>(MAX_BREADCRUMBS)
    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm:ss", Locale.US)
    }

    fun record(screen: String, action: String, timestampMs: Long = System.currentTimeMillis()) {
        val cleanScreen = PrivacyRedactor.redactText(screen, 48).ifBlank { "Studio" }
        val cleanAction = PrivacyRedactor.redactText(action, 140)
        if (cleanAction.isBlank()) return

        synchronized(lock) {
            val last = buffer.peekLast()
            if (last != null &&
                last.screen == cleanScreen &&
                last.action == cleanAction &&
                (timestampMs - last.timestampMs) < 1200L
            ) {
                return
            }
            if (buffer.size >= MAX_BREADCRUMBS) {
                buffer.removeFirst()
            }
            buffer.addLast(Breadcrumb(timestampMs = timestampMs, screen = cleanScreen, action = cleanAction))
        }
    }

    fun snapshotSteps(): String {
        val items = synchronized(lock) { buffer.toList() }
        if (items.isEmpty()) return ""
        val formatter = timeFormat.get()
        return items.mapIndexed { idx, b ->
            val timeStr = formatter?.format(Date(b.timestampMs)) ?: ""
            if (timeStr.isNotEmpty()) {
                "${idx + 1}. [$timeStr • ${b.screen}] ${b.action}"
            } else {
                "${idx + 1}. [${b.screen}] ${b.action}"
            }
        }.joinToString("\n")
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
        }
    }
}
