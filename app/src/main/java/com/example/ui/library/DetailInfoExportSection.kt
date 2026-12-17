package com.example.ui.library

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.CoverArtStyle
import com.example.data.AudioEntity
import com.example.domain.OutputFormat
import com.example.dsp.AudioEqualizerHelper
import com.example.engine.CapabilityProber
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioSwitch
import com.example.ui.components.TextAction
import com.example.ui.components.studioTextFieldColors
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailInfoExportSection(
    record: AudioEntity,
    isBusy: Boolean,
    hasActiveFx: Boolean,
    playbackSpeed: Float,
    playbackPitch: Float,
    masteringCompress: Boolean,
    masteringVocalRemover: Boolean,
    onMasteringCompressChange: (Boolean) -> Unit,
    onMasteringVocalRemoverChange: (Boolean) -> Unit,
    onUpdateCoverArt: (Uri?) -> Unit,
    aiCoverBusyTrackId: Long? = null,
    aiCoverErrorMessage: String? = null,
    onGenerateAiCoverArt: (style: CoverArtStyle, customPrompt: String, useProModel: Boolean, remixExisting: Boolean) -> Unit = { _, _, _, _ -> },
    onCancelAiCoverJob: () -> Unit = {},
    onUpdateMetadata: (title: String, artist: String, album: String, genre: String, collectionName: String) -> Unit,
    onExportAudiogram: () -> Unit,
    onSetRingtone: () -> Unit,
    onTranscodeFormat: (OutputFormat) -> Unit,
    onBakePlaybackEffects: () -> Unit,
    onShareZipBundle: () -> Unit,
    onStartWifiShare: () -> Unit,
    onExportToMusic: () -> Unit,
    onShare: () -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    var title by remember(record.id, record.title) { mutableStateOf(record.title) }
    var artist by remember(record.id, record.artist) { mutableStateOf(record.artist) }
    var album by remember(record.id, record.album) { mutableStateOf(record.album) }
    var genre by remember(record.id, record.genre) { mutableStateOf(record.genre) }
    var collectionName by remember(record.id, record.collectionName) { mutableStateOf(record.collectionName) }
    var selectedCoverStyle by remember(record.id) { mutableStateOf(CoverArtStyle.STUDIO_VINYL) }
    var customCoverPrompt by remember(record.id) { mutableStateOf("") }
    var useProCoverModel by remember(record.id) { mutableStateOf(true) }
    val isCoverGenBusyForTrack = aiCoverBusyTrackId == record.id
    val isAnyCoverGenBusy = aiCoverBusyTrackId != null

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                onUpdateCoverArt(uri)
            }
        }
    )

    val fieldColors = studioTextFieldColors()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        GroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "COVER ARTWORK", style = StudioType.sectionLabel, color = c.labelSecondary)
                    if (!record.albumArtUri.isNullOrBlank()) {
                        TextAction(text = "Reset", onClick = { onUpdateCoverArt(null) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AlbumCoverArt(
                        albumArtUri = record.albumArtUri,
                        title = record.title,
                        size = 76.dp,
                        cornerRadius = 16.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (record.albumArtUri.isNullOrBlank()) "Using Studio Default Cover" else "Custom or Video Cover Active",
                            style = StudioType.subhead,
                            color = c.label
                        )
                        SecondaryButton(
                            text = "Choose Cover Photo",
                            icon = Icons.Default.Image,
                            onClick = {
                                try {
                                    coverPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                } catch (_: Throwable) {
                                    onShowMessage("Unable to open photo picker")
                                }
                            },
                            modifier = Modifier.testTag("choose_cover_photo_button")
                        )
                    }
                }

                Hairline()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "NANO BANANA COVER STUDIO",
                            style = StudioType.sectionLabel,
                            color = c.labelSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.accentSoft)
                            .border(0.75.dp, c.accent.copy(alpha = 0.3f), Studio.pill)
                            .clickable(enabled = !isAnyCoverGenBusy) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                useProCoverModel = !useProCoverModel
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("ai_cover_model_toggle"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (useProCoverModel) "Pro · Gemini 3" else "Fast · 2.1",
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = c.accent
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CoverArtStyle.entries.forEach { style ->
                        val active = style == selectedCoverStyle
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(Studio.pill)
                                .background(if (active) c.accent else c.surfaceElevated)
                                .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                .clickable(enabled = !isAnyCoverGenBusy) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedCoverStyle = style
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("ai_cover_style_${style.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = style.label,
                                style = StudioType.caption,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) androidx.compose.ui.graphics.Color.White else c.label,
                                maxLines = 1
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customCoverPrompt,
                    onValueChange = { customCoverPrompt = it },
                    label = { Text("Custom Artwork Direction (Optional)") },
                    placeholder = { Text("e.g. Rainy neon Tokyo skyline, golden studio vinyl") },
                    singleLine = true,
                    enabled = !isAnyCoverGenBusy,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_cover_prompt_input")
                )

                if (isCoverGenBusyForTrack) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioProgress(fraction = null)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (useProCoverModel) {
                                    "Creating artwork with Nano Banana Pro (30–60s)..."
                                } else {
                                    "Creating artwork with Nano Banana 2.1 (15–45s)..."
                                },
                                style = StudioType.caption,
                                color = c.accent,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            TextAction(
                                text = "Cancel",
                                danger = true,
                                onClick = onCancelAiCoverJob,
                                modifier = Modifier.testTag("cancel_ai_cover_button")
                            )
                        }
                    }
                }

                if (!aiCoverErrorMessage.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.danger.copy(alpha = 0.1f))
                            .border(0.75.dp, c.danger.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                            .testTag("ai_cover_error_banner")
                    ) {
                        Text(
                            text = aiCoverErrorMessage,
                            style = StudioType.footnote,
                            color = c.danger
                        )
                    }
                }

                PrimaryButton(
                    text = if (isCoverGenBusyForTrack) "Generating Artwork..." else "Generate Cover Art",
                    icon = Icons.Default.AutoAwesome,
                    enabled = !isBusy && !isAnyCoverGenBusy,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onGenerateAiCoverArt(selectedCoverStyle, customCoverPrompt, useProCoverModel, false)
                    },
                    modifier = Modifier.testTag("generate_ai_cover_button")
                )

                if (!record.albumArtUri.isNullOrBlank()) {
                    SecondaryButton(
                        text = "Remix Current Cover with AI",
                        icon = Icons.Default.AutoFixHigh,
                        enabled = !isBusy && !isAnyCoverGenBusy,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onGenerateAiCoverArt(selectedCoverStyle, customCoverPrompt, useProCoverModel, true)
                        },
                        modifier = Modifier.testTag("remix_ai_cover_button")
                    )
                }
            }
        }

        GroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "TAG EDITOR", style = StudioType.sectionLabel, color = c.labelSecondary)
                    TextAction(
                        text = "Save Tags",
                        onClick = { onUpdateMetadata(title, artist, album, genre, collectionName) },
                        modifier = Modifier.testTag("save_tags_button")
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tag_title_input")
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Artist") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tag_artist_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = album,
                        onValueChange = { album = it },
                        label = { Text("Album") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { genre = it },
                        label = { Text("Genre") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = collectionName,
                    onValueChange = { collectionName = it },
                    label = { Text("Collection / Folder") },
                    placeholder = { Text("Optional group (e.g. Podcasts)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("collection_tag_input")
                )
            }
        }

        GroupedCard {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(imageVector = Icons.Default.Transform, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text(text = "TRANSCODE & FX RENDER", style = StudioType.sectionLabel, color = c.labelSecondary)
                }
                Text(
                    text = "Current: ${record.format.uppercase()}. Create a re-encoded copy or bake live FX:",
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
                val caps = remember { CapabilityProber.probe() }
                val transcodeTargets = remember(caps) {
                    buildList {
                        add(OutputFormat.M4A)
                        add(OutputFormat.WAV)
                        if (caps.hasMp3) add(OutputFormat.MP3)
                        if (caps.hasFlac) add(OutputFormat.FLAC)
                        if (caps.hasOpus && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            add(OutputFormat.OGG)
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    transcodeTargets
                        .filter { !it.ext.equals(record.format, ignoreCase = true) }
                        .forEach { targetFmt ->
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(c.surfaceElevated)
                                    .border(0.75.dp, c.separator, Studio.pill)
                                    .clickable(enabled = !isBusy) { onTranscodeFormat(targetFmt) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Convert to ${targetFmt.name}",
                                    style = StudioType.caption,
                                    color = if (isBusy) c.labelTertiary else c.accent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                }

                Hairline()

                Text(text = "MASTERING DSP", style = StudioType.sectionLabel, color = c.labelSecondary)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMasteringCompressChange(!masteringCompress)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(text = "Dynamic Range Compressor", style = StudioType.subhead, color = c.label)
                        Text(
                            text = if (AudioEqualizerHelper.supportsRealtimeDynamics) {
                                "Live soft-knee leveling during playback & offline when baking FX"
                            } else {
                                "Soft-knee leveling applied offline when rendering FX copy"
                            },
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                    StudioSwitch(
                        checked = masteringCompress,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMasteringCompressChange(it)
                        },
                        modifier = Modifier.testTag("detail_compressor_switch")
                    )
                }

                val supportsStereoVocalRemover = record.channels >= 2
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = supportsStereoVocalRemover) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMasteringVocalRemoverChange(!masteringVocalRemover)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Stereo Vocal Remover (Karaoke)",
                            style = StudioType.subhead,
                            color = if (supportsStereoVocalRemover) c.label else c.labelTertiary
                        )
                        Text(
                            text = if (supportsStereoVocalRemover) {
                                "Attenuates centered vocals offline when rendering FX copy"
                            } else {
                                "Requires stereo audio (disabled for mono tracks)"
                            },
                            style = StudioType.caption,
                            color = c.labelSecondary
                        )
                    }
                    StudioSwitch(
                        checked = supportsStereoVocalRemover && masteringVocalRemover,
                        enabled = supportsStereoVocalRemover,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMasteringVocalRemoverChange(it)
                        },
                        modifier = Modifier.testTag("detail_vocal_remover_switch")
                    )
                }

                SecondaryButton(
                    text = if (isBusy) "Rendering FX Copy..." else "Render with Mastering & FX",
                    icon = Icons.Default.AutoFixHigh,
                    enabled = !isBusy && hasActiveFx,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onBakePlaybackEffects()
                    },
                    modifier = Modifier.testTag("bake_fx_button")
                )
                Text(
                    text = if (hasActiveFx) {
                        "Active FX ready to bake: Speed ${playbackSpeed}x • Pitch ${playbackPitch}x" +
                            (if (masteringCompress) " • Compressor" else "") +
                            (if (supportsStereoVocalRemover && masteringVocalRemover) " • Vocal Remover" else "")
                    } else {
                        "Adjust Speed, Pitch, Equalizer, or toggle Mastering DSP above to render an FX copy."
                    },
                    style = StudioType.caption,
                    color = c.labelSecondary
                )
            }
        }

        if (record.aiSummary.isNotBlank() || record.smartTagList.isNotEmpty()) {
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
                        Text(text = "AI SUMMARY & TAGS", style = StudioType.sectionLabel, color = c.labelSecondary)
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

        GroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(text = "EXPORT & SHARING", style = StudioType.sectionLabel, color = c.labelSecondary)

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

                Spacer(modifier = Modifier.height(4.dp))

                PrimaryButton(
                    text = "Share Audio File",
                    icon = Icons.Default.Share,
                    onClick = onShare
                )
            }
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
            Text(text = subtitle, style = StudioType.caption, color = c.labelSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
