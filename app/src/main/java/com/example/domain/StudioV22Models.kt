package com.example.domain

import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.dsp.FadeCurveType
import com.example.dsp.GainEnvelopeConfig
import com.example.dsp.GainKeyframe
import com.example.text.LrcCodec
import com.example.text.SrtCodec
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// -----------------------------------------------------------------------------
// 1. Saved A-B Phrase Loops & Shadowing Mode
// -----------------------------------------------------------------------------

data class SavedPhraseLoop(
    val id: String,
    val recordId: Long,
    val label: String,
    val startMs: Long,
    val endMs: Long,
    val shadowPauseSec: Float = 0f,
    val rampTempo: Boolean = false,
    val startSpeed: Float = 0.75f,
    val targetSpeed: Float = 1.0f
) {
    val safeStartMs: Long get() = startMs.coerceAtLeast(0L)
    val safeEndMs: Long get() = endMs.coerceAtLeast(safeStartMs + 500L)
    val durationMs: Long get() = (safeEndMs - safeStartMs).coerceAtLeast(500L)
    val clampedPauseSec: Float get() = shadowPauseSec.coerceIn(0f, 5f)
}

object PhraseLoopCodec {
    private const val MAX_TOTAL_LOOPS = 120

    fun encode(loops: List<SavedPhraseLoop>): String {
        val arr = JSONArray()
        for (loop in loops.takeLast(MAX_TOTAL_LOOPS)) {
            arr.put(
                JSONObject().apply {
                    put("id", loop.id)
                    put("recordId", loop.recordId)
                    put("label", loop.label)
                    put("startMs", loop.safeStartMs)
                    put("endMs", loop.safeEndMs)
                    put("shadowPauseSec", loop.clampedPauseSec.toDouble())
                    put("rampTempo", loop.rampTempo)
                    put("startSpeed", loop.startSpeed.toDouble())
                    put("targetSpeed", loop.targetSpeed.toDouble())
                }
            )
        }
        return arr.toString()
    }

