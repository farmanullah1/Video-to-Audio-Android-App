package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.AudioEntity
import com.example.data.AudioRepository
import com.example.domain.AudiogramParticleMath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders individual video frames for [AudiogramVideoExporter] using Android Canvas,
 * supporting waveform bars, ribbons, orbital rings, captions, particles, and watermarks.
 */
internal class AudiogramFrameRenderer(
    context: Context,
    private val width: Int,
    private val height: Int,
    private val record: AudioEntity,
    private val coverBitmap: Bitmap?,
    private val backgroundBitmap: Bitmap?,
    private val waveform: List<Float>,
    private val accentColor: Int,
    private val styleConfig: AudiogramStyleConfig,
    private val chapterMarkers: List<com.example.domain.AudiogramChapterMarker> = emptyList()
) {
    private val theme = styleConfig.theme
    private val baseTypeface: Typeface = run {
        val fontRes = when (styleConfig.fontStyle) {
            AudiogramFontStyle.SANS -> R.font.plus_jakarta_sans
            AudiogramFontStyle.DISPLAY -> R.font.space_grotesk
            AudiogramFontStyle.SERIF -> R.font.playfair_display
            AudiogramFontStyle.MONO -> R.font.jetbrains_mono
        }
        runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull()
            ?: if (styleConfig.fontStyle == AudiogramFontStyle.SERIF) Typeface.SERIF
            else if (styleConfig.fontStyle == AudiogramFontStyle.MONO) Typeface.MONOSPACE
            else Typeface.DEFAULT
    }
    private val boldTypeface: Typeface = Typeface.create(baseTypeface, Typeface.BOLD)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(
                theme.bgTopArgb,
                blendColor(theme.bgMidArgb, accentColor, if (theme.isLightSurface) 0.08f else 0.24f),
                theme.bgBottomArgb
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        alpha = if (theme == AudiogramTheme.NEON_PULSE) 72 else if (theme.isLightSurface) 28 else 46
    }
    private val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.cardArgb
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = if (theme == AudiogramTheme.NEON_PULSE) 3f else 2f
        color = theme.strokeArgb
    }
    private val vinylDiscPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF0E0C0A.toInt()
    }
    private val vinylGroovePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        color = Color.argb(65, 240, 198, 130)
    }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.titleArgb
        textSize = (width * 0.048f).coerceIn(28f, 46f)
        typeface = boldTypeface
        textAlign = Paint.Align.CENTER
    }
    private val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.subtitleArgb
        textSize = (width * 0.028f).coerceIn(18f, 28f)
        typeface = baseTypeface
        textAlign = Paint.Align.CENTER
    }
    private val captionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.captionTextArgb
        textSize = ((width * 0.032f).coerceIn(20f, 32f)) * styleConfig.captionScale.scaleMultiplier
        typeface = boldTypeface
    }
    private val captionPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.captionBoxArgb
    }
    private val watermarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.subtitleArgb
        alpha = if (theme.isLightSurface) 170 else 185
        textSize = (width * 0.024f).coerceIn(15f, 24f)
        typeface = boldTypeface
    }
    private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.subtitleArgb
        textSize = (width * 0.024f).coerceIn(16f, 24f)
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
    }
    private val barActivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        strokeCap = Paint.Cap.ROUND
    }
    private val ribbonStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = accentColor
    }
    private val ribbonGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 14f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = accentColor
        alpha = 65
    }
    private val barInactivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.inactiveWaveArgb
        strokeCap = Paint.Cap.ROUND
    }
    private val progressBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.inactiveWaveArgb
    }

    private val bgDimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb((styleConfig.clampedDimAlpha * 255f).toInt().coerceIn(0, 255), 0, 0, 0)
    }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            width * 0.5f,
            height * 0.5f,
            maxOf(width, height) * 0.72f,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(if (theme.isLightSurface) 36 else 115, 0, 0, 0)
            ),
            floatArrayOf(0.45f, 1.0f),
            Shader.TileMode.CLAMP
        )
    }
    private val fullFrameRect = RectF(0f, 0f, width.toFloat(), height.toFloat())

    fun drawFrame(canvas: Canvas, timeMs: Long, totalDurationMs: Long, caption: String) {
        if (backgroundBitmap != null && !backgroundBitmap.isRecycled) {
            canvas.drawBitmap(backgroundBitmap, null, fullFrameRect, null)
            if (styleConfig.clampedDimAlpha > 0.01f) {
                canvas.drawRect(fullFrameRect, bgDimPaint)
            }
        } else {
            canvas.drawRect(fullFrameRect, bgPaint)
        }
        val progress = (timeMs.toFloat() / totalDurationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        val phaseSec = timeMs / 1000f
        val waveIdx = (progress * waveform.lastIndex).toInt().coerceIn(0, waveform.lastIndex)
        val frameEnergy = waveform[waveIdx].coerceIn(0.1f, 1f)

        if (styleConfig.showVignette) {
            canvas.drawRect(fullFrameRect, vignettePaint)
        }

        if (styleConfig.showParticles) {
            val particles = AudiogramParticleMath.computeParticles(
                count = 24,
                timeSec = phaseSec,
                audioEnergy = frameEnergy
            )
            val baseMin = minOf(width, height).toFloat()
            particles.forEachIndexed { idx, p ->
                particlePaint.color = if (idx % 3 == 0) accentColor else theme.titleArgb
                particlePaint.alpha = (p.alpha * (if (theme.isLightSurface) 150f else 220f)).toInt().coerceIn(10, 200)
                canvas.drawCircle(
                    p.xFraction * width,
                    p.yFraction * height,
                    p.radiusFraction * baseMin,
                    particlePaint
                )
            }
        }

        val pad = width * 0.08f
        val cardRect = RectF(pad, height * 0.08f, width - pad, height * 0.92f)
        if (styleConfig.showRadialGlow) {
            val glowRadius = minOf(width, height) * (0.30f + frameEnergy * 0.10f)
            val glowAlpha = ((if (theme == AudiogramTheme.NEON_PULSE) 92f else if (theme.isLightSurface) 34f else 62f) *
                (0.75f + frameEnergy * 0.5f)).toInt().coerceIn(18, 130)
            glowPaint.shader = RadialGradient(
                width * 0.5f,
                height * 0.34f,
                glowRadius,
                intArrayOf(
                    Color.argb(glowAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
                    Color.TRANSPARENT
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(width * 0.5f, height * 0.34f, glowRadius, glowPaint)
        }
        canvas.drawRoundRect(cardRect, 42f, 42f, cardPaint)
        canvas.drawRoundRect(cardRect, 42f, 42f, borderPaint)

        val isCircularArt = theme == AudiogramTheme.STUDIO_VINYL || styleConfig.waveStyle == AudiogramWaveStyle.RING
        val isSplitLayout = styleConfig.frameLayout == AudiogramFrameLayout.EDITORIAL_SPLIT
        val artSize = minOf(width, height) * when {
            isSplitLayout && height > width -> 0.25f
            isSplitLayout -> 0.26f
            height > width -> 0.32f
            else -> 0.28f
        }
        val artLeft = if (isSplitLayout) cardRect.left + 44f else (width - artSize) / 2f
        val artTop = cardRect.top + cardRect.height() * (if (isSplitLayout) 0.14f else 0.08f)
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)
        val artCenterX = artRect.centerX()
        val artCenterY = artRect.centerY()

        if (styleConfig.waveStyle == AudiogramWaveStyle.RING) {
            val spokeCount = 48
            val innerR = artSize * 0.54f
            val maxSpoke = minOf(cardRect.width(), cardRect.height()) * 0.085f
            for (i in 0 until spokeCount) {
                val angle = ((i.toFloat() / spokeCount) * 2.0 * PI) - PI / 2.0
                val base = waveform[(i * waveform.size / spokeCount).coerceIn(0, waveform.lastIndex)]
                val pulse = 0.72f + 0.34f * abs(sin(phaseSec * 5.4f + i * 0.42f)).toFloat()
                val spokeLen = (base * pulse * maxSpoke).coerceIn(8f, maxSpoke)
                val sx = artCenterX + (cos(angle) * innerR).toFloat()
                val sy = artCenterY + (sin(angle) * innerR).toFloat()
                val ex = artCenterX + (cos(angle) * (innerR + spokeLen)).toFloat()
                val ey = artCenterY + (sin(angle) * (innerR + spokeLen)).toFloat()
                val isPlayed = (i.toFloat() / spokeCount) <= progress
                val paint = if (isPlayed) barActivePaint else barInactivePaint
                paint.strokeWidth = 5f
                canvas.drawLine(sx, sy, ex, ey, paint)
            }
        }

        if (theme == AudiogramTheme.STUDIO_VINYL) {
            val vinylRadius = artSize * 0.58f
            canvas.drawCircle(artCenterX, artCenterY, vinylRadius, vinylDiscPaint)
            canvas.drawCircle(artCenterX, artCenterY, vinylRadius * 0.92f, vinylGroovePaint)
            canvas.drawCircle(artCenterX, artCenterY, vinylRadius * 0.80f, vinylGroovePaint)
        }

        val cornerRad = if (isCircularArt) artSize / 2f else 28f
        if (coverBitmap != null) {
            canvas.save()
            val path = Path().apply {
                addRoundRect(artRect, cornerRad, cornerRad, Path.Direction.CW)
            }
            canvas.clipPath(path)
            canvas.drawBitmap(coverBitmap, null, artRect, null)
            canvas.restore()
        } else {
            canvas.drawRoundRect(artRect, cornerRad, cornerRad, barActivePaint)
        }

        val cleanTitle = if (record.title.length > 34) record.title.take(32) + "..." else record.title
        val artistLine = listOf(record.artist, record.format.uppercase()).filter { it.isNotBlank() }.joinToString(" • ")
        if (isSplitLayout) {
            val textX = artRect.right + 36f
            val prevTitleAlign = titlePaint.textAlign
            val prevSubAlign = subtitlePaint.textAlign
            titlePaint.textAlign = Paint.Align.LEFT
            subtitlePaint.textAlign = Paint.Align.LEFT
            val splitTitleY = artRect.centerY() - subtitlePaint.textSize * 0.2f
            canvas.drawText(cleanTitle, textX, splitTitleY, titlePaint)
            canvas.drawText(artistLine, textX, splitTitleY + subtitlePaint.textSize * 1.45f, subtitlePaint)
            titlePaint.textAlign = prevTitleAlign
            subtitlePaint.textAlign = prevSubAlign
        } else {
            val titleY = artRect.bottom + height * (if (styleConfig.waveStyle == AudiogramWaveStyle.RING) 0.075f else 0.055f)
            canvas.drawText(cleanTitle, width / 2f, titleY, titlePaint)
            canvas.drawText(artistLine, width / 2f, titleY + subtitlePaint.textSize * 1.4f, subtitlePaint)
        }

        val waveLeft = cardRect.left + 44f
        val waveRight = cardRect.right - 44f
        val waveCenterY = cardRect.top + cardRect.height() * 0.69f
        val maxBarH = cardRect.height() * 0.15f

        when (styleConfig.waveStyle) {
            AudiogramWaveStyle.BARS -> {
                val barCount = 36
                val slotW = (waveRight - waveLeft) / barCount
                val barW = slotW * 0.56f
                for (i in 0 until barCount) {
                    val base = waveform[(i * waveform.size / barCount).coerceIn(0, waveform.lastIndex)]
                    val pulse = 0.78f + 0.28f * abs(sin(phaseSec * 5.2f + i * 0.45f)).toFloat()
                    val h = (base * pulse * maxBarH).coerceIn(10f, maxBarH)
                    val cx = waveLeft + i * slotW + slotW / 2f
                    val isPlayed = (i.toFloat() / barCount) <= progress
                    val rect = RectF(cx - barW / 2f, waveCenterY - h / 2f, cx + barW / 2f, waveCenterY + h / 2f)
                    canvas.drawRoundRect(rect, barW / 2f, barW / 2f, if (isPlayed) barActivePaint else barInactivePaint)
                }
            }
            AudiogramWaveStyle.WAVE -> {
                val sampleCount = 56
                val stepW = (waveRight - waveLeft) / (sampleCount - 1).coerceAtLeast(1)
                val wavePath = Path()
                for (i in 0 until sampleCount) {
                    val base = waveform[(i * waveform.size / sampleCount).coerceIn(0, waveform.lastIndex)]
                    val env = sin((i.toFloat() / (sampleCount - 1)) * PI).toFloat().coerceAtLeast(0.18f)
                    val sign = if (i % 2 == 0) 1f else -1f
                    val pulse = 0.75f + 0.35f * sin(phaseSec * 6.0f + i * 0.5f).toFloat()
                    val y = waveCenterY + sign * base * env * pulse * (maxBarH * 0.65f)
                    val x = waveLeft + i * stepW
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                canvas.drawPath(wavePath, ribbonGlowPaint)
                canvas.drawPath(wavePath, ribbonStrokePaint)
            }
            AudiogramWaveStyle.RING -> {
                val baselineRect = RectF(waveLeft, waveCenterY - 2f, waveRight, waveCenterY + 2f)
                canvas.drawRoundRect(baselineRect, 2f, 2f, barInactivePaint)
            }
        }

        val progY = cardRect.bottom - 52f
        if (caption.isNotBlank()) {
            val maxTextW = (cardRect.width() - 96f).toInt().coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(caption, 0, caption.length, captionPaint, maxTextW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()
            val textHeight = layout.height.toFloat()
            val boxY = when (styleConfig.captionPosition) {
                AudiogramCaptionPosition.CENTER -> waveCenterY - textHeight * 0.5f
                AudiogramCaptionPosition.BOTTOM -> (progY - textHeight - 44f).coerceAtLeast(waveCenterY + maxBarH * 0.45f)
            }
            val pillRect = RectF(
                cardRect.left + 32f,
                boxY - 12f,
                cardRect.right - 32f,
                boxY + textHeight + 12f
            )
            canvas.drawRoundRect(pillRect, 20f, 20f, captionPillPaint)
            canvas.save()
            canvas.translate(cardRect.left + 48f, boxY)
            layout.draw(canvas)
            canvas.restore()
        }

        val progRect = RectF(waveLeft, progY, waveRight, progY + 8f)
        canvas.drawRoundRect(progRect, 4f, 4f, progressBgPaint)
        val fillRect = RectF(waveLeft, progY, waveLeft + (waveRight - waveLeft) * progress, progY + 8f)
        canvas.drawRoundRect(fillRect, 4f, 4f, barActivePaint)

        val timeLabel = "${AudioRepository.formatDuration(timeMs)} / ${AudioRepository.formatDuration(totalDurationMs)}"
        canvas.drawText(timeLabel, width / 2f, progY - 16f, timePaint)

        if (styleConfig.showWatermark && styleConfig.sanitizedWatermark.isNotEmpty()) {
            val wm = styleConfig.sanitizedWatermark
            when (styleConfig.watermarkPosition) {
                AudiogramWatermarkPosition.TOP_END -> {
                    watermarkPaint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(wm, cardRect.right - 28f, cardRect.top + 38f, watermarkPaint)
                }
                AudiogramWatermarkPosition.BOTTOM_CENTER -> {
                    watermarkPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(wm, width / 2f, cardRect.bottom - 18f, watermarkPaint)
                }
            }
        }
        val activeChapter = com.example.domain.AudiogramChapterTimeline.resolveAt(chapterMarkers, timeMs)
        if (activeChapter != null && activeChapter.crossfadeAlpha > 0.05f) {
            val chLabel = "${activeChapter.chapterIndex}/${activeChapter.totalChapters} · ${activeChapter.activeTitle.take(28)}"
            val savedAlign = watermarkPaint.textAlign
            val savedAlpha = watermarkPaint.alpha
            watermarkPaint.textAlign = Paint.Align.LEFT
            watermarkPaint.alpha = (230f * activeChapter.crossfadeAlpha).toInt().coerceIn(0, 255)
            val textW = watermarkPaint.measureText(chLabel)
            val pillLeft = cardRect.left + 26f
            val pillTop = cardRect.top + 18f
            val pillRect = RectF(pillLeft, pillTop, pillLeft + textW + 28f, pillTop + 34f)
            val savedPillAlpha = captionPillPaint.alpha
            captionPillPaint.alpha = (200f * activeChapter.crossfadeAlpha).toInt().coerceIn(0, 220)
            canvas.drawRoundRect(pillRect, 17f, 17f, captionPillPaint)
            captionPillPaint.alpha = savedPillAlpha
            canvas.drawText(chLabel, pillLeft + 14f, pillTop + 23f, watermarkPaint)
            watermarkPaint.textAlign = savedAlign
            watermarkPaint.alpha = savedAlpha
        }
        if (styleConfig.showFilmGrain) {
            val specks = AudiogramGrainPattern.sampleSpecks(count = 240, seed = 7331)
            specks.forEach { sp ->
                particlePaint.color = if (sp.isBright) Color.WHITE else Color.BLACK
                particlePaint.alpha = (sp.alpha * 255f * (if (theme.isLightSurface) 0.9f else 1.4f)).toInt().coerceIn(4, 34)
                val gx = sp.xFraction * width
                val gy = sp.yFraction * height
                canvas.drawRect(gx, gy, gx + 3f, gy + 3f, particlePaint)
            }
        }
    }

    private fun blendColor(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        return Color.rgb(
            (Color.red(c1) * inv + Color.red(c2) * ratio).toInt().coerceIn(0, 255),
            (Color.green(c1) * inv + Color.green(c2) * ratio).toInt().coerceIn(0, 255),
            (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt().coerceIn(0, 255)
        )
    }
}
