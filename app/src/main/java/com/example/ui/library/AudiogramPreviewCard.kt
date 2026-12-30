package com.example.ui.library

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.export.AudiogramAspect
import com.example.export.AudiogramBackgroundHelper
import com.example.export.AudiogramBackgroundMode
import com.example.export.AudiogramCaptionPosition
import com.example.export.AudiogramFontStyle
import com.example.export.AudiogramFrameLayout
import com.example.export.AudiogramGrainPattern
import com.example.export.AudiogramStyleConfig
import com.example.export.AudiogramTheme
import com.example.export.AudiogramWatermarkPosition
import com.example.export.AudiogramWaveStyle
import com.example.text.SrtCodec
import com.example.ui.components.AlbumCoverArt
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.StudioType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun audiogramFontFamily(fontStyle: AudiogramFontStyle): FontFamily = when (fontStyle) {
    AudiogramFontStyle.SANS -> FontFamily(Font(R.font.plus_jakarta_sans))
    AudiogramFontStyle.DISPLAY -> FontFamily(Font(R.font.space_grotesk))
    AudiogramFontStyle.SERIF -> FontFamily(Font(R.font.playfair_display))
    AudiogramFontStyle.MONO -> FontFamily(Font(R.font.jetbrains_mono))
}

@Composable
internal fun AudiogramPreviewCard(
    record: AudioEntity,
    aspect: AudiogramAspect,
    includeCaptions: Boolean,
    styleConfig: AudiogramStyleConfig,
    accentColor: Color,
    chapterMarkers: List<com.example.domain.AudiogramChapterMarker> = emptyList()
) {
    val theme = styleConfig.theme
    val brandFont = remember(styleConfig.fontStyle) { audiogramFontFamily(styleConfig.fontStyle) }
    val sampleCaption = remember(record.transcriptText) {
        if (record.transcriptText.isBlank()) {
            "Timed studio captions preview"
        } else {
            SrtCodec.parse(record.transcriptText).firstOrNull()?.text ?: "Timed studio captions preview"
        }
    }
    val waveform = remember(record.waveformList) {
        record.waveformList.ifEmpty { List(32) { i -> 0.3f + 0.55f * kotlin.math.abs(sin(i * 0.5f)) } }
    }
    val ratio = (aspect.width.toFloat() / aspect.height.toFloat()).coerceIn(0.5625f, 1.78f)
    val maxPreviewHeight = when (aspect) {
        AudiogramAspect.PORTRAIT_9_16 -> 210.dp
        AudiogramAspect.SQUARE_1_1 -> 196.dp
        AudiogramAspect.LANDSCAPE_16_9 -> 170.dp
    }

    val context = LocalContext.current
    var previewBgBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(
        record.id,
        record.albumArtUri,
        styleConfig.backgroundMode,
        styleConfig.backgroundImagePath,
        styleConfig.clampedBlurRadius,
        aspect
    ) {
        if (styleConfig.backgroundMode == AudiogramBackgroundMode.THEME) {
            previewBgBitmap = null
        } else {
            val previewW = (aspect.width / 2).coerceIn(240, 480)
            val previewH = (aspect.height / 2).coerceIn(240, 480)
            previewBgBitmap = withContext(Dispatchers.IO) {
                AudiogramBackgroundHelper.loadBackgroundBitmap(context, record, styleConfig, previewW, previewH)
            }
        }
    }

    val reduceMotion = LocalReduceMotion.current
    var previewTimeSec by remember { mutableFloatStateOf(1.6f) }
    val shouldAnimateAtmosphere = !reduceMotion && (styleConfig.showParticles || styleConfig.showRadialGlow)
    LaunchedEffect(shouldAnimateAtmosphere) {
        if (!shouldAnimateAtmosphere) {
            previewTimeSec = 1.6f
            return@LaunchedEffect
        }
        var lastMs = 0L
        while (isActive) {
            withFrameMillis { nowMs ->
                val dt = if (lastMs == 0L) 0.016f else ((nowMs - lastMs).coerceIn(1L, 64L) / 1000f)
                lastMs = nowMs
                previewTimeSec = (previewTimeSec + dt) % 60f
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("audiogram_live_preview"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .heightIn(max = maxPreviewHeight)
                .widthIn(max = 320.dp)
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(theme.bgTopArgb),
                            Color(theme.bgMidArgb),
                            Color(theme.bgBottomArgb)
                        )
                    )
                )
                .border(1.dp, Color(theme.strokeArgb), RoundedCornerShape(18.dp))
        ) {
            val bg = previewBgBitmap
            if (bg != null && !bg.isRecycled) {
                Image(
                    bitmap = bg.asImageBitmap(),
                    contentDescription = "Audiogram background preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (styleConfig.clampedDimAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = styleConfig.clampedDimAlpha))
                    )
                }
            }
            if (styleConfig.showVignette || styleConfig.showParticles || styleConfig.showRadialGlow || styleConfig.showFilmGrain) {
                val grainSpecks = remember { AudiogramGrainPattern.sampleSpecks(count = 160, seed = 7331) }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (styleConfig.showVignette) {
                        drawRect(
                            brush = Brush.radialGradient(
                                0.45f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = if (theme.isLightSurface) 0.14f else 0.44f),
                                center = center,
                                radius = size.maxDimension * 0.72f
                            )
                        )
                    }
                    if (styleConfig.showParticles) {
                        val energy = 0.45f + 0.25f * sin(previewTimeSec * 2.2f)
                        val particles = com.example.domain.AudiogramParticleMath.computeParticles(
                            count = 18,
                            timeSec = previewTimeSec,
                            audioEnergy = energy
                        )
                        val minD = size.minDimension
                        particles.forEachIndexed { idx, p ->
                            val pColor = if (idx % 3 == 0) accentColor else Color(theme.titleArgb)
                            drawCircle(
                                color = pColor.copy(alpha = (p.alpha * 0.9f).coerceIn(0.08f, 0.65f)),
                                radius = p.radiusFraction * minD,
                                center = Offset(p.xFraction * size.width, p.yFraction * size.height)
                            )
                        }
                    }
                    if (styleConfig.showRadialGlow) {
                        val glowPulse = 0.92f + 0.14f * sin(previewTimeSec * 2.2f)
                        val glowR = size.minDimension * 0.40f * glowPulse
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = if (theme == AudiogramTheme.NEON_PULSE) 0.34f else if (theme.isLightSurface) 0.12f else 0.24f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.34f),
                                radius = glowR
                            ),
                            radius = glowR,
                            center = Offset(size.width * 0.5f, size.height * 0.34f)
                        )
                    }
                    if (styleConfig.showFilmGrain) {
                        grainSpecks.forEach { sp ->
                            val col = if (sp.isBright) Color.White else Color.Black
                            drawRect(
                                color = col.copy(alpha = if (theme.isLightSurface) sp.alpha * 0.9f else sp.alpha * 1.4f),
                                topLeft = Offset(sp.xFraction * size.width, sp.yFraction * size.height),
                                size = Size(1.8f, 1.8f)
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(theme.cardArgb))
                    .border(0.75.dp, Color(theme.strokeArgb), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                if (styleConfig.showWatermark &&
                    styleConfig.sanitizedWatermark.isNotEmpty() &&
                    styleConfig.watermarkPosition == AudiogramWatermarkPosition.TOP_END
                ) {
                    Text(
                        text = styleConfig.sanitizedWatermark,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = brandFont,
                        color = Color(theme.subtitleArgb).copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.TopEnd)
                    )
                }

                val activeChapter = remember(chapterMarkers, previewTimeSec, record.durationMs) {
                    if (chapterMarkers.isEmpty()) null
                    else {
                        val previewPosMs = ((previewTimeSec / 12f) % 1f * record.durationMs.coerceAtLeast(10_000L)).toLong()
                        com.example.domain.AudiogramChapterTimeline.resolveAt(chapterMarkers, previewPosMs)
                    }
                }
                if (activeChapter != null && activeChapter.crossfadeAlpha > 0.05f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(theme.captionBoxArgb).copy(alpha = (0.85f * activeChapter.crossfadeAlpha)))
                            .border(0.6.dp, accentColor.copy(alpha = 0.45f * activeChapter.crossfadeAlpha), RoundedCornerShape(999.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                            .testTag("audiogram_chapter_badge")
                    ) {
                        Text(
                            text = "${activeChapter.chapterIndex}/${activeChapter.totalChapters} · ${activeChapter.activeTitle}",
                            fontSize = 7.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = brandFont,
                            color = Color(theme.captionTextArgb).copy(alpha = activeChapter.crossfadeAlpha),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (styleConfig.frameLayout == AudiogramFrameLayout.EDITORIAL_SPLIT) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .border(0.85.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                    .padding(2.dp)
                            ) {
                                AlbumCoverArt(
                                    albumArtUri = record.albumArtUri,
                                    title = record.title,
                                    size = 52.dp,
                                    cornerRadius = 8.dp
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "FEATURED AUDIO",
                                    fontSize = 7.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = brandFont,
                                    color = accentColor,
                                    maxLines = 1
                                )
                                Text(
                                    text = record.title,
                                    style = StudioType.footnote,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = brandFont,
                                    color = Color(theme.titleArgb),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${record.artist} • ${AudioRepository.formatDuration(minOf(record.durationMs, 180_000L))}",
                                    style = StudioType.caption,
                                    fontSize = 8.sp,
                                    fontFamily = brandFont,
                                    color = Color(theme.subtitleArgb),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val count = 24
                                val slotW = size.width / count
                                val barW = slotW * 0.52f
                                for (i in 0 until count) {
                                    val amp = waveform[(i * waveform.size / count).coerceIn(0, waveform.lastIndex)]
                                    val h = (amp * size.height).coerceIn(3.dp.toPx(), size.height)
                                    drawRoundRect(
                                        color = if (i < count / 2) accentColor else Color(theme.inactiveWaveArgb),
                                        topLeft = Offset(i * slotW + (slotW - barW) / 2f, (size.height - h) / 2f),
                                        size = Size(barW, h),
                                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                    )
                                }
                            }
                        }

                        if (includeCaptions) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(theme.captionBoxArgb))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = sampleCaption,
                                    fontSize = (9f * styleConfig.captionScale.scaleMultiplier).sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = brandFont,
                                    color = Color(theme.captionTextArgb),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else if (styleConfig.showWatermark &&
                            styleConfig.sanitizedWatermark.isNotEmpty() &&
                            styleConfig.watermarkPosition == AudiogramWatermarkPosition.BOTTOM_CENTER
                        ) {
                            Text(
                                text = styleConfig.sanitizedWatermark,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = brandFont,
                                color = Color(theme.subtitleArgb).copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (styleConfig.waveStyle == AudiogramWaveStyle.RING) {
                            Canvas(modifier = Modifier.size(64.dp)) {
                                val spokeCount = 24
                                val inner = size.minDimension * 0.35f
                                val maxLen = size.minDimension * 0.14f
                                for (i in 0 until spokeCount) {
                                    val angle = (i.toFloat() / spokeCount) * 2.0 * PI - PI / 2.0
                                    val amp = waveform[(i * waveform.size / spokeCount).coerceIn(0, waveform.lastIndex)]
                                    val len = (amp * maxLen).coerceAtLeast(3.dp.toPx())
                                    val start = Offset(
                                        center.x + (cos(angle) * inner).toFloat(),
                                        center.y + (sin(angle) * inner).toFloat()
                                    )
                                    val end = Offset(
                                        center.x + (cos(angle) * (inner + len)).toFloat(),
                                        center.y + (sin(angle) * (inner + len)).toFloat()
                                    )
                                    drawLine(
                                        color = if (i < spokeCount / 2) accentColor else Color(theme.inactiveWaveArgb),
                                        start = start,
                                        end = end,
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }
                        AlbumCoverArt(
                            albumArtUri = record.albumArtUri,
                            title = record.title,
                            size = 44.dp,
                            cornerRadius = if (theme == AudiogramTheme.STUDIO_VINYL || styleConfig.waveStyle == AudiogramWaveStyle.RING) 22.dp else 10.dp
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = record.title,
                            style = StudioType.footnote,
                            fontWeight = FontWeight.Bold,
                            fontFamily = brandFont,
                            color = Color(theme.titleArgb),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${record.artist} • ${AudioRepository.formatDuration(minOf(record.durationMs, 180_000L))}",
                            style = StudioType.caption,
                            fontSize = 9.sp,
                            fontFamily = brandFont,
                            color = Color(theme.subtitleArgb),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            when (styleConfig.waveStyle) {
                                AudiogramWaveStyle.BARS -> {
                                    val count = 24
                                    val slotW = size.width / count
                                    val barW = slotW * 0.56f
                                    for (i in 0 until count) {
                                        val amp = waveform[(i * waveform.size / count).coerceIn(0, waveform.lastIndex)]
                                        val h = (amp * size.height).coerceIn(3.dp.toPx(), size.height)
                                        drawRoundRect(
                                            color = if (i < count / 2) accentColor else Color(theme.inactiveWaveArgb),
                                            topLeft = Offset(i * slotW + (slotW - barW) / 2f, (size.height - h) / 2f),
                                            size = Size(barW, h),
                                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                        )
                                    }
                                }
                                AudiogramWaveStyle.WAVE -> {
                                    val pts = 32
                                    val step = size.width / (pts - 1).coerceAtLeast(1)
                                    val path = Path()
                                    for (i in 0 until pts) {
                                        val amp = waveform[(i * waveform.size / pts).coerceIn(0, waveform.lastIndex)]
                                        val sign = if (i % 2 == 0) 1f else -1f
                                        val y = center.y + sign * amp * (size.height * 0.42f)
                                        val x = i * step
                                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = path,
                                        color = accentColor,
                                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }
                                AudiogramWaveStyle.RING -> {
                                    drawLine(
                                        color = Color(theme.inactiveWaveArgb),
                                        start = Offset(0f, center.y),
                                        end = Offset(size.width, center.y),
                                        strokeWidth = 1.5.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        }

                        if (includeCaptions && styleConfig.captionPosition == AudiogramCaptionPosition.CENTER) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(theme.captionBoxArgb))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = sampleCaption,
                                    fontSize = (9f * styleConfig.captionScale.scaleMultiplier).sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = brandFont,
                                    color = Color(theme.captionTextArgb),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (includeCaptions && styleConfig.captionPosition == AudiogramCaptionPosition.BOTTOM) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(theme.captionBoxArgb))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = sampleCaption,
                                    fontSize = (9f * styleConfig.captionScale.scaleMultiplier).sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = brandFont,
                                    color = Color(theme.captionTextArgb),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else if (styleConfig.showWatermark &&
                            styleConfig.sanitizedWatermark.isNotEmpty() &&
                            styleConfig.watermarkPosition == AudiogramWatermarkPosition.BOTTOM_CENTER
                        ) {
                            Text(
                                text = styleConfig.sanitizedWatermark,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = brandFont,
                                color = Color(theme.subtitleArgb).copy(alpha = 0.78f),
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
