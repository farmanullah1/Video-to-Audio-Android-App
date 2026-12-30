package com.example.domain

import com.example.data.AudioEntity
import com.example.text.LrcCodec
import com.example.text.SrtCodec
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

// -----------------------------------------------------------------------------
// 1. Procedural Ambient Soundscapes
// -----------------------------------------------------------------------------

enum class AmbientSoundscape(
    val label: String,
    val subtitle: String
) {
    OFF("Off", "Silent background"),
    RAIN("Rain", "Soft filtered rainfall"),
    VINYL_CRACKLE("Vinyl", "Warm analog crackle"),
    BROWN_NOISE("Brown Noise", "Deep focus rumble"),
    STUDIO_FAN("Studio Fan", "Gentle air hum")
}

// -----------------------------------------------------------------------------
// 2. Live A/B Crossfader Deck Math
// -----------------------------------------------------------------------------

enum class CrossfadeCurve(val label: String) {
    LINEAR("Linear"),
    EQUAL_POWER("Equal Power")
}

data class CrossfadeGains(val gainA: Float, val gainB: Float)

object CrossfadeDeckMath {
    fun computeGains(position: Float, curve: CrossfadeCurve): CrossfadeGains {
        val x = position.coerceIn(0f, 1f)
        return when (curve) {
            CrossfadeCurve.LINEAR -> CrossfadeGains(gainA = 1f - x, gainB = x)
            CrossfadeCurve.EQUAL_POWER -> {
                val angle = x * (PI / 2.0)
                CrossfadeGains(
                    gainA = cos(angle).toFloat().coerceIn(0f, 1f),
                    gainB = sin(angle).toFloat().coerceIn(0f, 1f)
                )
            }
        }
    }

    fun tempoRatioLabel(durationMsA: Long, durationMsB: Long): String {
        if (durationMsA <= 0L || durationMsB <= 0L) return "—"
        val ratio = durationMsB.toFloat() / durationMsA.toFloat()
        return String.format(Locale.US, "%.2f× len", ratio)
    }
}

// -----------------------------------------------------------------------------
// 3. Smart Highlight Soundbite Finder
// -----------------------------------------------------------------------------

data class SoundbiteCandidate(
    val rank: Int,
    val startMs: Long,
    val endMs: Long,
    val score: Float,
    val reasonLabel: String,
    val previewSnippet: String
)

object SoundbiteFinder {
    val PRESET_DURATIONS_SEC = listOf(15, 30, 60)

    fun findHighlights(
        waveform: List<Float>,
        durationMs: Long,
        clipSeconds: Int = 30,
        lyricsText: String = "",
        transcriptText: String = "",
        maxResults: Int = 3
    ): List<SoundbiteCandidate> {
        val safeDur = durationMs.coerceAtLeast(1_000L)
        val clipMs = (clipSeconds.coerceIn(5, 120) * 1000L).coerceAtMost(safeDur)
        if (safeDur <= clipMs) {
            return listOf(
                SoundbiteCandidate(
                    rank = 1,
                    startMs = 0L,
                    endMs = safeDur,
                    score = 1f,
                    reasonLabel = "Full track",
                    previewSnippet = snippetForWindow(0L, safeDur, lyricsText, transcriptText)
                )
            )
        }
        val samples = if (waveform.size >= 8) waveform else List(64) { i ->
            (0.32f + 0.45f * abs(sin(i * 0.47))).toFloat()
        }
        val cues = if (transcriptText.isNotBlank()) SrtCodec.parse(transcriptText) else emptyList()
        val windowCount = (samples.size * (clipMs.toDouble() / safeDur.toDouble())).roundToInt().coerceIn(2, samples.size)
        val step = (windowCount / 3).coerceAtLeast(1)

        data class ScoredWindow(val startIdx: Int, val energy: Float, val peak: Float, val cueBonus: Float)

        val candidates = mutableListOf<ScoredWindow>()
        var idx = 0
        while (idx + windowCount <= samples.size) {
            val slice = samples.subList(idx, idx + windowCount)
            val meanEnergy = slice.map { abs(it).coerceIn(0f, 1f) }.average().toFloat()
            val peak = slice.maxOf { abs(it).coerceIn(0f, 1f) }
            val startMs = (safeDur * idx / samples.size)
            val endMs = (startMs + clipMs).coerceAtMost(safeDur)
            val cueHits = cues.count { it.startMs in startMs..endMs }
            val bonus = (cueHits * 0.08f).coerceAtMost(0.32f)
            candidates += ScoredWindow(idx, meanEnergy, peak, bonus)
            idx += step
        }

        // Greedy non-overlapping top-K picker
        val chosen = mutableListOf<ScoredWindow>()
        val minGap = (windowCount * 0.6f).roundToInt().coerceAtLeast(1)
        for (item in candidates.sortedByDescending { it.energy * 0.7f + it.peak * 0.25f + it.cueBonus }) {
            if (chosen.size >= maxResults) break
            if (chosen.none { abs(it.startIdx - item.startIdx) < minGap }) {
                chosen += item
            }
        }
        val maxScore = chosen.maxOfOrNull { it.energy + it.cueBonus }?.coerceAtLeast(0.01f) ?: 1f

        return chosen.mapIndexed { rankIdx, win ->
            val startMs = (safeDur * win.startIdx / samples.size).coerceIn(0L, safeDur - clipMs)
            val endMs = (startMs + clipMs).coerceAtMost(safeDur)
            val normScore = ((win.energy + win.cueBonus) / maxScore).coerceIn(0.25f, 1f)
            val reason = when {
                win.cueBonus >= 0.16f -> "Dense dialogue"
                win.peak >= 0.88f -> "Peak hook"
                else -> "High energy"
            }
            SoundbiteCandidate(
                rank = rankIdx + 1,
                startMs = startMs,
                endMs = endMs,
                score = normScore,
                reasonLabel = reason,
                previewSnippet = snippetForWindow(startMs, endMs, lyricsText, transcriptText)
            )
        }
    }

