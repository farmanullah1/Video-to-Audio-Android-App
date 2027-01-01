package com.example.ui.convert

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.domain.OutputFormat
import com.example.domain.PinnedToolKey
import com.example.domain.PinnedToolsCodec
import com.example.domain.StudioHomeSection
import com.example.domain.StudioWorkflowRecipe
import com.example.ui.ErrorBannerState
import com.example.ui.components.AlbumCoverArt
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioCollapsibleCard
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioProgress
import com.example.ui.components.StudioScreenHeader
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalStudioCustomization
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glassShimmer

@Composable
internal fun EmptyConvertState(
    selectedFormat: OutputFormat,
    isProbing: Boolean,
    isLoadingSample: Boolean,
    errorBanner: ErrorBannerState?,
    bottomClearance: Dp,
    onboardingDismissed: Boolean,
    onDismissOnboarding: () -> Unit,
    onQuickFormatSelect: (OutputFormat) -> Unit,
    onOpenOptions: () -> Unit,
    onPickVideos: () -> Unit,
    onBrowseFiles: () -> Unit,
    onLoadSampleVideo: () -> Unit,
    onOpenRecorder: () -> Unit,
    onOpenVoiceoverDuck: () -> Unit,
    onOpenMultiTrackMixer: () -> Unit = {},
    onDismissErrorBanner: () -> Unit,
    lastConvertedLoudness: com.example.dsp.LoudnessReport? = null,
    lastConvertedTitle: String? = null,
    onDismissLastConvertedLoudness: () -> Unit = {},
    resumeRecord: AudioEntity? = null,
    isResumePlaying: Boolean = false,
    resumeProgress: Float = 0f,
    onOpenResumeRecord: (AudioEntity) -> Unit = {},
    onTogglePlayResumeRecord: (AudioEntity) -> Unit = {},
    onOpenCommandPalette: (() -> Unit)? = null,
    onApplyWorkflowRecipe: (StudioWorkflowRecipe) -> Unit = {},
    pinnedTools: List<PinnedToolKey> = PinnedToolsCodec.DEFAULT_PINS,
    onPinnedToolClick: (PinnedToolKey) -> Unit = {},
    onEditPinnedTools: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val context = LocalContext.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(id = R.drawable.img_hero_studio_wave)
    } else {
        null
    }
    val heroRequest = remember(context) {
        ImageRequest.Builder(context)
            .data(R.drawable.img_hero_studio_wave)
            .crossfade(180)
            .build()
    }
    val heroFadeBrush = remember(c.surfaceElevated, c.isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                Color.Transparent,
                c.surfaceElevated.copy(alpha = if (c.isDark) 0.88f else 0.72f)
            )
        )
    }
    val busy = isProbing || isLoadingSample

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val compactHeight = maxHeight < 580.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = bottomClearance + 24.dp),
            verticalArrangement = Arrangement.spacedBy(if (compactHeight) 14.dp else 18.dp)
        ) {
            val customForHeader = LocalStudioCustomization.current
            val studioHeaderTitle = com.example.domain.CustomizationTabMeta.effectiveHeaderTitle(
                screenKey = "CONVERT",
                defaultTitle = "Studio",
                overrides = customForHeader.customHeaderTitles
            )
            val studioHeaderSubtitle = customForHeader.customHomeGreeting
                .trim()
                .ifBlank { "On-device audio extraction & mastering" }
            StudioScreenHeader(
                title = studioHeaderTitle,
                subtitle = studioHeaderSubtitle,
                actions = {
                    if (onOpenCommandPalette != null) {
                        IconButton(
                            onClick = onOpenCommandPalette,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("header_command_palette_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Open Quick Command Palette",
                                tint = c.labelSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenOptions,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("header_conversion_options_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Default Conversion Options",
                            tint = c.labelSecondary
                        )
                    }
                    IconButton(
                        onClick = onOpenRecorder,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("header_record_audio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Record Audio",
                            tint = c.accent
                        )
                    }
                }
            )

            if (errorBanner != null) {
                StudioErrorBanner(
                    title = errorBanner.title,
                    message = errorBanner.message,
                    detail = errorBanner.detail,
                    onDismiss = onDismissErrorBanner
                )
            }

            if (lastConvertedLoudness != null && !lastConvertedTitle.isNullOrBlank()) {
                ConversionLoudnessBanner(
                    title = lastConvertedTitle,
                    report = lastConvertedLoudness,
                    onDismiss = onDismissLastConvertedLoudness
                )
            }

            // Minimal flagship hero card
            GroupedCard(
                accentTint = c.accent,
                elevated = true
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (compactHeight) Modifier.height(124.dp)
                                else Modifier.aspectRatio(16f / 8.5f)
                            )
                    ) {
                        AsyncImage(
                            model = heroRequest,
                            contentDescription = "Minimal glass acoustic waveform sculpture",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .glassShimmer(durationMs = 7600)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(heroFadeBrush)
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                                .clip(Studio.pill)
                                .background(c.accent.copy(alpha = 0.90f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (busy) {
                                CircularProgressIndicator(
                                    color = Studio.onAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(12.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = Studio.onAccent,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Text(
                                text = when {
                                    isLoadingSample -> "CREATING SAMPLE…"
                                    isProbing -> "ANALYZING…"
                                    else -> "OFFLINE · LOSSLESS"
                                },
                                style = StudioType.sectionLabel,
                                color = Studio.onAccent
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Extract Studio Audio",
                                style = StudioType.title,
                                color = c.label
                            )
                            Text(
                                text = "Turn any video into clean, mastered audio locally.",
                                style = StudioType.subhead,
                                color = c.labelSecondary
                            )
                        }

                        // Quiet studio specification strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surfaceHighlight.copy(alpha = if (c.isDark) 0.55f else 0.72f))
                                .border(0.65.dp, c.glassStroke, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StudioSpecBadge("FORMATS", "FLAC · M4A · WAV", Modifier.weight(1f))
                            Box(
                                modifier = Modifier
                                    .width(0.75.dp)
                                    .height(22.dp)
                                    .background(c.separator)
                            )
                            StudioSpecBadge("PRECISION", "48 kHz · 24-bit", Modifier.weight(1f))
                            Box(
                                modifier = Modifier
                                    .width(0.75.dp)
                                    .height(22.dp)
                                    .background(c.separator)
                            )
                            StudioSpecBadge("ENGINE", "100% On-Device", Modifier.weight(1f))
                        }

                        PrimaryButton(
                            text = if (isProbing) "Analyzing Media..." else "Choose Videos",
                            icon = Icons.Default.VideoFile,
                            enabled = !busy,
                            onClick = onPickVideos,
                            modifier = Modifier.testTag("choose_videos_button")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SecondaryButton(
                                text = "Browse Files",
                                icon = Icons.Default.FolderOpen,
                                enabled = !busy,
                                onClick = onBrowseFiles,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("browse_documents_button")
                            )
                            SecondaryButton(
                                text = if (isLoadingSample) "Creating..." else "Sample Clip",
                                icon = Icons.Default.PlayCircleOutline,
                                enabled = !busy,
                                onClick = onLoadSampleVideo,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("load_sample_button")
                            )
                        }
                    }
                }
            }

            val custom = LocalStudioCustomization.current
            val sectionOrder = remember(custom.homeSectionOrder) {
                StudioHomeSection.normalizeOrder(custom.homeSectionOrder)
            }
            val hiddenSections = custom.hiddenHomeSections

            sectionOrder.forEach { section ->
                if (section in hiddenSections) return@forEach
                when (section) {
                    StudioHomeSection.RESUME -> {
                        if (resumeRecord != null) {
                            GroupedCard(
                                accentTint = if (isResumePlaying) c.accent else null,
                                elevated = isResumePlaying,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenResumeRecord(resumeRecord) }
                                    .testTag("studio_resume_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        AlbumCoverArt(
                                            albumArtUri = resumeRecord.albumArtUri,
                                            title = resumeRecord.title,
                                            size = 46.dp,
                                            cornerRadius = 12.dp
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = if (isResumePlaying) "NOW PLAYING" else "CONTINUE LISTENING",
                                                style = StudioType.mono,
                                                color = c.accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = resumeRecord.title,
                                                style = StudioType.subhead,
                                                fontWeight = FontWeight.SemiBold,
                                                color = c.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${resumeRecord.format.uppercase()} · ${AudioRepository.formatDuration(resumeRecord.durationMs)}",
                                                style = StudioType.mono,
                                                color = c.labelSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onTogglePlayResumeRecord(resumeRecord) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("studio_resume_play_button")
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(c.accent),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isResumePlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                    contentDescription = if (isResumePlaying) "Pause ${resumeRecord.title}" else "Play ${resumeRecord.title}",
                                                    tint = Studio.onAccent,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (resumeProgress > 0f) {
                                        StudioProgress(fraction = resumeProgress.coerceIn(0f, 1f))
                                    }
                                }
                            }
                        }
                    }
                    StudioHomeSection.RECIPES -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "ONE-TAP RECIPES",
                                style = StudioType.sectionLabel,
                                color = c.labelSecondary,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                            val activeRecipeId = remember {
                                androidx.compose.runtime.mutableStateOf<String?>(null)
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("studio_recipe_strip")
                            ) {
                                items(StudioWorkflowRecipe.entries, key = { it.id }) { recipe ->
                                    StudioRecipeChip(
                                        recipe = recipe,
                                        selected = activeRecipeId.value == recipe.id,
                                        enabled = !busy,
                                        onClick = {
                                            activeRecipeId.value = recipe.id
                                            onApplyWorkflowRecipe(recipe)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    StudioHomeSection.QUICK_PINS -> {
                        if (pinnedTools.isNotEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "QUICK PINS",
                                        style = StudioType.sectionLabel,
                                        color = c.labelSecondary,
                                        modifier = Modifier.padding(horizontal = 2.dp)
                                    )
                                    if (onEditPinnedTools != null) {
                                        Box(
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .clip(Studio.pill)
                                                .clickable(role = Role.Button, onClick = onEditPinnedTools)
                                                .padding(horizontal = 12.dp)
                                                .testTag("quick_pins_edit_button"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Edit",
                                                style = StudioType.caption,
                                                fontWeight = FontWeight.SemiBold,
                                                color = c.accent
                                            )
                                        }
                                    }
                                }
                                when (custom.convertQuickActionsLayout) {
                                    com.example.domain.ConvertQuickActionsLayout.PILL_STRIP -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("studio_quick_pin_bar"),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            pinnedTools.take(PinnedToolsCodec.MAX_PINS).forEach { tool ->
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .clip(Studio.pill)
                                                        .background(c.accentSoft)
                                                        .border(0.75.dp, c.accent.copy(alpha = 0.28f), Studio.pill)
                                                        .clickable(role = Role.Button) { onPinnedToolClick(tool) }
                                                        .padding(horizontal = 8.dp, vertical = 8.dp)
                                                        .testTag("quick_pin_${tool.name.lowercase()}"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = tool.label,
                                                        style = StudioType.caption,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = c.accent,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    com.example.domain.ConvertQuickActionsLayout.COMPACT_ROW -> {
                                        GroupedCard(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("studio_quick_pin_bar")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                pinnedTools.take(PinnedToolsCodec.MAX_PINS).forEach { tool ->
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .heightIn(min = 48.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .clickable(role = Role.Button) { onPinnedToolClick(tool) }
                                                            .padding(horizontal = 4.dp, vertical = 6.dp)
                                                            .testTag("quick_pin_${tool.name.lowercase()}"),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = tool.shortHint.ifBlank { tool.label },
                                                            style = StudioType.mono,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = c.label,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    com.example.domain.ConvertQuickActionsLayout.ICON_GRID -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("studio_quick_pin_bar"),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            pinnedTools.take(PinnedToolsCodec.MAX_PINS).forEach { tool ->
                                                GroupedCard(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 52.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable(role = Role.Button) { onPinnedToolClick(tool) }
                                                        .testTag("quick_pin_${tool.name.lowercase()}")
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally
                                                    ) {
                                                        Text(
                                                            text = tool.label,
                                                            style = StudioType.caption,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = c.label,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = tool.shortHint,
                                                            style = StudioType.mono,
                                                            color = c.accent,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    StudioHomeSection.CREATION_TOOLS -> {
                        StudioCollapsibleCard(
                            title = "Audio Creation Tools",
                            subtitle = "Record voice, duck voiceovers & mix tracks",
                            icon = Icons.Default.Tune,
                            testTag = "studio_tools_toggle",
                            initiallyExpanded = false
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StudioToolTile(
                                    icon = Icons.Default.Mic,
                                    label = "Record\nVoice",
                                    enabled = !busy,
                                    onClick = onOpenRecorder,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("record_audio_button")
                                )
                                StudioToolTile(
                                    icon = Icons.Default.GraphicEq,
                                    label = "Voiceover\nDuck",
                                    enabled = !busy,
                                    onClick = onOpenVoiceoverDuck,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("voiceover_duck_button")
                                )
                                StudioToolTile(
                                    icon = Icons.Default.Tune,
                                    label = "Multi-Track\nMixer",
                                    enabled = !busy,
                                    onClick = onOpenMultiTrackMixer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("multi_track_mixer_button")
                                )
                            }
                        }
                    }
                    StudioHomeSection.OUTPUT_FORMAT -> {
                        GroupedCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "OUTPUT FORMAT",
                                        style = StudioType.sectionLabel,
                                        color = c.labelSecondary
                                    )
                                    Text(
                                        text = selectedFormat.label,
                                        style = StudioType.caption,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.accent
                                    )
                                }
                                QuickFormatSelector(
                                    selectedFormat = selectedFormat,
                                    isConverting = false,
                                    showHeader = false,
                                    onQuickFormatSelect = onQuickFormatSelect
                                )
                            }
                        }
                    }
                    StudioHomeSection.STARTER_TIP -> {
                        if (!onboardingDismissed) {
                            GroupedCard(modifier = Modifier.testTag("studio_onboarding_card")) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clickable(enabled = !busy, onClick = onLoadSampleVideo)
                                        .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(c.accentSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = c.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "New to Studio?",
                                            style = StudioType.subhead,
                                            fontWeight = FontWeight.SemiBold,
                                            color = c.label
                                        )
                                        Text(
                                            text = "Tap to generate a sample clip and test extraction.",
                                            style = StudioType.caption,
                                            color = c.labelSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = onDismissOnboarding,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("dismiss_onboarding_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Dismiss tip",
                                            tint = c.labelTertiary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioSpecBadge(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            style = StudioType.mono,
            color = c.labelTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = StudioType.caption,
            fontWeight = FontWeight.SemiBold,
            color = c.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StudioToolTile(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) 0.96f else 1f,
        animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "studio_tool_tile_scale"
    )
    val shape = remember { RoundedCornerShape(20.dp) }
    GroupedCard(
        modifier = modifier
            .heightIn(min = 104.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(c.accentSoft)
                    .border(0.75.dp, c.accent.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) c.accent else c.labelTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = label,
                style = StudioType.caption,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) c.label else c.labelTertiary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudioRecipeChip(
    recipe: StudioWorkflowRecipe,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reduceMotion) 0.96f else 1f,
        animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "recipe_chip_scale"
    )
    val shape = remember { RoundedCornerShape(16.dp) }
    GroupedCard(
        accentTint = if (selected) c.accent else null,
        modifier = Modifier
            .heightIn(min = 58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag("studio_recipe_${recipe.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = recipe.title,
                style = StudioType.subhead,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) c.label else c.labelTertiary,
                maxLines = 1
            )
            Text(
                text = recipe.subtitle,
                style = StudioType.mono,
                color = c.accent,
                maxLines = 1
            )
        }
    }
}
