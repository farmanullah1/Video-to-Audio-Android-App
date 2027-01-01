package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AudioEntity
import com.example.domain.CreatorInsightsAggregator
import com.example.domain.ExportHistoryEntry
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.SecondaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.rememberStudioHaptics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Compact listening, extraction, and storage-savings insights card derived from the user's library.
 */
@Composable
internal fun CreatorInsightsCard(
    records: List<AudioEntity>,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val summary = remember(records) { CreatorInsightsAggregator.compute(records) }
    val maxDayCount = remember(summary.dailyActivityCounts) {
        summary.dailyActivityCounts.maxOrNull()?.coerceAtLeast(1) ?: 1
    }

    GroupedCard(modifier = modifier.testTag("creator_insights_card")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.BarChart,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = Studio.formatSectionLabel("CREATOR INSIGHTS"),
                    style = Studio.type.sectionLabel,
                    color = c.labelSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InsightStatTile(
                    label = "MINUTES",
                    value = summary.totalMinutes.toString(),
                    modifier = Modifier.weight(1f)
                )
                InsightStatTile(
                    label = "EST. SAVED",
                    value = CreatorInsightsAggregator.formatBytesCompact(summary.estimatedBytesSaved),
                    modifier = Modifier.weight(1f)
                )
                InsightStatTile(
                    label = "TOP FORMAT",
                    value = summary.topFormat,
                    modifier = Modifier.weight(1f)
                )
            }

            if (summary.formatShares.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = Studio.formatSectionLabel("FORMAT MIX"),
                        style = Studio.type.sectionLabel,
                        fontSize = 10.sp,
                        color = c.labelTertiary
                    )
                    summary.formatShares.forEach { share ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = share.format,
                                style = StudioType.mono,
                                fontSize = 10.sp,
                                color = c.labelSecondary,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(Studio.pill)
                                    .background(c.separator.copy(alpha = 0.45f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(share.fraction.coerceIn(0.06f, 1f))
                                        .height(7.dp)
                                        .clip(Studio.pill)
                                        .background(c.accent)
                                )
                            }
                            Text(
                                text = "${share.count}",
                                style = StudioType.mono,
                                fontSize = 10.sp,
                                color = c.label
                            )
                        }
                    }
                }
            }

            // 7-day activity mini bar sparkline
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = Studio.formatSectionLabel("LAST 7 DAYS"),
                    style = Studio.type.sectionLabel,
                    fontSize = 10.sp,
                    color = c.labelTertiary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    summary.dailyActivityCounts.forEachIndexed { idx, count ->
                        val frac = if (count == 0) 0.12f else (count.toFloat() / maxDayCount.toFloat()).coerceIn(0.18f, 1f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height((36f * frac).dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (count > 0) c.accent.copy(alpha = if (idx == 6) 1f else 0.65f) else c.separator.copy(alpha = 0.45f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(c.surfaceHighlight.copy(alpha = 0.62f))
            .border(0.65.dp, c.glassStroke, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = StudioType.mono,
            fontSize = 9.sp,
            color = c.labelTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = StudioType.subhead,
            fontWeight = FontWeight.Bold,
            color = c.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Chronological ring-buffer history of recent exports with one-tap re-share and clear action.
 */
@Composable
internal fun ExportHistoryCard(
    entries: List<ExportHistoryEntry>,
    onReShare: (ExportHistoryEntry) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptics = rememberStudioHaptics()
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    GroupedCard(modifier = modifier.testTag("export_history_card")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = Studio.formatSectionLabel("RECENT EXPORT HISTORY"),
                        style = Studio.type.sectionLabel,
                        color = c.labelSecondary
                    )
                }
                Text(
                    text = "${entries.size}",
                    style = StudioType.mono,
                    fontSize = 11.sp,
                    color = c.labelTertiary
                )
            }

            if (entries.isEmpty()) {
                Text(
                    text = "Exports, audiograms, bundles, and backups will appear here for quick re-sharing.",
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            } else {
                entries.take(8).forEachIndexed { idx, entry ->
                    if (idx > 0) Hairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_history_item_${entry.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.accentSoft)
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = entry.formatLabel.uppercase(Locale.US),
                                style = StudioType.mono,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.accent
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.title,
                                style = StudioType.subhead,
                                color = c.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${entry.kind.label} · ${CreatorInsightsAggregator.formatBytesCompact(entry.fileSizeBytes)} · ${dateFmt.format(Date(entry.timestampMs))}",
                                style = StudioType.caption,
                                color = c.labelSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onReShare(entry)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("export_history_share_${entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Re-share ${entry.title}",
                                tint = c.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                SecondaryButton(
                    text = "Clear History",
                    onClick = {
                        haptics.tick()
                        onClearHistory()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("export_history_clear_btn")
                )
            }
        }
    }
}
