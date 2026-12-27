package com.example.export

import com.example.data.AudioEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure-Kotlin RSS 2.0 + iTunes podcast feed XML exporter.
 */
object PodcastRssExporter {

    fun buildFeedXml(
        channelTitle: String,
        channelDescription: String,
        author: String,
        episodes: List<AudioEntity>,
        baseEnclosureUrl: String = "https://example.com/episodes/"
    ): String {
        val safeTitle = escapeXml(channelTitle.ifBlank { "My Studio Podcast" })
        val safeDesc = escapeXml(channelDescription.ifBlank { "Episodes produced on-device with Video to Audio Tool." })
        val safeAuthor = escapeXml(author.ifBlank { "Creator" })
        val normalizedBase = if (baseEnclosureUrl.endsWith("/")) baseEnclosureUrl else "$baseEnclosureUrl/"
        val rfc822 = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">""")
            appendLine("  <channel>")
            appendLine("    <title>$safeTitle</title>")
            appendLine("    <description>$safeDesc</description>")
            appendLine("    <language>en-us</language>")
            appendLine("    <itunes:author>$safeAuthor</itunes:author>")
            appendLine("    <itunes:summary>$safeDesc</itunes:summary>")
            appendLine("    <lastBuildDate>${rfc822.format(Date())}</lastBuildDate>")

            episodes.forEach { ep ->
                val epTitle = escapeXml(ep.title.ifBlank { ep.outputFileName })
                val epDesc = escapeXml(
                    ep.aiSummary.ifBlank {
                        ep.transcriptText.take(280).replace("\n", " ").ifBlank { "Exported audio episode (${ep.format.uppercase()})." }
                    }
                )
                val mime = mimeForFormat(ep.format)
                val enclosureUrl = escapeXml(normalizedBase + ep.outputFileName.replace(" ", "%20"))
                val guid = escapeXml("aura-${ep.id}-${ep.timestamp}")
                val durFormatted = formatItunesDuration(ep.durationMs)
                val pubDate = rfc822.format(Date(ep.timestamp.coerceAtLeast(0L)))

                appendLine("    <item>")
                appendLine("      <title>$epTitle</title>")
                appendLine("      <description>$epDesc</description>")
                appendLine("      <itunes:author>${escapeXml(ep.artist.ifBlank { author.ifBlank { "Creator" } })}</itunes:author>")
                appendLine("      <guid isPermaLink=\"false\">$guid</guid>")
                appendLine("      <pubDate>$pubDate</pubDate>")
                appendLine("      <enclosure url=\"$enclosureUrl\" length=\"${ep.fileSizeBytes.coerceAtLeast(0L)}\" type=\"$mime\" />")
                appendLine("      <itunes:duration>$durFormatted</itunes:duration>")
                appendLine("    </item>")
            }

            appendLine("  </channel>")
            appendLine("</rss>")
        }
    }

    internal fun formatItunesDuration(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, mins, secs)
    }

    internal fun mimeForFormat(format: String): String = when (format.lowercase(Locale.US)) {
        "mp3" -> "audio/mpeg"
        "m4a", "mp4", "aac" -> "audio/mp4"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "ogg", "opus" -> "audio/ogg"
        else -> "application/octet-stream"
    }

    internal fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
