package com.example.ui.convert

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ConversionEstimator
import com.example.domain.MediaProbe
import com.example.domain.OutputFormat
import com.example.engine.CapabilityProber
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioErrorBanner
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

data class ItemCustomSettings(
    val title: String,
    val artist: String,
    val album: String = "",
    val genre: String = "General",
    val albumArtUri: String? = null,
    val startMs: Long,
    val endMs: Long,
    val selectedTrackIndex: Int,
    val hasCustomSettings: Boolean,
    val format: OutputFormat,
    val bitrateKbps: Int,
    val gainMultiplier: Float,
    val fadeInOut: Boolean,
    val noiseReduction: Boolean = false,
    val trimSilence: Boolean = false,
    val transcribe: Boolean,
    val lyrics: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemSheet(
    probe: MediaProbe,
    currentSettings: ItemCustomSettings,
    onSave: (ItemCustomSettings) -> Unit,
    onDismiss: () -> Unit,
    globalOptions: GlobalConversionOptions = GlobalConversionOptions(),
    onShowMessage: (String) -> Unit = {}
) {
    val c = Studio.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val caps = remember { CapabilityProber.probe() }

    val maxDuration = remember(probe.durationMs) {
        probe.durationMs?.toFloat()?.coerceAtLeast(1000f) ?: 60_000f
    }

    var sliderRange by remember(currentSettings, maxDuration) {
        val initialStart = currentSettings.startMs.toFloat().coerceIn(0f, maxDuration)
        val initialEnd = if (currentSettings.endMs > initialStart) {
            currentSettings.endMs.toFloat().coerceIn(initialStart, maxDuration)
        } else {
            maxDuration
        }
        mutableStateOf(initialStart..initialEnd)
    }
    val safeSliderRange = remember(sliderRange, maxDuration) {
        val s = sliderRange.start.coerceIn(0f, maxDuration)
        val e = sliderRange.endInclusive.coerceIn(s, maxDuration)
        s..e
    }

    var title by remember(currentSettings.title) { mutableStateOf(currentSettings.title) }
    var artist by remember(currentSettings.artist) { mutableStateOf(currentSettings.artist) }
    var album by remember(currentSettings.album) { mutableStateOf(currentSettings.album) }
    var genre by remember(currentSettings.genre) { mutableStateOf(currentSettings.genre) }
    var albumArtUri by remember(currentSettings.albumArtUri) { mutableStateOf(currentSettings.albumArtUri) }

    var trackIndex by remember(currentSettings.selectedTrackIndex) { mutableIntStateOf(currentSettings.selectedTrackIndex) }
    var format by remember(currentSettings.format) { mutableStateOf(currentSettings.format) }
    var bitrateKbps by remember(currentSettings.bitrateKbps) { mutableIntStateOf(currentSettings.bitrateKbps) }
    var gainMultiplier by remember(currentSettings.gainMultiplier) { mutableFloatStateOf(currentSettings.gainMultiplier) }
    var fadeInOut by remember(currentSettings.fadeInOut) { mutableStateOf(currentSettings.fadeInOut) }
    var noiseReduction by remember(currentSettings.noiseReduction) { mutableStateOf(currentSettings.noiseReduction) }
    var trimSilence by remember(currentSettings.trimSilence) { mutableStateOf(currentSettings.trimSilence) }
    var transcribe by remember(currentSettings.transcribe) { mutableStateOf(currentSettings.transcribe) }
    var lyrics by remember(currentSettings.lyrics) { mutableStateOf(currentSettings.lyrics) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                albumArtUri = uri.toString()
            }
        }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Edit Item & Metadata", style = StudioType.title, color = c.label)
                    Text(
                        text = probe.displayName,
                        style = StudioType.footnote,
                        color = c.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = c.labelSecondary)
                }
            }

            if (probe.probeError != null) {
                StudioErrorBanner(
                    title = "Source Audio Issue",
                    message = probe.probeError
                )
            }

            if (probe.audioTracks.size > 1) {
                ItemTrackSelectorCard(
                    probe = probe,
                    selectedTrackIndex = trackIndex,
                    onSelectTrack = { trackIndex = it }
                )
            }

            val estimatedItemBytes = remember(
                probe,
                format,
                bitrateKbps,
                safeSliderRange,
                trackIndex,
                globalOptions
            ) {
                ConversionEstimator.estimateProbeBytes(
                    probe = probe,
                    custom = currentSettings.copy(
                        startMs = safeSliderRange.start.toLong(),
                        endMs = safeSliderRange.endInclusive.toLong(),
                        selectedTrackIndex = trackIndex,
                        format = format,
                        bitrateKbps = bitrateKbps
                    ),
                    global = globalOptions
                )
            }
            ItemOutputFormatCard(
                format = format,
                bitrateKbps = bitrateKbps,
                estimatedBytes = estimatedItemBytes,
                caps = caps,
                onFormatChange = { format = it },
                onBitrateChange = { bitrateKbps = it }
            )

            ItemTrimRangeCard(
                sliderRange = safeSliderRange,
                maxDuration = maxDuration,
                onRangeChange = { sliderRange = it },
                onReset = { sliderRange = 0f..maxDuration }
            )

            ItemMetadataCard(
                probe = probe,
                format = format,
                title = title,
                artist = artist,
                album = album,
                genre = genre,
                albumArtUri = albumArtUri,
                onTitleChange = { title = it },
                onArtistChange = { artist = it },
                onAlbumChange = { album = it },
                onGenreChange = { genre = it },
                onPickCover = {
                    try {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    } catch (_: Throwable) {
                        onShowMessage("Unable to open photo picker")
                    }
                },
                onClearCover = { albumArtUri = null }
            )

            ItemFxTogglesCard(
                gainMultiplier = gainMultiplier,
                noiseReduction = noiseReduction,
                trimSilence = trimSilence,
                fadeInOut = fadeInOut,
                transcribe = transcribe,
                lyrics = lyrics,
                onGainChange = { gainMultiplier = it },
                onNoiseReductionChange = { noiseReduction = it },
                onTrimSilenceChange = { trimSilence = it },
                onFadeInOutChange = { fadeInOut = it },
                onTranscribeChange = { transcribe = it },
                onLyricsChange = { lyrics = it }
            )

            PrimaryButton(
                text = "Save Item Settings",
                onClick = {
                    val safeTitle = title.trim().ifEmpty {
                        probe.displayName.substringBeforeLast(".")
                    }
                    onSave(
                        ItemCustomSettings(
                            title = safeTitle,
                            artist = artist.trim().ifEmpty { "Video to Audio Tool" },
                            album = album.trim(),
                            genre = genre.trim().ifEmpty { "General" },
                            albumArtUri = albumArtUri,
                            startMs = safeSliderRange.start.toLong(),
                            endMs = safeSliderRange.endInclusive.toLong(),
                            selectedTrackIndex = trackIndex,
                            hasCustomSettings = true,
                            format = format,
                            bitrateKbps = bitrateKbps,
                            gainMultiplier = gainMultiplier,
                            fadeInOut = fadeInOut,
                            noiseReduction = noiseReduction,
                            trimSilence = trimSilence,
                            transcribe = transcribe,
                            lyrics = lyrics
                        )
                    )
                    onDismiss()
                }
            )
        }
    }
}