    fun decode(raw: String): List<SavedPhraseLoop> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val recordId = obj.optLong("recordId", -1L)
                    if (recordId <= 0L) continue
                    val startMs = obj.optLong("startMs", 0L).coerceAtLeast(0L)
                    val endMs = obj.optLong("endMs", startMs + 2000L).coerceAtLeast(startMs + 500L)
                    add(
                        SavedPhraseLoop(
                            id = id,
                            recordId = recordId,
                            label = obj.optString("label", "Loop").ifBlank { "Loop" },
                            startMs = startMs,
                            endMs = endMs,
                            shadowPauseSec = obj.optDouble("shadowPauseSec", 0.0).toFloat().coerceIn(0f, 5f),
                            rampTempo = obj.optBoolean("rampTempo", false),
                            startSpeed = obj.optDouble("startSpeed", 0.75).toFloat().coerceIn(0.5f, 2.0f),
                            targetSpeed = obj.optDouble("targetSpeed", 1.0).toFloat().coerceIn(0.5f, 2.0f)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

object PhraseLoopStateMachine {
    fun speedForCycle(
        loop: SavedPhraseLoop,
        completedCycles: Int,
        rampSteps: Int = 4
    ): Float {
        if (!loop.rampTempo) return loop.targetSpeed.coerceIn(0.5f, 2.0f)
        val steps = rampSteps.coerceAtLeast(1)
        val progress = (completedCycles.coerceAtLeast(0).toFloat() / steps.toFloat()).coerceIn(0f, 1f)
        val speed = loop.startSpeed + (loop.targetSpeed - loop.startSpeed) * progress
        return (speed * 20f).roundToInt() / 20f
    }

    fun shouldTriggerLoopEnd(positionMs: Long, loop: SavedPhraseLoop, graceMs: Long = 120L): Boolean {
        return positionMs >= (loop.safeEndMs - graceMs).coerceAtLeast(loop.safeStartMs)
    }

    fun shadowPauseDurationMs(loop: SavedPhraseLoop): Long =
        (loop.clampedPauseSec * 1000f).toLong().coerceIn(0L, 5000L)
}

// -----------------------------------------------------------------------------
// 2. Tap BPM Stability Estimator
// -----------------------------------------------------------------------------

enum class BpmStability(val label: String) {
    WAITING("Tap 2+ times"),
    TIGHT("Tight"),
    STEADY("Steady"),
    DRIFT("Loose")
}

data class TapBpmSnapshot(
    val bpm: Int?,
    val tapCount: Int,
    val confidence: Float,
    val stability: BpmStability,
    val beatIntervalMs: Long?
)

object TapBpmEstimator {
    const val RESET_TIMEOUT_MS = 3000L
    private const val MAX_TAPS = 12

    fun registerTap(existingTaps: List<Long>, nowMs: Long): List<Long> {
        val last = existingTaps.lastOrNull()
        return if (last != null && nowMs - last > RESET_TIMEOUT_MS) {
            listOf(nowMs)
        } else {
            (existingTaps + nowMs).takeLast(MAX_TAPS)
        }
    }

    fun analyze(taps: List<Long>): TapBpmSnapshot {
        if (taps.size < 2) {
            return TapBpmSnapshot(
                bpm = null,
                tapCount = taps.size,
                confidence = 0f,
                stability = BpmStability.WAITING,
                beatIntervalMs = null
            )
        }
        val intervals = taps.zipWithNext { a, b -> (b - a).toDouble() }
            .filter { it in 200.0..2000.0 }
        if (intervals.isEmpty()) {
            return TapBpmSnapshot(null, taps.size, 0f, BpmStability.WAITING, null)
        }
        val sorted = intervals.sorted()
        val median = if (sorted.size % 2 == 1) {
            sorted[sorted.size / 2]
        } else {
            (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2.0
        }
        val mean = intervals.average()
        val variance = intervals.map { (it - mean) * (it - mean) }.average()
        val stdDev = sqrt(variance)
        val cv = if (mean > 0.0) stdDev / mean else 1.0
        val bpm = (60_000.0 / median).roundToInt().coerceIn(30, 300)
        val confidence = ((1.0 - (cv * 4.5)).coerceIn(0.15, 1.0) * (intervals.size / 5.0).coerceIn(0.4, 1.0)).toFloat()
        val stability = when {
            intervals.size < 2 -> BpmStability.WAITING
            cv <= 0.045 -> BpmStability.TIGHT
            cv <= 0.11 -> BpmStability.STEADY
            else -> BpmStability.DRIFT
        }
        return TapBpmSnapshot(
            bpm = bpm,
            tapCount = taps.size,
            confidence = confidence.coerceIn(0f, 1f),
            stability = stability,
            beatIntervalMs = median.toLong().coerceAtLeast(200L)
        )
    }
}

// -----------------------------------------------------------------------------
// 3. Stereo Goniometer / Vectorscope Math
// -----------------------------------------------------------------------------

enum class MonoSafetyState(val label: String) {
    SAFE("Mono Safe"),
    WIDE("Wide Stereo"),
    PHASE_RISK("Phase Risk")
}

data class ScopePoint(val x: Float, val y: Float)

object StereoScopeMath {
    fun classifyMonoSafety(phaseCorrelation: Float): MonoSafetyState = when {
        phaseCorrelation < 0.0f -> MonoSafetyState.PHASE_RISK
        phaseCorrelation < 0.35f -> MonoSafetyState.WIDE
        else -> MonoSafetyState.SAFE
    }

    /**
     * Generates deterministic Lissajous goniometer coordinates (`-1..1`) from a waveform
     * envelope, stereo balance (`-1..1`), and phase correlation (`-1..1`).
     */
    fun projectPoints(
        waveform: List<Float>,
        balance: Float,
        phaseCorrelation: Float,
        maxPoints: Int = 96
    ): List<ScopePoint> {
        val count = maxPoints.coerceIn(16, 160)
        val bal = balance.coerceIn(-1f, 1f)
        val corr = phaseCorrelation.coerceIn(-1f, 1f)
        // Map correlation (+1 = pure vertical M axis, 0 = circle, -1 = pure horizontal S axis)
        val midWeight = ((corr + 1f) * 0.5f).coerceIn(0.08f, 1f)
        val sideWeight = (1f - midWeight).coerceIn(0.04f, 0.96f)
        val src = if (waveform.isEmpty()) List(32) { 0.35f } else waveform

        return List(count) { i ->
            val srcIdx = ((i.toFloat() / count.toFloat()) * src.lastIndex).roundToInt().coerceIn(0, src.lastIndex)
            val amp = abs(src[srcIdx]).coerceIn(0.08f, 1f)
            val angle = i * 0.67 + amp * 3.1
            val mid = sin(angle).toFloat() * amp * midWeight
            val side = cos(angle * 1.37).toFloat() * amp * (0.28f + sideWeight * 0.72f)
            // Rotate slightly by balance so L/R lean reads immediately on the arc
            val x = (side + bal * amp * 0.38f).coerceIn(-0.96f, 0.96f)
            val y = (mid * 0.92f).coerceIn(-0.96f, 0.96f)
            ScopePoint(x, y)
        }
    }
}

// -----------------------------------------------------------------------------
// 4. Gain Envelope Preset Curves
// -----------------------------------------------------------------------------

enum class GainEnvelopePreset(val label: String) {
    FLAT("Flat"),
    PODCAST_INTRO("Podcast Intro"),
    SMOOTH_DIP("Smooth Dip"),
    FADE_TAIL("Fade Tail")
}

object GainEnvelopePresets {
    fun build(preset: GainEnvelopePreset, durationMs: Long): GainEnvelopeConfig {
        val dur = durationMs.coerceAtLeast(2_000L)
        return when (preset) {
            GainEnvelopePreset.FLAT -> GainEnvelopeConfig()
            GainEnvelopePreset.PODCAST_INTRO -> GainEnvelopeConfig(
                fadeInMs = (dur * 0.10f).toLong().coerceIn(1_200L, 4_000L),
                fadeOutMs = (dur * 0.10f).toLong().coerceIn(1_500L, 5_000L),
                fadeInCurve = FadeCurveType.EASE_IN_OUT,
                fadeOutCurve = FadeCurveType.LOGARITHMIC,
                keyframes = listOf(
                    GainKeyframe(0.0f, 0f),
                    GainKeyframe(0.18f, -1.5f),
                    GainKeyframe(0.82f, -1.5f),
                    GainKeyframe(1.0f, 0f)
                )
            )
            GainEnvelopePreset.SMOOTH_DIP -> GainEnvelopeConfig(
                fadeInMs = 800L.coerceAtMost(dur / 5L),
                fadeOutMs = 1200L.coerceAtMost(dur / 5L),
                fadeInCurve = FadeCurveType.S_CURVE,
                fadeOutCurve = FadeCurveType.S_CURVE,
                keyframes = listOf(
                    GainKeyframe(0.0f, 0f),
                    GainKeyframe(0.32f, 0f),
                    GainKeyframe(0.50f, -11f),
                    GainKeyframe(0.68f, 0f),
                    GainKeyframe(1.0f, 0f)
                )
            )
            GainEnvelopePreset.FADE_TAIL -> GainEnvelopeConfig(
                fadeInMs = 0L,
                fadeOutMs = (dur * 0.22f).toLong().coerceIn(2_000L, 8_000L),
                fadeOutCurve = FadeCurveType.LOGARITHMIC,
                keyframes = emptyList()
            )
        }
    }
}

// -----------------------------------------------------------------------------
// 5. Recent Export History (Bounded Ring Buffer)
// -----------------------------------------------------------------------------

enum class ExportHistoryKind(val label: String) {
    AUDIO("Audio"),
    AUDIOGRAM("Video"),
    ZIP("Bundle"),
    BACKUP("Backup")
}

data class ExportHistoryEntry(
    val id: String,
    val recordId: Long,
    val title: String,
    val kind: ExportHistoryKind,
    val formatLabel: String,
    val fileSizeBytes: Long,
    val timestampMs: Long,
    val uriString: String = ""
)

object ExportHistoryCodec {
    const val MAX_ENTRIES = 50

    fun prepend(
        existing: List<ExportHistoryEntry>,
        entry: ExportHistoryEntry
    ): List<ExportHistoryEntry> {
        return (listOf(entry) + existing.filterNot { it.id == entry.id }).take(MAX_ENTRIES)
    }

    fun encode(entries: List<ExportHistoryEntry>): String {
        val arr = JSONArray()
        for (item in entries.take(MAX_ENTRIES)) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("recordId", item.recordId)
                    put("title", item.title)
                    put("kind", item.kind.name)
                    put("formatLabel", item.formatLabel)
                    put("fileSizeBytes", item.fileSizeBytes.coerceAtLeast(0L))
                    put("timestampMs", item.timestampMs)
                    put("uriString", item.uriString)
                }
            )
        }
        return arr.toString()
    }

    fun decode(raw: String): List<ExportHistoryEntry> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val kind = ExportHistoryKind.entries.firstOrNull {
                        it.name == obj.optString("kind")
                    } ?: ExportHistoryKind.AUDIO
                    add(
                        ExportHistoryEntry(
                            id = id,
                            recordId = obj.optLong("recordId", -1L),
                            title = obj.optString("title", "Export").ifBlank { "Export" },
                            kind = kind,
                            formatLabel = obj.optString("formatLabel", "M4A"),
                            fileSizeBytes = obj.optLong("fileSizeBytes", 0L).coerceAtLeast(0L),
                            timestampMs = obj.optLong("timestampMs", 0L),
                            uriString = obj.optString("uriString", "")
                        )
                    )
                }
            }.take(MAX_ENTRIES)
        }.getOrDefault(emptyList())
    }
}

