package com.example.domain

import com.example.dsp.LoudnessNormalizer

enum class QuickMasterPreset(
    val label: String,
    val subtitle: String,
    val titleSuffix: String,
    val targetLufs: Double,
    val channelsOverride: Int? = null
) {
    CLEAN_PODCAST(
        label = "Clean Podcast",
        subtitle = "-16 LUFS mono speech & noise trim",
        titleSuffix = "Clean Podcast",
        targetLufs = LoudnessNormalizer.TARGET_LUFS_SPEECH,
        channelsOverride = 1
    ),
    PUNCHY_MUSIC(
        label = "Punchy Music",
        subtitle = "-14 LUFS loudness, bass & glue",
        titleSuffix = "Punchy Master",
        targetLufs = -14.0
    ),
    WARM_VOICE(
        label = "Warm Voice",
        subtitle = "-16 LUFS vocal presence & warmth",
        titleSuffix = "Warm Voice",
        targetLufs = -16.0
    ),
    RINGTONE_READY(
        label = "Ringtone Ready",
        subtitle = "-13 LUFS loud & phone-speaker crisp",
        titleSuffix = "Ringtone",
        targetLufs = -13.0
    );

    fun toEffects(fadeInMs: Long = 0L, fadeOutMs: Long = 0L): Effects = when (this) {
        CLEAN_PODCAST -> Effects(
            normalizeLoudness = true,
            noiseReduction = true,
            trimSilence = true,
            vocalEnhancer = true,
            compressDynamics = true,
            targetLufs = targetLufs,
            fadeInMs = fadeInMs,
            fadeOutMs = fadeOutMs
        )
        PUNCHY_MUSIC -> Effects(
            normalizeLoudness = true,
            bassBoostStrength = 350,
            compressDynamics = true,
            targetLufs = targetLufs,
            fadeInMs = fadeInMs,
            fadeOutMs = fadeOutMs
        )
        WARM_VOICE -> Effects(
            normalizeLoudness = true,
            bassBoostStrength = 180,
            vocalEnhancer = true,
            targetLufs = targetLufs,
            fadeInMs = fadeInMs,
            fadeOutMs = fadeOutMs
        )
        RINGTONE_READY -> Effects(
            normalizeLoudness = true,
            compressDynamics = true,
            targetLufs = targetLufs,
            fadeInMs = fadeInMs,
            fadeOutMs = fadeOutMs
        )
    }
}

object RingtoneClipMath {
    val ALLOWED_DURATIONS_SEC = listOf(15, 30, 45)
    const val DEFAULT_DURATION_SEC = 30
    const val MIN_CLIP_MS = 1000L
    const val FADE_IN_MS = 600L
    const val FADE_OUT_MS = 1200L

    /**
     * Clamps a ringtone clip start/end pair safely inside `[0, totalDurationMs]`.
     */
    fun clampRange(
        startMs: Long,
        durationSec: Int,
        totalDurationMs: Long
    ): Pair<Long, Long> {
        val safeTotal = totalDurationMs.coerceAtLeast(0L)
        if (safeTotal <= MIN_CLIP_MS) return 0L to safeTotal
        val targetLen = (durationSec.coerceIn(5, 60) * 1000L).coerceAtMost(safeTotal)
        val maxStart = (safeTotal - targetLen).coerceAtLeast(0L)
        val safeStart = startMs.coerceIn(0L, maxStart)
        return safeStart to (safeStart + targetLen)
    }

    fun formatMs(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
        val mins = totalSec / 60
        val secs = totalSec % 60
        return String.format(java.util.Locale.US, "%d:%02d", mins, secs)
    }
}
