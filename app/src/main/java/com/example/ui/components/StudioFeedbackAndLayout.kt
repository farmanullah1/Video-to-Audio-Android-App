package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AudioRepository
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.Studio
import com.example.ui.theme.StudioType
import com.example.ui.theme.glass

@Composable
fun StudioErrorBanner(
    title: String,
    message: String,
    detail: String? = null,
    onRetry: (() -> Unit)? = null,
    retryLabel: String = "Retry",
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    var expanded by remember(title, message, detail) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glass(Studio.cardShape, accentTint = c.danger)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = c.danger,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = StudioType.subhead,
                    fontWeight = FontWeight.SemiBold,
                    color = c.label
                )
                Text(
                    text = message,
                    style = StudioType.footnote,
                    color = c.labelSecondary
                )
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss error",
                        tint = c.labelSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        AnimatedVisibility(visible = expanded && !detail.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .border(0.75.dp, c.separator, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = detail.orEmpty(),
                    style = StudioType.mono,
                    color = c.labelSecondary
                )
            }
        }

        if (onRetry != null || !detail.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!detail.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .clickable(role = Role.Button) { expanded = !expanded }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = c.label,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (expanded) "Hide Details" else "Details",
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = c.label
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                if (onRetry != null) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(Studio.pill)
                            .background(c.danger)
                            .clickable(role = Role.Button) { onRetry() }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = retryLabel,
                            style = StudioType.caption,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StudioConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDestructive: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = Studio.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surfaceElevated,
        titleContentColor = c.label,
        textContentColor = c.labelSecondary,
        shape = RoundedCornerShape(26.dp),
        title = {
            Text(text = title, style = StudioType.title, color = c.label)
        },
        text = {
            Text(text = message, style = StudioType.body, color = c.labelSecondary)
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (isDestructive) c.danger else c.accent
                )
            ) {
                Text(
                    text = confirmLabel,
                    style = StudioType.headline,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = c.labelSecondary)
            ) {
                Text(text = "Cancel", style = StudioType.subhead)
            }
        }
    )
}

@Composable
fun TextAction(
    text: String,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val c = Studio.colors
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(Studio.pill)
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = StudioType.subhead,
            fontWeight = FontWeight.SemiBold,
            color = if (danger) c.danger else c.accent
        )
    }
}

@Composable
fun SettingsRow(
    title: String,
    value: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val c = Studio.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = StudioType.body,
            color = c.label,
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (value != null) {
            Text(
                text = value,
                style = StudioType.subhead,
                color = c.labelSecondary,
                maxLines = 2,
                textAlign = TextAlign.End,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onClick != null) {
            Text(
                text = "  ›",
                style = StudioType.body,
                color = c.labelTertiary
            )
        }
    }
}

@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    accentTint: Color? = null,
    elevated: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = Studio.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (c.isDark) 6.dp else 2.dp,
                shape = Studio.cardShape,
                spotColor = Color.Black.copy(alpha = if (c.isDark) 0.45f else 0.06f)
            )
            .glass(shape = Studio.cardShape, accentTint = accentTint, elevated = elevated),
        content = content
    )
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(0.75.dp)
            .background(Studio.colors.separator)
    )
}

@Composable
fun SheetDragHandle(modifier: Modifier = Modifier) {
    val c = Studio.colors
    Box(
        modifier = modifier
            .padding(vertical = 10.dp)
            .width(40.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(c.labelTertiary.copy(alpha = 0.45f))
    )
}

/**
 * Determinate when fraction != null, otherwise an honest indeterminate sweep.
 */
@Composable
fun StudioProgress(
    fraction: Float?,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val reduceMotion = LocalReduceMotion.current
    val barBrush = remember(c.accent) {
        Brush.horizontalGradient(
            colors = listOf(c.accent, lerp(c.accent, Color.White, 0.25f))
        )
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(Studio.pill)
            .background(c.separator)
    ) {
        if (fraction != null) {
            val f by animateFloatAsState(
                targetValue = fraction.coerceIn(0f, 1f),
                animationSpec = tween(if (reduceMotion) 0 else 200),
                label = "p"
            )
            Box(
                Modifier
                    .fillMaxWidth(f)
                    .fillMaxHeight()
                    .background(barBrush)
            )
        } else if (reduceMotion) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .background(c.accent.copy(alpha = 0.55f))
            )
        } else {
            val t = rememberInfiniteTransition(label = "ind")
            val x by t.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
                label = "x"
            )
            BoxWithConstraints(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .offset(x = maxWidth * (x * 1.4f - 0.4f))
                        .width(maxWidth * 0.4f)
                        .fillMaxHeight()
                        .background(barBrush)
                )
            }
        }
    }
}

@Composable
fun AlbumCoverArt(
    albumArtUri: String?,
    title: String,
    size: Dp = 48.dp,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val rimBrush = remember(c) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (c.isDark) 0.24f else 0.72f),
                c.separator
            )
        )
    }
    val previewPainter = if (androidx.compose.ui.platform.LocalInspectionMode.current) {
        painterResource(id = R.drawable.img_studio_cover)
    } else {
        null
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val modelData = remember(albumArtUri, context) {
        val data: Any = if (!albumArtUri.isNullOrBlank()) albumArtUri else R.drawable.img_studio_cover
        coil.request.ImageRequest.Builder(context)
            .data(data)
            .crossfade(120)
            .build()
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(c.surfaceElevated)
            .border(0.75.dp, rimBrush, shape),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = modelData,
            contentDescription = if (!albumArtUri.isNullOrBlank()) "$title album artwork" else "$title studio cover",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun SleepTimerChip(
    remainingSeconds: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .glass(CircleShape, accentTint = c.accent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Bedtime,
            contentDescription = "Active sleep timer",
            tint = c.accent,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = AudioRepository.formatDuration(remainingSeconds * 1000L),
            style = StudioType.mono,
            fontWeight = FontWeight.SemiBold,
            color = c.accent
        )
    }
}