// -----------------------------------------------------------------------------
// 6. Creator Listening & Storage Insights Aggregator
// -----------------------------------------------------------------------------

data class FormatShare(
    val format: String,
    val count: Int,
    val fraction: Float
)

data class CreatorInsightsSummary(
    val totalTracks: Int,
    val totalDurationMs: Long,
    val totalAudioBytes: Long,
    val estimatedBytesSaved: Long,
    val topFormat: String,
    val formatShares: List<FormatShare>,
    val dailyActivityCounts: List<Int> // 7 entries, oldest -> today
) {
    val totalMinutes: Long get() = totalDurationMs / 60_000L
}

object CreatorInsightsAggregator {
    private const val DAY_MS = 86_400_000L
    // Conservative video-to-audio ratio (average MP4 video is ~7x larger than extracted audio)
    private const val EST_VIDEO_MULTIPLIER = 6L

    fun compute(records: List<AudioEntity>, nowMs: Long = System.currentTimeMillis()): CreatorInsightsSummary {
        if (records.isEmpty()) {
            return CreatorInsightsSummary(
                totalTracks = 0,
                totalDurationMs = 0L,
                totalAudioBytes = 0L,
                estimatedBytesSaved = 0L,
                topFormat = "—",
                formatShares = emptyList(),
                dailyActivityCounts = List(7) { 0 }
            )
        }
        val totalDuration = records.sumOf { it.durationMs.coerceAtLeast(0L) }
        val totalBytes = records.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
        val countsByFormat = records.groupingBy { it.format.uppercase(Locale.US).ifBlank { "AUDIO" } }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
        val shares = countsByFormat.take(4).map { (fmt, count) ->
            FormatShare(
                format = fmt,
                count = count,
                fraction = (count.toFloat() / records.size.toFloat()).coerceIn(0f, 1f)
            )
        }
        val daily = MutableList(7) { 0 }
        for (r in records) {
            val ageMs = (nowMs - r.timestamp).coerceAtLeast(0L)
            val daysAgo = (ageMs / DAY_MS).toInt()
            if (daysAgo in 0..6) {
                daily[6 - daysAgo] += 1
            }
        }
        return CreatorInsightsSummary(
            totalTracks = records.size,
            totalDurationMs = totalDuration,
            totalAudioBytes = totalBytes,
            estimatedBytesSaved = totalBytes * EST_VIDEO_MULTIPLIER,
            topFormat = countsByFormat.firstOrNull()?.key ?: "—",
            formatShares = shares,
            dailyActivityCounts = daily
        )
    }

