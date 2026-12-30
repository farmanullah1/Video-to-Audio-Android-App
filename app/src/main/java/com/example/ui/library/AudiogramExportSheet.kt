package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AudioEntity
import com.example.domain.AudiogramBrandTemplate
import com.example.export.AudiogramAspect
import com.example.export.AudiogramBackgroundMode
import com.example.export.AudiogramCaptionPosition
import com.example.export.AudiogramCaptionScale
import com.example.export.AudiogramFontStyle
import com.example.export.AudiogramStyleConfig
import com.example.export.AudiogramTheme
import com.example.export.AudiogramWatermarkPosition
import com.example.export.AudiogramWaveStyle
import com.example.ui.components.GroupedCard
import com.example.ui.components.Hairline
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SavedTemplateChip
import com.example.ui.components.SavedTemplateStrip
import com.example.ui.components.SecondaryButton
import com.example.ui.components.SheetDragHandle
import com.example.ui.components.StudioProgress
import com.example.ui.theme.LocalReduceTransparency
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudiogramExportSheet(
    record: AudioEntity,
    progress: Float?,
    exportedFile: File?,
    highlightRangeMs: Pair<Long, Long>? = null,
    brandTemplates: List<AudiogramBrandTemplate> = emptyList(),
    onSaveBrandTemplate: (name: String, aspect: AudiogramAspect, includeCaptions: Boolean, styleConfig: AudiogramStyleConfig) -> Unit = { _, _, _, _ -> },
    onDeleteBrandTemplate: (String) -> Unit = {},
    onGenerate: (aspect: AudiogramAspect, includeCaptions: Boolean, styleConfig: AudiogramStyleConfig) -> Unit,
    onSaveToMovies: (File) -> Unit,
    onShareVideo: (File) -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isRendering = progress != null
    val hasTranscript = record.transcriptText.isNotBlank()

    var selectedAspect by remember { mutableStateOf(AudiogramAspect.SQUARE_1_1) }
    var includeCaptions by remember(record.id) { mutableStateOf(hasTranscript) }
    var selectedTheme by remember { mutableStateOf(AudiogramTheme.MIDNIGHT_GLASS) }
    var selectedWaveStyle by remember { mutableStateOf(AudiogramWaveStyle.BARS) }
    var selectedCaptionPos by remember { mutableStateOf(AudiogramCaptionPosition.BOTTOM) }
    var selectedCaptionScale by remember { mutableStateOf(AudiogramCaptionScale.STANDARD) }
    var selectedFontStyle by remember { mutableStateOf(AudiogramFontStyle.SANS) }
    var showWatermark by remember { mutableStateOf(false) }
    var watermarkText by remember(record.id) { mutableStateOf(record.artist.take(AudiogramStyleConfig.MAX_WATERMARK_LENGTH)) }
    var selectedWatermarkPos by remember { mutableStateOf(AudiogramWatermarkPosition.TOP_END) }
    var selectedBgMode by remember { mutableStateOf(AudiogramBackgroundMode.THEME) }
    var bgImagePath by remember { mutableStateOf<String?>(null) }
    var bgBlurRadius by remember { mutableFloatStateOf(AudiogramStyleConfig.DEFAULT_BLUR_RADIUS) }
    var bgDimAlpha by remember { mutableFloatStateOf(AudiogramStyleConfig.DEFAULT_DIM_ALPHA) }
    var showParticles by remember { mutableStateOf(true) }
    var showRadialGlow by remember { mutableStateOf(true) }
    var showVignette by remember { mutableStateOf(true) }
    var selectedFrameLayout by remember { mutableStateOf(com.example.export.AudiogramFrameLayout.CENTERED_CARD) }
    var showFilmGrain by remember { mutableStateOf(false) }

    val styleConfig = remember(
        selectedTheme,
        selectedWaveStyle,
        selectedCaptionPos,
        selectedCaptionScale,
        selectedFontStyle,
        showWatermark,
        watermarkText,
        selectedWatermarkPos,
        selectedBgMode,
        bgImagePath,
        bgBlurRadius,
        bgDimAlpha,
        showParticles,
        showRadialGlow,
        showVignette,
        selectedFrameLayout,
        showFilmGrain
    ) {
        AudiogramStyleConfig(
            theme = selectedTheme,
            waveStyle = selectedWaveStyle,
            captionPosition = selectedCaptionPos,
            captionScale = selectedCaptionScale,
            fontStyle = selectedFontStyle,
            showWatermark = showWatermark,
            watermarkText = watermarkText,
            watermarkPosition = selectedWatermarkPos,
            backgroundMode = selectedBgMode,
            backgroundImagePath = bgImagePath,
            backgroundBlurRadius = bgBlurRadius,
            backgroundDimAlpha = bgDimAlpha,
            showParticles = showParticles,
            showRadialGlow = showRadialGlow,
            showVignette = showVignette,
            frameLayout = selectedFrameLayout,
            showFilmGrain = showFilmGrain
        )
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isRendering) onDismiss() },
        sheetState = sheetState,
        containerColor = if (LocalReduceTransparency.current) c.surfaceElevated else c.glassHighlight,
        shape = Studio.sheetShape,
        dragHandle = { SheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "Export Audiogram Video", style = StudioType.title, color = c.label)
                    Text(
                        text = "Hardware H.264 MP4 with live preview & photo backgrounds",
                        style = StudioType.footnote,
                        color = c.labelSecondary
                    )
                }
                IconButton(
                    onClick = { if (!isRendering) onDismiss() },
                    enabled = !isRendering,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close audiogram sheet", tint = c.labelSecondary)
                }
            }

            if (highlightRangeMs != null) {
                Row(
                    modifier = Modifier
                        .clip(Studio.pill)
                        .background(c.accentSoft)
                        .border(0.75.dp, c.accent.copy(alpha = 0.45f), Studio.pill)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("audiogram_selected_range_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Highlight clip: ${com.example.data.AudioRepository.formatDuration(highlightRangeMs.first)} – ${com.example.data.AudioRepository.formatDuration(highlightRangeMs.second)}",
                        style = StudioType.mono,
                        fontWeight = FontWeight.SemiBold,
                        color = c.accent
                    )
                }
            }

            AudiogramPreviewCard(
                record = record,
                aspect = selectedAspect,
                includeCaptions = hasTranscript && includeCaptions,
                styleConfig = styleConfig,
                accentColor = c.accent
            )

            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SavedTemplateStrip(
                        sectionTitle = "BRAND TEMPLATES",
                        saveButtonLabel = "Save Style",
                        dialogTitle = "Save Brand Template",
                        dialogHint = "Template name (e.g. Daily Podcast)",
                        emptyHint = "Save your theme, font, aspect, and watermark for reuse.",
                        items = brandTemplates.map { SavedTemplateChip(it.id, it.name) },
                        enabled = !isRendering,
                        testTagPrefix = "audiogram_tpl",
                        onSave = { name -> onSaveBrandTemplate(name, selectedAspect, includeCaptions, styleConfig) },
                        onApply = { id ->
                            brandTemplates.firstOrNull { it.id == id }?.let { tpl ->
                                selectedAspect = tpl.aspect
                                includeCaptions = tpl.includeCaptions && hasTranscript
                                selectedTheme = tpl.styleConfig.theme
                                selectedWaveStyle = tpl.styleConfig.waveStyle
                                selectedCaptionPos = tpl.styleConfig.captionPosition
                                selectedCaptionScale = tpl.styleConfig.captionScale
                                selectedFontStyle = tpl.styleConfig.fontStyle
                                showWatermark = tpl.styleConfig.showWatermark
                                watermarkText = tpl.styleConfig.watermarkText
                                selectedWatermarkPos = tpl.styleConfig.watermarkPosition
                                selectedBgMode = tpl.styleConfig.backgroundMode
                                bgBlurRadius = tpl.styleConfig.clampedBlurRadius
                                bgDimAlpha = tpl.styleConfig.clampedDimAlpha
                                showParticles = tpl.styleConfig.showParticles
                                showRadialGlow = tpl.styleConfig.showRadialGlow
                                showVignette = tpl.styleConfig.showVignette
                                selectedFrameLayout = tpl.styleConfig.frameLayout
                                showFilmGrain = tpl.styleConfig.showFilmGrain
                            }
                        },
                        onDelete = onDeleteBrandTemplate
                    )

                    Hairline()

                    // One-tap peak highlight clip preview (30s / 60s)
                    var peakClipWindowMs by remember(record.id) { mutableStateOf(30_000L) }
                    val peakWindow = remember(record.waveformList, record.durationMs, peakClipWindowMs) {
                        com.example.dsp.AudioInsightsMath.findPeakWindowFromWaveform(
                            waveform = record.waveformList,
                            durationMs = record.durationMs,
                            windowMs = peakClipWindowMs
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "SUGGESTED HIGHLIGHT CLIP", style = StudioType.sectionLabel, color = c.labelSecondary)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(30_000L to "Peak 30s", 60_000L to "Peak 60s").forEach { (winMs, label) ->
                                val active = peakClipWindowMs == winMs
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(Studio.pill)
                                        .background(if (active) c.accentSoft else c.surfaceElevated)
                                        .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                        .clickable { peakClipWindowMs = winMs }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("audiogram_peak_${winMs / 1000}s_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = StudioType.caption,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) c.accent else c.label
                                    )
                                }
                            }
                            Text(
                                text = "${com.example.data.AudioRepository.formatDuration(peakWindow.startMs)} – ${com.example.data.AudioRepository.formatDuration(peakWindow.endMs)}",
                                style = StudioType.mono,
                                color = c.labelSecondary,
                                modifier = Modifier.testTag("audiogram_peak_range_text")
                            )
                        }
                    }

                    Hairline()

                    Text(text = "VIDEO ASPECT RATIO", style = StudioType.sectionLabel, color = c.labelSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudiogramAspect.entries.forEach { aspect ->
                            val active = aspect == selectedAspect
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable(enabled = !isRendering) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedAspect = aspect
                                    }
                                    .padding(horizontal = 8.dp)
                                    .testTag("audiogram_aspect_${aspect.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = aspect.label,
                                    style = StudioType.caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) Studio.onAccent else c.label,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Hairline()

                    Text(text = "VISUAL THEME", style = StudioType.sectionLabel, color = c.labelSecondary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudiogramTheme.entries.forEach { theme ->
                            val active = theme == selectedTheme
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable(enabled = !isRendering) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedTheme = theme
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("audiogram_theme_${theme.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(theme.bgMidArgb))
                                        .border(1.dp, Color(theme.strokeArgb), CircleShape)
                                )
                                Text(
                                    text = theme.label,
                                    style = StudioType.caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) Studio.onAccent else c.label
                                )
                            }
                        }
                    }

                    Hairline()

                    AudiogramBackgroundControls(
                        backgroundMode = selectedBgMode,
                        backgroundImagePath = bgImagePath,
                        blurRadius = bgBlurRadius,
                        dimAlpha = bgDimAlpha,
                        enabled = !isRendering,
                        onModeChange = { selectedBgMode = it },
                        onImagePathChange = { bgImagePath = it },
                        onBlurRadiusChange = { bgBlurRadius = it },
                        onDimAlphaChange = { bgDimAlpha = it }
                    )

                    Hairline()

                    Text(text = "WAVEFORM STYLE", style = StudioType.sectionLabel, color = c.labelSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudiogramWaveStyle.entries.forEach { wave ->
                            val active = wave == selectedWaveStyle
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable(enabled = !isRendering) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedWaveStyle = wave
                                    }
                                    .padding(horizontal = 8.dp)
                                    .testTag("audiogram_wave_${wave.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = wave.label,
                                    style = StudioType.caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) Studio.onAccent else c.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Hairline()

                    Text(text = "FRAME LAYOUT", style = StudioType.sectionLabel, color = c.labelSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.example.export.AudiogramFrameLayout.entries.forEach { layout ->
                            val active = selectedFrameLayout == layout
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable(enabled = !isRendering) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedFrameLayout = layout
                                    }
                                    .padding(horizontal = 8.dp)
                                    .testTag("audiogram_layout_${layout.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = layout.label,
                                    style = StudioType.caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) Studio.onAccent else c.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Hairline()

                    Text(text = "ATMOSPHERIC EFFECTS", style = StudioType.sectionLabel, color = c.labelSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple("Particles", showParticles) { showParticles = !showParticles },
                            Triple("Glow", showRadialGlow) { showRadialGlow = !showRadialGlow },
                            Triple("Vignette", showVignette) { showVignette = !showVignette },
                            Triple("Grain", showFilmGrain) { showFilmGrain = !showFilmGrain }
                        ).forEach { (label, active, toggle) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(Studio.pill)
                                    .background(if (active) c.accent else c.surfaceElevated)
                                    .border(0.75.dp, if (active) c.accent else c.separator, Studio.pill)
                                    .clickable(enabled = !isRendering) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        toggle()
                                    }
                                    .padding(horizontal = 6.dp)
                                    .testTag("audiogram_fx_${label.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = StudioType.caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) Studio.onAccent else c.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Hairline()

                    AudiogramCaptionsAndBrandControls(
                        hasTranscript = hasTranscript,
                        includeCaptions = includeCaptions,
                        selectedCaptionPos = selectedCaptionPos,
                        selectedCaptionScale = selectedCaptionScale,
                        selectedFontStyle = selectedFontStyle,
                        showWatermark = showWatermark,
                        watermarkText = watermarkText,
                        selectedWatermarkPos = selectedWatermarkPos,
                        enabled = !isRendering,
                        onIncludeCaptionsChange = { includeCaptions = it },
                        onCaptionPosChange = { selectedCaptionPos = it },
                        onCaptionScaleChange = { selectedCaptionScale = it },
                        onFontStyleChange = { selectedFontStyle = it },
                        onShowWatermarkChange = { showWatermark = it },
                        onWatermarkTextChange = { watermarkText = it },
                        onWatermarkPosChange = { selectedWatermarkPos = it }
                    )
                }
            }

            if (isRendering) {
                GroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Rendering MP4 frames...", style = StudioType.subhead, color = c.label)
                            Text("${((progress ?: 0f) * 100).roundToInt()}%", style = StudioType.mono, color = c.accent)
                        }
                        StudioProgress(fraction = progress)
                    }
                }
            }

            if (exportedFile != null && !isRendering) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SecondaryButton(
                        text = "Save to Movies",
                        icon = Icons.Default.Download,
                        onClick = { onSaveToMovies(exportedFile) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_audiogram_movies_button")
                    )
                    PrimaryButton(
                        text = "Share Video",
                        icon = Icons.Default.Share,
                        onClick = { onShareVideo(exportedFile) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_audiogram_video_button")
                    )
                }
            } else {
                PrimaryButton(
                    text = if (isRendering) "Encoding Audiogram MP4..." else "Generate Audiogram Video",
                    icon = Icons.Default.Movie,
                    enabled = !isRendering,
                    onClick = { onGenerate(selectedAspect, includeCaptions, styleConfig) },
                    modifier = Modifier.testTag("generate_audiogram_button")
                )
            }
        }
    }
}
