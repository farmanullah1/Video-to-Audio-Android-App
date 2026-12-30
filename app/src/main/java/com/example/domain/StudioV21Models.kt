package com.example.domain

import com.example.data.AudioEntity
import com.example.data.BookmarkEntity
import com.example.data.PlaylistWithTracks
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

/**
 * Curated one-tap conversion workflow bundles shown on Studio home.
 */
enum class StudioWorkflowRecipe(
    val id: String,
    val title: String,
    val subtitle: String,
    val format: OutputFormat,
    val preset: Preset,
    val namingTemplate: String
) {
    PODCAST_PREP(
        id = "podcast_prep",
        title = "Podcast Prep",
        subtitle = "M4A · -16 LUFS Clean",
        format = OutputFormat.M4A,
        preset = Preset.CLEAN_PODCAST,
        namingTemplate = "{{title}}_podcast"
    ),
    RINGTONE_CLIP(
        id = "ringtone_clip",
        title = "Ringtone Clip",
        subtitle = "M4A · Max 30s Cut",
        format = OutputFormat.M4A,
        preset = Preset.RINGTONE,
        namingTemplate = "{{title}}_ringtone"
    ),
    MUSIC_ARCHIVE(
        id = "music_archive",
        title = "Music Archive",
        subtitle = "WAV · Lossless PCM",
        format = OutputFormat.WAV,
        preset = Preset.LOSSLESS,
        namingTemplate = "{{artist}} - {{title}}"
    ),
    LECTURE_NOTES(
        id = "lecture_notes",
        title = "Lecture Notes",
        subtitle = "M4A · Clear Voice",
        format = OutputFormat.M4A,
        preset = Preset.VOICE,
        namingTemplate = "{{date}}_{{title}}"
    )
}

/**
 * Standard loudness mastering targets with live gain delta and headroom math.
 */
enum class MasteringLufsTarget(
    val shortLabel: String,
    val label: String,
    val targetLufs: Double,
    val summary: String
) {
    STREAMING_14(
        shortLabel = "-14 LUFS",
        label = "Streaming",
        targetLufs = -14.0,
        summary = "Spotify, YouTube & Apple Music target"
    ),
    PODCAST_16(
        shortLabel = "-16 LUFS",
        label = "Podcast",
        targetLufs = -16.0,
        summary = "Apple Podcasts & spoken-word standard"
    ),
    BROADCAST_23(
        shortLabel = "-23 LUFS",
        label = "Broadcast",
        targetLufs = -23.0,
        summary = "EBU R128 television & documentary spec"
    ),
    CLUB_9(
        shortLabel = "-9 LUFS",
        label = "Club",
        targetLufs = -9.0,
        summary = "High-energy loudness for DJ & promo cuts"
    )
}

enum class LoudnessHeadroomState(val label: String) {
    ON_TARGET("On Target"),
    NEEDS_BOOST("Needs Boost"),
    HOT_TRIM("Trim Down"),
    CLIP_RISK("Limiter Needed")
}

data class LoudnessMatchEstimate(
    val target: MasteringLufsTarget,
    val currentLufs: Double?,
    val deltaDb: Double?,
    val projectedPeakDbfs: Double?,
    val headroomFraction: Float,
    val state: LoudnessHeadroomState
) {
    val formattedDelta: String
        get() {
            val d = deltaDb ?: return "—"
            return if (abs(d) < 0.35) {
                "0.0 dB"
            } else {
                String.format(Locale.US, "%+.1f dB", d)
            }
        }
}

