package com.example.data

import android.content.Context
import com.example.domain.OutputFormat
import com.example.dsp.MixLane
import com.example.dsp.MixLaneRole
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class MultiTrackMixDraft(
    val id: String,
    val name: String,
    val updatedAtMs: Long,
    val masterGainDb: Float,
    val outputFormat: OutputFormat,
    val lanes: List<MixLane>
)

/**
 * Local JSON persistence for reusable Multi-Track Mixer project drafts.
 */
object MultiTrackMixDraftStore {

    private const val FILE_NAME = "mixer_drafts.json"

    fun listDrafts(context: Context): List<MultiTrackMixDraft> {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        return decode(file.readText())
    }

    fun saveDraft(context: Context, draft: MultiTrackMixDraft): List<MultiTrackMixDraft> {
        val current = listDrafts(context).filterNot { it.id == draft.id }.toMutableList()
        current.add(0, draft)
        val trimmed = current.take(20)
        writeAtomic(File(context.filesDir, FILE_NAME), encode(trimmed))
        return trimmed
    }

    fun deleteDraft(context: Context, draftId: String): List<MultiTrackMixDraft> {
        val next = listDrafts(context).filterNot { it.id == draftId }
        writeAtomic(File(context.filesDir, FILE_NAME), encode(next))
        return next
    }

    fun encode(drafts: List<MultiTrackMixDraft>): String = JSONArray().apply {
        drafts.forEach { d ->
            put(
                JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("updatedAtMs", d.updatedAtMs)
                    put("masterGainDb", d.masterGainDb.toDouble())
                    put("format", d.outputFormat.name)
                    put(
                        "lanes",
                        JSONArray().apply {
                            d.lanes.forEach { lane ->
                                put(
                                    JSONObject().apply {
                                        put("id", lane.id)
                                        put("title", lane.title)
                                        put("filePath", lane.filePath)
                                        put("durationMs", lane.durationMs)
                                        put("role", lane.role.name)
                                        put("volumeDb", lane.clampedVolumeDb.toDouble())
                                        put("pan", lane.clampedPan.toDouble())
                                        put("offsetMs", lane.clampedOffsetMs)
                                        put("loop", lane.loop)
                                        put("muted", lane.muted)
                                        put("solo", lane.solo)
                                        put("duck", lane.duckAgainstVoice)
                                    }
                                )
                            }
                        }
                    )
                }
            )
        }
    }.toString()

    fun decode(raw: String): List<MultiTrackMixDraft> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val fmt = OutputFormat.entries.firstOrNull { it.name == obj.optString("format") }
                        ?: OutputFormat.M4A
                    val laneArr = obj.optJSONArray("lanes") ?: JSONArray()
                    val lanes = buildList {
                        for (j in 0 until laneArr.length()) {
                            val l = laneArr.optJSONObject(j) ?: continue
                            val role = MixLaneRole.entries.firstOrNull { it.name == l.optString("role") }
                                ?: MixLaneRole.MUSIC
                            add(
                                MixLane(
                                    id = l.optString("id"),
                                    title = l.optString("title"),
                                    filePath = l.optString("filePath"),
                                    durationMs = l.optLong("durationMs", 0L),
                                    role = role,
                                    volumeDb = l.optDouble("volumeDb", 0.0).toFloat(),
                                    pan = l.optDouble("pan", 0.0).toFloat(),
                                    offsetMs = l.optLong("offsetMs", 0L),
                                    loop = l.optBoolean("loop", false),
                                    muted = l.optBoolean("muted", false),
                                    solo = l.optBoolean("solo", false),
                                    duckAgainstVoice = l.optBoolean("duck", false)
                                )
                            )
                        }
                    }
                    add(
                        MultiTrackMixDraft(
                            id = obj.optString("id"),
                            name = obj.optString("name").ifBlank { "Untitled Mix" },
                            updatedAtMs = obj.optLong("updatedAtMs", 0L),
                            masterGainDb = obj.optDouble("masterGainDb", 0.0).toFloat(),
                            outputFormat = fmt,
                            lanes = lanes
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeAtomic(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
    }
}
