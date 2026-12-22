package com.example.ui.convert

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.OutputFormat
import com.example.ui.ErrorBannerState
import com.example.ui.components.GroupedCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.SecondaryButton
import com.example.ui.components.StudioErrorBanner
import com.example.ui.components.StudioScreenHeader
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType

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
    onDismissErrorBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val compactHeight = maxHeight < 560.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Studio.screenPadding)
                .padding(bottom = bottomClearance + 20.dp),
            verticalArrangement = Arrangement.spacedBy(if (compactHeight) 12.dp else 16.dp)
        ) {
            StudioScreenHeader(
                title = "Studio",
                subtitle = "On-device video to audio extraction",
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

            GroupedCard(
                accentTint = c.accent,
                elevated = true
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (compactHeight) 108.dp else 148.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_studio_wave),
                            contentDescription = "Studio audio extraction wave showcase",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            c.surfaceElevated.copy(alpha = if (c.isDark) 0.85f else 0.72f)
                                        )
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .clip(Studio.pill)
                                .background(c.accent.copy(alpha = 0.92f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isProbing || isLoadingSample) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(12.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = when {
                                        isLoadingSample -> "CREATING SAMPLE..."
                                        isProbing -> "ANALYZING MEDIA..."
                                        else -> "LOSSLESS STUDIO ENGINE"
                                    },
                                    style = StudioType.sectionLabel,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Extract Studio Audio",
                                style = StudioType.title,
                                color = c.label
                            )
                            Text(
                                text = "Pick videos or audio files from your gallery or documents to extract, trim, enhance, and merge offline.",
                                style = StudioType.subhead,
                                color = c.labelSecondary
                            )
                        }

                        PrimaryButton(
                            text = if (isProbing) "Analyzing Media..." else "Choose Videos",
                            icon = Icons.Default.VideoFile,
                            enabled = !isProbing && !isLoadingSample,
                            onClick = onPickVideos,
                            modifier = Modifier.testTag("choose_videos_button")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SecondaryButton(
                                text = "Audio & Video",
                                icon = Icons.Default.FolderOpen,
                                enabled = !isProbing && !isLoadingSample,
                                onClick = onBrowseFiles,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("browse_documents_button")
                            )

                            SecondaryButton(
                                text = if (isLoadingSample) "Creating..." else "Sample Clip",
                                icon = Icons.Default.PlayCircleOutline,
                                enabled = !isProbing && !isLoadingSample,
                                onClick = onLoadSampleVideo,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("load_sample_button")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SecondaryButton(
                                text = "Record Voice",
                                icon = Icons.Default.Mic,
                                enabled = !isProbing && !isLoadingSample,
                                onClick = onOpenRecorder,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("record_audio_button")
                            )

                            SecondaryButton(
                                text = "Voiceover Duck",
                                icon = Icons.Default.GraphicEq,
                                enabled = !isProbing && !isLoadingSample,
                                onClick = onOpenVoiceoverDuck,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("voiceover_duck_button")
                            )
                        }
                    }
                }
            }

            if (!onboardingDismissed) {
                GroupedCard(modifier = Modifier.testTag("studio_onboarding_card")) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "STUDIO QUICK START",
                                    style = StudioType.sectionLabel,
                                    color = c.accent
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
                                    contentDescription = "Dismiss quick start guide",
                                    tint = c.labelSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        QuickStartActionRow(
                            stepNumber = "1",
                            title = "Try instant conversion with a sample clip",
                            enabled = !isProbing && !isLoadingSample,
                            onClick = onLoadSampleVideo
                        )
                        QuickStartActionRow(
                            stepNumber = "2",
                            title = "Duck background music under live voiceovers",
                            enabled = !isProbing && !isLoadingSample,
                            onClick = onOpenVoiceoverDuck
                        )
                        QuickStartActionRow(
                            stepNumber = "3",
                            title = "Capture a live voice memo directly to Library",
                            enabled = !isProbing && !isLoadingSample,
                            onClick = onOpenRecorder
                        )
                    }
                }
            }

            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DEFAULT OUTPUT FORMAT",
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
    }
}

@Composable
private fun QuickStartActionRow(
    stepNumber: String,
    title: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface.copy(alpha = if (c.isDark) 0.55f else 0.72f))
            .clickable(enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(c.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stepNumber,
                style = StudioType.mono,
                fontWeight = FontWeight.Bold,
                color = c.accent
            )
        }
        Text(
            text = title,
            style = StudioType.footnote,
            color = c.label,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "›",
            style = StudioType.headline,
            color = c.accent
        )
    }
}
