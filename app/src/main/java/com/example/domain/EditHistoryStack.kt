package com.example.domain

import com.example.dsp.GainEnvelopeConfig

/**
 * Immutable non-destructive snapshot of a track's editable state inside Audio Detail.
 */
data class EditSnapshot(
    val actionLabel: String,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val envelope: GainEnvelopeConfig = GainEnvelopeConfig(),
    val chapterMarkersMs: List<Long> = emptyList(),
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val genre: String = "",
    val collection: String = "",
    val transcriptText: String = "",
    val lyricsText: String = ""
)

/**
 * Bounded, pure-Kotlin Undo/Redo history stack supporting up to [maxSize] non-destructive edit steps.
 */
class EditHistoryStack(private val maxSize: Int = MAX_HISTORY_SIZE) {

    private val undoList = ArrayDeque<EditSnapshot>()
    private val redoList = ArrayDeque<EditSnapshot>()
    var current: EditSnapshot? = null
        private set

    val canUndo: Boolean get() = undoList.isNotEmpty()
    val canRedo: Boolean get() = redoList.isNotEmpty()
    val undoLabel: String? get() = undoList.lastOrNull()?.actionLabel
    val redoLabel: String? get() = redoList.lastOrNull()?.actionLabel
    val undoCount: Int get() = undoList.size
    val redoCount: Int get() = redoList.size

    fun reset(initial: EditSnapshot) {
        undoList.clear()
        redoList.clear()
        current = initial
    }

    fun push(next: EditSnapshot) {
        val prev = current
        if (prev == null) {
            current = next
            return
        }
        if (prev.copy(actionLabel = "") == next.copy(actionLabel = "")) return
        undoList.addLast(prev.copy(actionLabel = next.actionLabel))
        while (undoList.size > maxSize.coerceAtLeast(1)) {
            undoList.removeFirst()
        }
        redoList.clear()
        current = next
    }

    fun undo(): EditSnapshot? {
        val prev = undoList.removeLastOrNull() ?: return null
        current?.let { redoList.addLast(it.copy(actionLabel = prev.actionLabel)) }
        current = prev
        return prev
    }

    fun redo(): EditSnapshot? {
        val next = redoList.removeLastOrNull() ?: return null
        current?.let { undoList.addLast(it.copy(actionLabel = next.actionLabel)) }
        current = next
        return next
    }

    companion object {
        const val MAX_HISTORY_SIZE = 30
    }
}
