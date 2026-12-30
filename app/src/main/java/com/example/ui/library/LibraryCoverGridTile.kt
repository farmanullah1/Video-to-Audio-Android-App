package com.example.ui.library

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.domain.AudioQualityScorer
import com.example.domain.AudioQualityTier
import com.example.ui.components.AnimatedPlayingEqualizerBars
import com.example.ui.components.GroupedCard
import com.example.ui.components.StudioProgress
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import java.io.File

@Composable
internal fun LibraryCoverGridTile(
    record: AudioEntity,
    isThisCurrent: Boolean,
    isThisPlaying: Boolean,
    playbackProgress: Float,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isDetailFocused: Boolean,
    onCardClick: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "grid_tile_scale"
    )
    val badgeShape = remember { RoundedCornerShape(6.dp) }
    val artShape = remember { RoundedCornerShape(14.dp) }
    val quality = remember(record.id, record.format, record.sampleRateHz, record.bitrateKbps, record.channels, record.waveformPoints) {
        AudioQualityScorer.analyzeTrack(record)
    }
    val context = LocalContext.current
    val previewPainter = if (LocalInspectionMode.current) painterResource(R.drawable.img_studio_cover) else null
    val artModel = remember(context, record.albumArtUri) {
        val data: Any = when {
            !record.albumArtUri.isNullOrBlank() && record.albumArtUri.startsWith("/") -> File(record.albumArtUri)
            !record.albumArtUri.isNullOrBlank() -> record.albumArtUri
            else -> R.drawable.img_studio_cover
        }
        ImageRequest.Builder(context)
            .data(data)
            .crossfade(160)
            .error(R.drawable.img_studio_cover)
            .fallback(R.drawable.img_studio_cover)
            .build()
    }

    GroupedCard(
        accentTint = if (isThisCurrent) c.accent else null,
        elevated = isThisCurrent,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isDetailFocused) Modifier.border(1.5.dp, c.accent, Studio.cardShape) else Modifier
            )
            .semantics {
                contentDescription = "${record.title}, ${record.format.uppercase()}, ${AudioRepository.formatDuration(record.durationMs)}"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onCardClick
            )
            .testTag("library_grid_tile_${record.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(artShape)
                    .background(c.surfaceHighlight)
                    .border(0.65.dp, c.glassStroke, artShape)
            ) {
                AsyncImage(
                    model = artModel,
                    contentDescription = "${record.title} cover artwork",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.08f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.48f)
                                )
                            )
                        )
                )

                // Top-left format / fidelity pill
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(badgeShape)
                            .background(Color.Black.copy(alpha = 0.54f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (quality.tier == AudioQualityTier.HI_RES || quality.tier == AudioQualityTier.LOSSLESS) {
                                quality.tier.label.uppercase()
                            } else {
                                record.format.uppercase()
                            },
                            style = StudioType.mono,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (quality.tier == AudioQualityTier.HI_RES || quality.tier == AudioQualityTier.LOSSLESS) {
                                c.accent
                            } else {
                                Color.White
                            }
                        )
                    }
                }

                // Top-right favorite or selection indicator
                if (isSelectionMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = if (isSelected) "Selected" else "Not selected",
                        tint = if (isSelected) c.accent else Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .size(22.dp)
                    )
                } else if (record.favorite) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Favorite",
                        tint = c.danger,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .size(16.dp)
                    )
                }

                // Bottom-left duration pill
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(7.dp)
                        .clip(badgeShape)
                        .background(Color.Black.copy(alpha = 0.56f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = AudioRepository.formatDuration(record.durationMs),
                        style = StudioType.mono,
                        fontSize = 9.sp,
                        color = Color.White
                    )
                }

                // Bottom-right 48.dp touch-target play/pause overlay
                if (!isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(48.dp)
                            .clickable(role = Role.Button, onClick = onTogglePlay)
                            .testTag("library_grid_play_${record.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (isThisPlaying) c.accent else Color.Black.copy(alpha = 0.62f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isThisPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isThisPlaying) "Pause ${record.title}" else "Play ${record.title}",
                                tint = if (isThisPlaying) Studio.onAccent else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isThisCurrent) {
                        AnimatedPlayingEqualizerBars(
                            isPlaying = isThisPlaying,
                            tint = c.accent,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        text = record.title,
                        style = StudioType.subhead,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isThisCurrent) c.accent else c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Text(
                    text = quality.shortSpec.ifBlank { record.artist.ifBlank { record.format.uppercase() } },
                    style = StudioType.caption,
                    color = c.labelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isThisCurrent && playbackProgress > 0f) {
                StudioProgress(fraction = playbackProgress)
            }
        }
    }
}
