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
import androidx.compose.material.icons.filled.PlayCircleOutline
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
import com.example.domain.OutputFormat
import com.example.ui.ErrorBannerState
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioScreenHeader
import com.example.ui.theme.LocalReduceMotion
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
            StudioScreenHeader(
                title = "Studio",
                subtitle = "On-device audio extraction & mastering",
                actions = {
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

            // Calm, scannable 3-tile Quick Tools strip
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "QUICK TOOLS",
                    style = StudioType.sectionLabel,
                    color = c.labelSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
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

            // Minimal Output Format selector card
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

            // Quiet single-row dismissible starter tip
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