    private fun snippetForWindow(
        startMs: Long,
        endMs: Long,
        lyricsText: String,
        transcriptText: String
    ): String {
        if (lyricsText.isNotBlank()) {
            val hit = LrcCodec.parse(lyricsText)
                .firstOrNull { (it.startMs ?: -1L) in startMs..endMs && it.text.isNotBlank() }?.text
            if (!hit.isNullOrBlank()) return hit.trim().take(54)
        }
        if (transcriptText.isNotBlank()) {
            val hit = SrtCodec.parse(transcriptText)
                .firstOrNull { it.startMs in startMs..endMs && it.text.isNotBlank() }?.text
            if (!hit.isNullOrBlank()) return hit.replace('\n', ' ').trim().take(54)
        }
        return "Peak waveform segment"
    }
}

// -----------------------------------------------------------------------------
// 4. Loudness & Clipping Timeline Heat Strip Math
// -----------------------------------------------------------------------------

enum class HeatStripZone(val label: String) {
    QUIET("Quiet"),
    OPTIMAL("Optimal"),
    HOT("Hot"),
    CLIP_RISK("Peak Risk")
}

object LoudnessHeatStripMath {
    fun classifyAmplitude(amp: Float): HeatStripZone {
        val a = abs(amp).coerceIn(0f, 1f)
        return when {
            a >= 0.92f -> HeatStripZone.CLIP_RISK
            a >= 0.72f -> HeatStripZone.HOT
            a >= 0.22f -> HeatStripZone.OPTIMAL
            else -> HeatStripZone.QUIET
        }
    }

    fun buildZones(waveform: List<Float>, buckets: Int = 48): List<HeatStripZone> {
        val count = buckets.coerceIn(12, 96)
        if (waveform.isEmpty()) return List(count) { HeatStripZone.OPTIMAL }
        return List(count) { b ->
            val start = (b * waveform.size) / count
            val end = (((b + 1) * waveform.size) / count).coerceAtLeast(start + 1).coerceAtMost(waveform.size)
            val peak = waveform.subList(start, end).maxOf { abs(it).coerceIn(0f, 1f) }
            classifyAmplitude(peak)
        }
    }

    fun clipCount(zones: List<HeatStripZone>): Int = zones.count { it == HeatStripZone.CLIP_RISK }
}

// -----------------------------------------------------------------------------
// 5. Editorial Quote Card Themes & Config
// -----------------------------------------------------------------------------

enum class QuoteCardTheme(
    val label: String,
    val bgTopArgb: Int,
    val bgBottomArgb: Int,
    val textArgb: Int,
    val metaArgb: Int,
    val accentArgb: Int,
    val isLight: Boolean
) {
    AMBER_GLASS(
        label = "Amber",
        bgTopArgb = 0xFF17120B.toInt(),
        bgBottomArgb = 0xFF0A0806.toInt(),
        textArgb = 0xFFFFF8E8.toInt(),
        metaArgb = 0xFFD9C08C.toInt(),
        accentArgb = 0xFFF5A623.toInt(),
        isLight = false
    ),
    EDITORIAL_PAPER(
        label = "Paper",
        bgTopArgb = 0xFFF8F3E8.toInt(),
        bgBottomArgb = 0xFFEAE1CE.toInt(),
        textArgb = 0xFF1B1712.toInt(),
        metaArgb = 0xFF6B5D4A.toInt(),
        accentArgb = 0xFFB87400.toInt(),
        isLight = true
    ),
    OBSIDIAN_OLED(
        label = "Obsidian",
        bgTopArgb = 0xFF050507.toInt(),
        bgBottomArgb = 0xFF000000.toInt(),
        textArgb = 0xFFFFFFFF.toInt(),
        metaArgb = 0xFF9CA3AF.toInt(),
        accentArgb = 0xFFFFBE1A.toInt(),
        isLight = false
    ),
    SUNLIT_PEARL(
        label = "Pearl",
        bgTopArgb = 0xFFFFFFFF.toInt(),
        bgBottomArgb = 0xFFF7EEDB.toInt(),
        textArgb = 0xFF15110A.toInt(),
        metaArgb = 0xFF705E3E.toInt(),
        accentArgb = 0xFFD48806.toInt(),
        isLight = true
    )
}

