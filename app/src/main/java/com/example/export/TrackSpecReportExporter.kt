package com.example.export

import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.dsp.AudioKeyAndStatsAnalyzer
import com.example.dsp.ChapterMarker
import com.example.dsp.LoudnessReportAnalyzer
import java.util.Locale

/**
 * Generates shareable Markdown and HTML mastering & spec summary reports for a track.
 */
object TrackSpecReportExporter {

    fun buildMarkdown(
        record: AudioEntity,
        chapters: List<ChapterMarker> = emptyList(),
        versionTag: String = "",
        note: String = "",
        bpm: Int? = null,
        musicalKey: String? = null
    ): String = buildString {
        val report = LoudnessReportAnalyzer.estimateFromWaveform(record.waveformList)
        val silencePct = AudioKeyAndStatsAnalyzer.waveformSilencePercent(record.waveformList)
        appendLine("# ${record.title}")
        if (versionTag.isNotBlank()) appendLine("**Version:** `$versionTag`")
        appendLine()
        appendLine("## Audio Specifications")
        appendLine("| Property | Value |")
        appendLine("| --- | --- |")
        appendLine("| Artist | ${record.artist.ifBlank { "Unknown" }} |")
        appendLine("| Album | ${record.album.ifBlank { "—" }} |")
        appendLine("| Format | ${record.format.uppercase(Locale.US)} |")
        appendLine("| Bitrate | ${record.bitrateKbps} kbps |")
        appendLine("| Sample Rate | ${record.sampleRateHz} Hz |")
        appendLine("| Channels | ${if (record.channels >= 2) "Stereo (${record.channels})" else "Mono"} |")
        appendLine("| Duration | ${AudioRepository.formatDuration(record.durationMs)} |")
        appendLine("| File Size | ${AudioRepository.formatFileSize(record.fileSizeBytes)} |")
        appendLine()
        appendLine("## Loudness & Dynamics")
        appendLine("- **Est. Integrated Loudness:** ${String.format(Locale.US, "%.1f LUFS", report.integratedLufs)}")
        appendLine("- **Peak Level:** ${String.format(Locale.US, "%.1f dBFS", report.peakDbfs)}")
        appendLine("- **Crest Factor (Dynamic Range):** ${String.format(Locale.US, "%.1f dB", report.crestFactorDb)}")
        appendLine("- **Silence Ratio:** ${String.format(Locale.US, "%.1f%%", silencePct)}")
        if (bpm != null && bpm > 0) appendLine("- **Detected Tempo:** $bpm BPM")
        if (!musicalKey.isNullOrBlank()) appendLine("- **Estimated Key:** $musicalKey")
        if (note.isNotBlank()) {
            appendLine()
            appendLine("## Creator Notes")
            appendLine(note.trim())
        }
        if (chapters.isNotEmpty()) {
            appendLine()
            appendLine("## Chapters")
            chapters.forEachIndexed { idx, ch ->
                appendLine("${idx + 1}. **${AudioRepository.formatDuration(ch.startMs)}** — ${ch.title}")
            }
        }
    }

    fun buildHtml(
        record: AudioEntity,
        chapters: List<ChapterMarker> = emptyList(),
        versionTag: String = "",
        note: String = "",
        bpm: Int? = null,
        musicalKey: String? = null
    ): String {
        val report = LoudnessReportAnalyzer.estimateFromWaveform(record.waveformList)
        val silencePct = AudioKeyAndStatsAnalyzer.waveformSilencePercent(record.waveformList)
        val escTitle = escHtml(record.title)
        val badgeHtml = if (versionTag.isNotBlank()) {
            """<span class="badge">${escHtml(versionTag)}</span>"""
        } else ""
        val chaptersHtml = if (chapters.isNotEmpty()) {
            buildString {
                append("<h2>Chapters</h2><ul>")
                chapters.forEach { ch ->
                    append("<li><strong>${escHtml(AudioRepository.formatDuration(ch.startMs))}</strong> — ${escHtml(ch.title)}</li>")
                }
                append("</ul>")
            }
        } else ""
        val noteHtml = if (note.isNotBlank()) {
            "<h2>Creator Notes</h2><p>${escHtml(note.trim()).replace("\n", "<br>")}</p>"
        } else ""
        val bpmRow = if (bpm != null && bpm > 0) "<tr><td>Tempo</td><td>$bpm BPM</td></tr>" else ""
        val keyRow = if (!musicalKey.isNullOrBlank()) "<tr><td>Key</td><td>${escHtml(musicalKey)}</td></tr>" else ""

        return """
            <!doctype html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <title>$escTitle — Mastering Spec Card</title>
              <style>
                body{font-family:-apple-system,Segoe UI,Roboto,sans-serif;max-width:680px;margin:32px auto;padding:0 20px;color:#1b1b1f;background:#fafafa;}
                .card{background:#fff;border:1px solid #e4e4e7;border-radius:16px;padding:24px;}
                .badge{display:inline-block;background:#eef2ff;color:#4f46e5;padding:3px 10px;border-radius:999px;font-size:12px;font-weight:600;margin-left:8px;}
                table{width:100%;border-collapse:collapse;margin-top:12px;}
                td{padding:8px 4px;border-bottom:1px solid #f0f0f3;font-size:14px;}
                td:first-child{color:#666;width:44%;}
                td:last-child{font-weight:600;text-align:right;}
                h1{margin:0 0 6px;font-size:22px;}
                h2{margin:20px 0 6px;font-size:14px;text-transform:uppercase;letter-spacing:.06em;color:#666;}
              </style>
            </head>
            <body><div class="card">
              <h1>$escTitle $badgeHtml</h1>
              <p style="margin:0;color:#666;">${escHtml(record.artist.ifBlank { "Unknown Artist" })} • ${escHtml(record.format.uppercase(Locale.US))}</p>
              <h2>Audio Specifications</h2>
              <table>
                <tr><td>Bitrate</td><td>${record.bitrateKbps} kbps</td></tr>
                <tr><td>Sample Rate</td><td>${record.sampleRateHz} Hz</td></tr>
                <tr><td>Channels</td><td>${if (record.channels >= 2) "Stereo (${record.channels})" else "Mono"}</td></tr>
                <tr><td>Duration</td><td>${escHtml(AudioRepository.formatDuration(record.durationMs))}</td></tr>
                <tr><td>File Size</td><td>${escHtml(AudioRepository.formatFileSize(record.fileSizeBytes))}</td></tr>
              </table>
              <h2>Loudness &amp; Dynamics</h2>
              <table>
                <tr><td>Est. Loudness</td><td>${String.format(Locale.US, "%.1f LUFS", report.integratedLufs)}</td></tr>
                <tr><td>Peak Level</td><td>${String.format(Locale.US, "%.1f dBFS", report.peakDbfs)}</td></tr>
                <tr><td>Dynamic Range</td><td>${String.format(Locale.US, "%.1f dB", report.crestFactorDb)}</td></tr>
                <tr><td>Silence Ratio</td><td>${String.format(Locale.US, "%.1f%%", silencePct)}</td></tr>
                $bpmRow
                $keyRow
              </table>
              $noteHtml
              $chaptersHtml
            </div></body></html>
        """.trimIndent()
    }

    private fun escHtml(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