object LoudnessTargetEvaluator {
    fun evaluate(
        currentLufs: Double?,
        peakDbfs: Double?,
        target: MasteringLufsTarget
    ): LoudnessMatchEstimate {
        if (currentLufs == null || currentLufs.isNaN()) {
            return LoudnessMatchEstimate(
                target = target,
                currentLufs = null,
                deltaDb = null,
                projectedPeakDbfs = peakDbfs,
                headroomFraction = 0.5f,
                state = LoudnessHeadroomState.ON_TARGET
            )
        }
        val delta = (target.targetLufs - currentLufs).coerceIn(-24.0, 24.0)
        val projectedPeak = peakDbfs?.let { it + delta }
        val state = when {
            projectedPeak != null && projectedPeak > -0.3 -> LoudnessHeadroomState.CLIP_RISK
            abs(delta) <= 0.9 -> LoudnessHeadroomState.ON_TARGET
            delta > 0.9 -> LoudnessHeadroomState.NEEDS_BOOST
            else -> LoudnessHeadroomState.HOT_TRIM
        }
        // Maps -30..-0 LUFS cleanly onto 0..1 meter width
        val headroomFraction = ((currentLufs + 30.0) / 30.0).toFloat().coerceIn(0.05f, 1.0f)
        return LoudnessMatchEstimate(
            target = target,
            currentLufs = currentLufs,
            deltaDb = delta,
            projectedPeakDbfs = projectedPeak,
            headroomFraction = headroomFraction,
            state = state
        )
    }
}

/**
 * Color-coded waveform cue pin categories derived from existing track bookmark notes.
 */
enum class CuePinCategory(val label: String, val tintArgb: Long) {
    INTRO("Intro", 0xFF3B82F6),
    HOOK("Hook", 0xFF10B981),
    EDIT("Edit", 0xFFEF4444),
    QUOTE("Quote", 0xFF8B5CF6),
    DEFAULT("Cue", 0L)
}

data class WaveformCuePin(
    val bookmarkId: Long,
    val positionMs: Long,
    val fraction: Float,
    val label: String,
    val category: CuePinCategory
)

object WaveformCuePinClassifier {
    fun classifyCategory(note: String): CuePinCategory {
        val text = note.trim().lowercase(Locale.US)
        if (text.isEmpty()) return CuePinCategory.DEFAULT
        return when {
            listOf("intro", "start", "open", "begin", "chapter").any { it in text } -> CuePinCategory.INTRO
            listOf("hook", "chorus", "drop", "peak", "best", "highlight", "solo").any { it in text } -> CuePinCategory.HOOK
            listOf("cut", "edit", "fix", "noise", "clip", "trim", "remove", "um", "pause").any { it in text } -> CuePinCategory.EDIT
            listOf("quote", "key", "note", "takeaway", "summary", "idea", "point").any { it in text } -> CuePinCategory.QUOTE
            else -> CuePinCategory.DEFAULT
        }
    }

    fun buildPins(bookmarks: List<BookmarkEntity>, durationMs: Long): List<WaveformCuePin> {
        if (durationMs <= 0L || bookmarks.isEmpty()) return emptyList()
        return bookmarks
            .sortedBy { it.positionMs }
            .map { bm ->
                val safeLabel = bm.label.trim().ifBlank { "Cue" }
                WaveformCuePin(
                    bookmarkId = bm.id,
                    positionMs = bm.positionMs.coerceIn(0L, durationMs),
                    fraction = (bm.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                    label = safeLabel,
                    category = classifyCategory(safeLabel)
                )
            }
    }

    fun findPreviousCue(
        bookmarks: List<BookmarkEntity>,
        currentPositionMs: Long,
        graceWindowMs: Long = 1200L
    ): BookmarkEntity? {
        val threshold = (currentPositionMs - graceWindowMs).coerceAtLeast(0L)
        return bookmarks
            .filter { it.positionMs < threshold }
            .maxByOrNull { it.positionMs }
    }

    fun findNextCue(
        bookmarks: List<BookmarkEntity>,
        currentPositionMs: Long,
        graceWindowMs: Long = 350L
    ): BookmarkEntity? {
        val threshold = currentPositionMs + graceWindowMs
        return bookmarks
            .filter { it.positionMs > threshold }
            .minByOrNull { it.positionMs }
    }
}

/**
 * Unified command palette entries for global Spotlight search.
 */
enum class SpotlightCategory(val label: String) {
    ACTION("Tool"),
    TRACK("Track"),
    PLAYLIST("Playlist")
}

sealed interface SpotlightEntry {
    val id: String
    val title: String
    val subtitle: String
    val category: SpotlightCategory
    val searchKeywords: String

    data class Action(
        override val id: String,
        override val title: String,
        override val subtitle: String,
        override val searchKeywords: String = "",
        val actionKey: String
    ) : SpotlightEntry {
        override val category: SpotlightCategory = SpotlightCategory.ACTION
    }

