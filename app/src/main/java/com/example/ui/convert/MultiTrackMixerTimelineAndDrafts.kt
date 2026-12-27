package com.example.ui.convert

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioRepository
import com.example.data.MultiTrackMixDraft
import com.example.dsp.MixLane
import com.example.dsp.MixLaneRole
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun MixerTimelineOverviewCard(
    lanes: List<MixLane>,
    totalEstMs: Long,
    waveformsByPath: Map<String, List<Float>> = emptyMap(),
    modifier: Modifier = Modifier
) {
    if (lanes.isEmpty() || totalEstMs <= 0L) return
    val c = Studio.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.surfaceHighlight)
            .border(0.75.dp, c.glassStroke, RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("mixer_timeline_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Time ruler
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("0:00", style = StudioType.mono, fontSize = 10.sp, color = c.labelTertiary)
            Text(
                AudioRepository.formatDuration(totalEstMs / 2L),
                style = StudioType.mono,
                fontSize = 10.sp,
                color = c.labelTertiary
            )
            Text(
                AudioRepository.formatDuration(totalEstMs),
                style = StudioType.mono,
                fontSize = 10.sp,
                color = c.labelSecondary
            )
        }

        // Proportional timeline lane tracks with subtle waveform bars
        lanes.forEachIndexed { idx, lane ->
            val startFrac = (lane.clampedOffsetMs.toFloat() / totalEstMs).coerceIn(0f, 0.92f)
            val widthFrac = if (lane.loop) {
                (1f - startFrac)
            } else {
                (lane.durationMs.toFloat() / totalEstMs).coerceIn(0.08f, 1f - startFrac)
            }
            val laneTint = when {
                lane.muted -> c.labelTertiary.copy(alpha = 0.45f)
                lane.role == MixLaneRole.VOICE -> c.accent
                lane.role == MixLaneRole.MUSIC -> c.thirdParty
                else -> c.warning
            }
            val seed = lane.id.hashCode() + idx * 31

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${idx + 1}. ${lane.role.label} · ${lane.title}",
                        style = StudioType.caption,
                        fontSize = 10.sp,
                        color = if (lane.muted) c.labelTertiary else c.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = buildString {
                            if (lane.clampedOffsetMs > 0L) append("+${(lane.clampedOffsetMs / 1000f).roundToInt()}s ")
                            if (lane.loop) append("LOOP")
                        }.trim(),
                        style = StudioType.mono,
                        fontSize = 9.sp,
                        color = c.labelTertiary
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.background.copy(alpha = 0.55f)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (startFrac > 0.01f) {
                        Box(modifier = Modifier.weight(startFrac))
                    }
                    Box(
                        modifier = Modifier
                            .weight(widthFrac.coerceAtLeast(0.06f))
                            .height(20.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(laneTint.copy(alpha = 0.24f))
                            .border(0.75.dp, laneTint.copy(alpha = 0.65f), RoundedCornerShape(5.dp))
                    ) {
                        val realWave = waveformsByPath[lane.filePath].orEmpty()
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp, vertical = 3.dp)
                        ) {
                            val barCount = (size.width / 5f).toInt().coerceIn(4, 48)
                            val midY = size.height / 2f
                            for (b in 0 until barCount) {
                                val x = (b + 0.5f) / barCount * size.width
                                val wave = if (realWave.isNotEmpty()) {
                                    val wIdx = ((b.toFloat() / barCount) * realWave.size).toInt().coerceIn(0, realWave.lastIndex)
                                    realWave[wIdx].coerceIn(0.12f, 1.0f)
                                } else {
                                    0.25f + 0.7f * abs(sin((b * 0.65f) + seed * 0.03f)).toFloat()
                                }
                                val halfH = (midY * wave).coerceAtLeast(1.5f)
                                drawLine(
                                    color = laneTint.copy(alpha = 0.85f),
                                    start = Offset(x, midY - halfH),
                                    end = Offset(x, midY + halfH),
                                    strokeWidth = 2f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        if (lane.loop) {
                            Icon(
                                imageVector = Icons.Default.Loop,
                                contentDescription = "Looped lane",
                                tint = laneTint,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 4.dp)
                                    .size(12.dp)
                            )
                        }
                    }
                    val rem = (1f - startFrac - widthFrac).coerceAtLeast(0f)
                    if (rem > 0.01f) {
                        Box(modifier = Modifier.weight(rem))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MixerDraftsBar(
    drafts: List<MultiTrackMixDraft>,
    canSave: Boolean,
    onSaveDraft: () -> Unit,
    onLoadDraft: (MultiTrackMixDraft) -> Unit,
    onDeleteDraft: (MultiTrackMixDraft) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "MIXER DRAFTS (${drafts.size})",
            style = StudioType.sectionLabel,
            color = c.labelSecondary
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "save_draft") {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(if (canSave) c.accentSoft else c.surfaceHighlight)
                        .border(0.75.dp, if (canSave) c.accent.copy(alpha = 0.4f) else c.separator, Studio.pill)
                        .clickable(enabled = canSave, onClick = onSaveDraft)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("mixer_save_draft_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BookmarkAdd,
                        contentDescription = "Save mixer draft",
                        tint = if (canSave) c.accent else c.labelTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Save Draft",
                        style = StudioType.caption,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canSave) c.accent else c.labelTertiary
                    )
                }
            }
            items(drafts, key = { it.id }) { draft ->
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(Studio.pill)
                        .background(c.surfaceElevated)
                        .border(0.75.dp, c.glassStroke, Studio.pill)
                        .clickable { onLoadDraft(draft) }
                        .padding(start = 14.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${draft.name} (${draft.lanes.size})",
                        style = StudioType.caption,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = { onDeleteDraft(draft) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mixer_delete_draft_${draft.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Delete draft ${draft.name}",
                            tint = c.labelTertiary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