enum class QuoteCardAspect(val label: String, val width: Int, val height: Int) {
    SQUARE_1_1("1:1 Square", 1080, 1080),
    STORY_9_16("9:16 Story", 1080, 1920)
}

// -----------------------------------------------------------------------------
// 6. Chromatic Instrument Tuner / Reference Tone Math
// -----------------------------------------------------------------------------

object ChromaticNoteMath {
    val NOTE_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun frequencyHz(semitoneIndex: Int, octave: Int, a4ReferenceHz: Float = 440f): Double {
        val safeSemi = semitoneIndex.coerceIn(0, 11)
        val safeOct = octave.coerceIn(1, 7)
        val safeA4 = a4ReferenceHz.coerceIn(432f, 446f).toDouble()
        val midi = (safeOct + 1) * 12 + safeSemi
        return safeA4 * 2.0.pow((midi - 69) / 12.0)
    }

    fun formatHz(hz: Double): String = String.format(Locale.US, "%.1f Hz", hz)
}

// -----------------------------------------------------------------------------
// 7. Quick Pin Bar Tools Codec
// -----------------------------------------------------------------------------

enum class PinnedToolKey(val label: String, val shortHint: String) {
    RECORD("Record", "Voice memo"),
    SOUNDSCAPE("Ambient", "Focus layer"),
    TUNER("Tone", "Pitch ref"),
    MIXER("Mixer", "Multi-track"),
    DUCK("Voiceover", "Auto-duck"),
    SAMPLE("Sample", "Test clip")
}

object PinnedToolsCodec {
    val DEFAULT_PINS = listOf(PinnedToolKey.RECORD, PinnedToolKey.SOUNDSCAPE, PinnedToolKey.TUNER)
    const val MAX_PINS = 3

    fun encode(pins: List<PinnedToolKey>): String =
        pins.distinct().take(MAX_PINS).joinToString(",") { it.name }

    fun decode(raw: String?): List<PinnedToolKey> {
        if (raw.isNullOrBlank()) return DEFAULT_PINS
        val parsed = raw.split(",")
            .mapNotNull { name -> PinnedToolKey.entries.firstOrNull { it.name == name.trim() } }
            .distinct()
            .take(MAX_PINS)
        return if (parsed.isEmpty()) DEFAULT_PINS else parsed
    }
}

// -----------------------------------------------------------------------------
// 8. Library Health Pill & Batch Rename Transforms
// -----------------------------------------------------------------------------

data class LibraryHealthSummary(
    val duplicateGroups: Int,
    val estimatedReclaimableBytes: Long,
    val missingMetadataCount: Int
) {
    val needsAttention: Boolean get() = duplicateGroups > 0 || missingMetadataCount > 0
}

object LibraryHealthBadgeMath {
    fun summarize(records: List<AudioEntity>): LibraryHealthSummary {
        if (records.isEmpty()) return LibraryHealthSummary(0, 0L, 0)
        val byKey = records.groupBy { "${it.title.trim().lowercase(Locale.US)}|${it.durationMs / 1000L}" }
        val dupGroups = byKey.values.filter { it.size > 1 }
        val reclaimBytes = dupGroups.sumOf { group ->
            group.sortedByDescending { it.fileSizeBytes }.drop(1).sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
        }
        val missingMeta = records.count {
            it.artist.isBlank() || it.artist.equals("Unknown Artist", ignoreCase = true)
        }
        return LibraryHealthSummary(
            duplicateGroups = dupGroups.size,
            estimatedReclaimableBytes = reclaimBytes,
            missingMetadataCount = missingMeta
        )
    }
}

object BatchRenameTransform {
    private val BRACKET_REGEX = Regex("""\s*[\[(][^\]\)]*[\])]""")

    fun stripBrackets(title: String): String =
        title.replace(BRACKET_REGEX, "").replace(Regex("""\s{2,}"""), " ").trim().ifBlank { title }

    fun applyPrefixNumber(indexZeroBased: Int, title: String, totalCount: Int): String {
        val digits = if (totalCount >= 100) 3 else 2
        val num = String.format(Locale.US, "%0${digits}d", indexZeroBased + 1)
        val clean = title.trim().replace(Regex("""^\d{2,3}\s*[-–.]\s*"""), "")
        return "$num - $clean"
    }
}