    data class Track(
        val record: AudioEntity
    ) : SpotlightEntry {
        override val id: String = "track_${record.id}"
        override val title: String = record.title
        override val subtitle: String = buildString {
            append(record.artist)
            append(" · ")
            append(record.format.uppercase(Locale.US))
        }
        override val category: SpotlightCategory = SpotlightCategory.TRACK
        override val searchKeywords: String = "${record.album} ${record.genre} ${record.smartTags} ${record.collectionName}"
    }

    data class Playlist(
        val playlistWithTracks: PlaylistWithTracks
    ) : SpotlightEntry {
        override val id: String = "playlist_${playlistWithTracks.playlist.id}"
        override val title: String = playlistWithTracks.playlist.name
        override val subtitle: String = "${playlistWithTracks.tracks.size} track${if (playlistWithTracks.tracks.size == 1) "" else "s"}"
        override val category: SpotlightCategory = SpotlightCategory.PLAYLIST
        override val searchKeywords: String = playlistWithTracks.playlist.description
    }
}

object SpotlightIndex {
    const val ACTION_RECORD_VOICE = "record_voice"
    const val ACTION_VOICEOVER_DUCK = "voiceover_duck"
    const val ACTION_MULTI_TRACK_MIXER = "multi_track_mixer"
    const val ACTION_SAMPLE_CLIP = "sample_clip"
    const val ACTION_OPEN_OPTIONS = "open_options"
    const val ACTION_OPEN_EQUALIZER = "open_equalizer"
    const val ACTION_TOGGLE_SIMPLE_MODE = "toggle_simple_mode"
    const val ACTION_TOGGLE_LIBRARY_VIEW = "toggle_library_view"
    const val ACTION_OPEN_LIBRARY = "open_library"
    const val ACTION_OPEN_SETTINGS = "open_settings"
    const val ACTION_OPEN_SOUNDSCAPE = "open_soundscape"
    const val ACTION_OPEN_TONE_TUNER = "open_tone_tuner"
    const val ACTION_OPEN_CROSSFADE_DECK = "open_crossfade_deck"

    fun defaultActions(simpleMode: Boolean, isGridView: Boolean): List<SpotlightEntry.Action> = listOf(
        SpotlightEntry.Action(
            id = "act_record",
            title = "Record Voice Memo",
            subtitle = "Capture live microphone audio",
            searchKeywords = "mic audio record memo",
            actionKey = ACTION_RECORD_VOICE
        ),
        SpotlightEntry.Action(
            id = "act_duck",
            title = "Voiceover Auto-Duck",
            subtitle = "Blend narration over background music",
            searchKeywords = "duck voiceover mix bed",
            actionKey = ACTION_VOICEOVER_DUCK
        ),
        SpotlightEntry.Action(
            id = "act_mixer",
            title = "Multi-Track Mixer",
            subtitle = "Layer and balance multiple tracks",
            searchKeywords = "mixer stem layers blend",
            actionKey = ACTION_MULTI_TRACK_MIXER
        ),
        SpotlightEntry.Action(
            id = "act_sample",
            title = "Generate Sample Clip",
            subtitle = "Create a local test video clip",
            searchKeywords = "demo test sample video",
            actionKey = ACTION_SAMPLE_CLIP
        ),
        SpotlightEntry.Action(
            id = "act_eq",
            title = "Open Equalizer & DSP",
            subtitle = "5-band EQ curve & compressor",
            searchKeywords = "eq equalizer bass treble fx",
            actionKey = ACTION_OPEN_EQUALIZER
        ),
        SpotlightEntry.Action(
            id = "act_options",
            title = "Conversion Options",
            subtitle = "Format, bitrate, sample rate & preset",
            searchKeywords = "convert format bitrate preset options",
            actionKey = ACTION_OPEN_OPTIONS
        ),
        SpotlightEntry.Action(
            id = "act_simple",
            title = if (simpleMode) "Turn Off Simple Mode" else "Turn On Simple Mode",
            subtitle = "Show or hide secondary telemetry readouts",
            searchKeywords = "simple minimal clean mode",
            actionKey = ACTION_TOGGLE_SIMPLE_MODE
        ),
        SpotlightEntry.Action(
            id = "act_view",
            title = if (isGridView) "Switch Library to List View" else "Switch Library to Grid View",
            subtitle = "Toggle album cover grid layout",
            searchKeywords = "grid list cover view library",
            actionKey = ACTION_TOGGLE_LIBRARY_VIEW
        ),
        SpotlightEntry.Action(
            id = "act_library",
            title = "Go to Library",
            subtitle = "Browse saved tracks & playlists",
            searchKeywords = "library tracks saved",
            actionKey = ACTION_OPEN_LIBRARY
        ),
        SpotlightEntry.Action(
            id = "act_settings",
            title = "Open Settings",
            subtitle = "Theme, haptics, backups & cloud sync",
            searchKeywords = "settings preferences theme haptics",
            actionKey = ACTION_OPEN_SETTINGS
        ),
        SpotlightEntry.Action(
            id = "act_soundscape",
            title = "Ambient Soundscapes",
            subtitle = "Layer rain, vinyl crackle, brown noise or fan",
            searchKeywords = "ambient rain vinyl brown noise fan focus sleep",
            actionKey = ACTION_OPEN_SOUNDSCAPE
        ),
        SpotlightEntry.Action(
            id = "act_tuner",
            title = "Pitch & Reference Tone",
            subtitle = "Chromatic sine generator (A4 432–446 Hz)",
            searchKeywords = "tuner pitch tone reference sine instrument a4",
            actionKey = ACTION_OPEN_TONE_TUNER
        ),
        SpotlightEntry.Action(
            id = "act_crossfade",
            title = "Live A/B Crossfader Deck",
            subtitle = "Compare transitions with dual level meters",
            searchKeywords = "crossfade ab dj deck dual meter transition",
            actionKey = ACTION_OPEN_CROSSFADE_DECK
        )
    )

