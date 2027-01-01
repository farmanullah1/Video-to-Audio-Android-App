package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailAiSummaryTagsCard(record: AudioEntity) {
    val c = Studio.colors
    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(text = Studio.formatSectionLabel("AI SUMMARY & TAGS"), style = StudioType.sectionLabel, color = c.labelSecondary)
            }
            if (record.aiSummary.isNotBlank()) {
                Text(text = record.aiSummary, style = StudioType.footnote, color = c.label)
            }
            if (record.smartTagList.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    record.smartTagList.forEach { tag ->
                        Box(
                            modifier = Modifier
                                .clip(Studio.pill)
                                .background(c.accentSoft)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "#$tag",
                                style = StudioType.caption,
                                color = c.accent,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DetailExportShareCard(
    record: AudioEntity,
    onExportAudiogram: () -> Unit,
    onSetRingtone: () -> Unit,
    onShareZipBundle: () -> Unit,
    onStartWifiShare: () -> Unit,
    onExportToMusic: () -> Unit,
    onShare: () -> Unit,
    onExportPodcastRss: () -> Unit = {}
) {
    val c = Studio.colors
    GroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = Studio.formatSectionLabel("EXPORT & SHARING"), style = StudioType.sectionLabel, color = c.labelSecondary)

            ExportActionTile(
                icon = Icons.Default.Movie,
                title = "Export Audiogram Video (MP4)",
                subtitle = "Hardware H.264 video with artwork & live waveform",
                onClick = onExportAudiogram,
                modifier = Modifier.testTag("export_audiogram_button")
            )
            ExportActionTile(
                icon = Icons.Default.RingVolume,
                title = "Set as Ringtone / Alert",
                subtitle = "Register with Android RingtoneManager",
                onClick = onSetRingtone
            )
            ExportActionTile(
                icon = Icons.Default.Archive,
                title = "Export ZIP Bundle",
                subtitle = "Includes audio + lyrics + SRT transcript",
                onClick = onShareZipBundle
            )
            ExportActionTile(
                icon = Icons.Default.Wifi,
                title = "Wi-Fi Direct Transfer",
                subtitle = "Download from browser on local network",
                onClick = onStartWifiShare
            )
            ExportActionTile(
                icon = Icons.Default.MusicNote,
                title = "Save to Music Folder",
                subtitle = "Music/VideoToAudio/${record.artist.ifBlank { "General" }}/",
                onClick = onExportToMusic
            )
            ExportActionTile(
                icon = Icons.Default.RssFeed,
                title = "Export Podcast RSS Feed",
                subtitle = "RSS 2.0 + iTunes XML feed for podcast apps",
                onClick = onExportPodcastRss,
                modifier = Modifier.testTag("export_podcast_rss_button")
            )

            Spacer(modifier = Modifier.height(4.dp))

            PrimaryButton(
                text = "Share Audio File",
                icon = Icons.Default.Share,
                onClick = onShare
            )
        }
    }
}

@Composable
private fun ExportActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .glass(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(c.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = StudioType.subhead,
                fontWeight = FontWeight.SemiBold,
                color = c.label,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = StudioType.caption,
                color = c.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