    fun formatBytesCompact(bytes: Long): String {
        if (bytes < 1_024L) return "${bytes.coerceAtLeast(0L)} B"
        val kb = bytes / 1_024.0
        if (kb < 1_024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1_024.0
        if (mb < 1_024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1_024.0)
    }
}

// -----------------------------------------------------------------------------
// 7. Audiogram Multi-Chapter Overlay Timeline
// -----------------------------------------------------------------------------

data class AudiogramChapterMarker(
    val positionMs: Long,
    val title: String
)

data class AudiogramChapterOverlayState(
    val activeTitle: String,
    val chapterIndex: Int, // 1-based
    val totalChapters: Int,
    val crossfadeAlpha: Float
)

object AudiogramChapterTimeline {
    fun buildFromBookmarks(bookmarks: List<BookmarkEntity>): List<AudiogramChapterMarker> {
        return bookmarks
            .sortedBy { it.positionMs }
            .mapIndexed { idx, bm ->
                AudiogramChapterMarker(
                    positionMs = bm.positionMs.coerceAtLeast(0L),
                    title = bm.label.trim().ifBlank { "Chapter ${idx + 1}" }
                )
            }
    }

    fun resolveAt(
        markers: List<AudiogramChapterMarker>,
        positionMs: Long,
        fadeWindowMs: Long = 650L
    ): AudiogramChapterOverlayState? {
        if (markers.isEmpty()) return null
        val sorted = markers.sortedBy { it.positionMs }
        var activeIdx = 0
        for (i in sorted.indices) {
            if (positionMs >= sorted[i].positionMs) activeIdx = i
        }
        val active = sorted[activeIdx]
        val safeFade = fadeWindowMs.coerceAtLeast(150L).toFloat()
        val timeSinceStart = (positionMs - active.positionMs).coerceAtLeast(0L).toFloat()
        val fadeInAlpha = if (activeIdx == 0 && active.positionMs == 0L) 1f else (timeSinceStart / safeFade).coerceIn(0f, 1f)
        val next = sorted.getOrNull(activeIdx + 1)
        val fadeOutAlpha = if (next != null) {
            val timeUntilNext = (next.positionMs - positionMs).coerceAtLeast(0L).toFloat()
            (timeUntilNext / safeFade).coerceIn(0f, 1f)
        } else 1f
        return AudiogramChapterOverlayState(
            activeTitle = active.title,
            chapterIndex = activeIdx + 1,
            totalChapters = sorted.size,
            crossfadeAlpha = minOf(fadeInAlpha, fadeOutAlpha).coerceIn(0f, 1f)
        )
    }
}

// -----------------------------------------------------------------------------
// 8. Scrubber Floating Lyric / Transcript Preview Helper
// -----------------------------------------------------------------------------

object ScrubberPreviewHelper {
    fun snippetAt(
        positionMs: Long,
        lyricsText: String,
        transcriptText: String
    ): String? {
        if (lyricsText.isNotBlank()) {
            val lines = LrcCodec.parse(lyricsText)
            val hit = lines.lastOrNull { (it.startMs ?: Long.MAX_VALUE) <= positionMs }?.text
                ?: lines.firstOrNull { it.text.isNotBlank() }?.text
            if (!hit.isNullOrBlank()) return hit.trim().take(68)
        }
        if (transcriptText.isNotBlank()) {
            val cues = SrtCodec.parse(transcriptText)
            val activeCue = cues.firstOrNull { positionMs in it.startMs..it.endMs }
                ?: cues.lastOrNull { it.startMs <= positionMs }
                ?: cues.firstOrNull()
            if (activeCue != null && activeCue.text.isNotBlank()) {
                return activeCue.text.replace('\n', ' ').trim().take(68)
            }
        }
        return null
    }
}