    fun filterEntries(
        query: String,
        actions: List<SpotlightEntry.Action>,
        records: List<AudioEntity>,
        playlists: List<PlaylistWithTracks>,
        maxTracks: Int = 10,
        maxPlaylists: Int = 5
    ): List<SpotlightEntry> {
        val q = query.trim().lowercase(Locale.US)
        val matchedActions = if (q.isEmpty()) actions.take(6) else actions.filter {
            it.title.lowercase(Locale.US).contains(q) ||
                it.subtitle.lowercase(Locale.US).contains(q) ||
                it.searchKeywords.lowercase(Locale.US).contains(q)
        }
        val matchedTracks = (if (q.isEmpty()) records.take(4) else records.filter {
            it.title.lowercase(Locale.US).contains(q) ||
                it.artist.lowercase(Locale.US).contains(q) ||
                it.album.lowercase(Locale.US).contains(q) ||
                it.format.lowercase(Locale.US).contains(q) ||
                it.smartTags.lowercase(Locale.US).contains(q) ||
                it.collectionName.lowercase(Locale.US).contains(q)
        }.take(maxTracks)).map { SpotlightEntry.Track(it) }
        val matchedPlaylists = (if (q.isEmpty()) playlists.take(2) else playlists.filter {
            it.playlist.name.lowercase(Locale.US).contains(q) ||
                it.playlist.description.lowercase(Locale.US).contains(q)
        }.take(maxPlaylists)).map { SpotlightEntry.Playlist(it) }

        return matchedActions + matchedTracks + matchedPlaylists
    }
}

/**
 * Deterministic lightweight waveform preview generator for queued media cards.
 */
object QueueWaveformMath {
    fun derivePreviewBars(key: String, durationMs: Long?, count: Int = 28): List<Float> {
        val safeCount = count.coerceIn(8, 64)
        var seed = key.hashCode().toLong() xor ((durationMs ?: 0L) * 31L)
        if (seed == 0L) seed = 42L
        return List(safeCount) { index ->
            val phase = (seed.and(0xFFFF).toDouble() / 100.0) + index * 0.57
            val env = sin(index.toDouble() / safeCount.toDouble() * Math.PI).coerceAtLeast(0.18)
            val ripple = abs(sin(phase)) * 0.58 + abs(sin(phase * 1.9 + 0.7)) * 0.34
            ((ripple * env) + 0.16).toFloat().coerceIn(0.14f, 0.96f)
        }
    }
}
