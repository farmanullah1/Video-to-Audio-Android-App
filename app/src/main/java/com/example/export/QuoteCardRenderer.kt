package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.QuoteCardAspect
import com.example.domain.QuoteCardTheme
import java.io.File
import java.io.FileOutputStream

/**
 * Renders editorial lyric & transcript Quote Card PNG images completely on-device.
 */
object QuoteCardRenderer {
    fun renderToPng(
        context: Context,
        quoteText: String,
        trackTitle: String,
        artistName: String,
        theme: QuoteCardTheme,
        aspect: QuoteCardAspect
    ): Result<File> = runCatching {
        val w = aspect.width
        val h = aspect.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                theme.bgTopArgb,
                theme.bgBottomArgb,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Ambient radial accent glow
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.25f, h * 0.2f, minOf(w, h) * 0.72f,
                Color.argb(if (theme.isLight) 28 else 56, Color.red(theme.accentArgb), Color.green(theme.accentArgb), Color.blue(theme.accentArgb)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), glowPaint)

        // Inner editorial frame card
        val pad = w * 0.085f
        val topPad = h * 0.12f
        val cardRect = RectF(pad, topPad, w - pad, h - topPad)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (theme.isLight) 0xCCFFFFFF.toInt() else 0x33FFFFFF
            alpha = if (theme.isLight) 195 else 24
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = theme.accentArgb
            alpha = if (theme.isLight) 85 else 110
        }
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)
        canvas.drawRoundRect(cardRect, 48f, 48f, borderPaint)

        val serif = runCatching { ResourcesCompat.getFont(context, R.font.playfair_display) }.getOrNull() ?: Typeface.SERIF
        val sans = runCatching { ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) }.getOrNull() ?: Typeface.SANS_SERIF
        val mono = runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull() ?: Typeface.MONOSPACE

        val quoteMarkPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.accentArgb
            typeface = serif
            textSize = 180f
        }
        canvas.drawText("“", cardRect.left + 64f, cardRect.top + 170f, quoteMarkPaint)

        val bodyText = quoteText.trim().ifBlank { "Pure sound, crafted on-device." }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textArgb
            typeface = serif
            textSize = when {
                bodyText.length > 140 -> 50f
                bodyText.length > 80 -> 60f
                else -> 72f
            }
        }
        val maxTextW = (cardRect.width() - 144f).toInt().coerceAtLeast(300)
        val layout = StaticLayout.Builder.obtain(bodyText, 0, bodyText.length, textPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(12f, 1.12f)
            .build()
        val textY = cardRect.centerY() - layout.height * 0.52f
        canvas.save()
        canvas.translate(cardRect.left + 72f, textY.coerceAtLeast(cardRect.top + 200f))
        layout.draw(canvas)
        canvas.restore()

        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.metaArgb
            typeface = sans
            textSize = 34f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textArgb
            typeface = Typeface.create(sans, Typeface.BOLD)
            textSize = 38f
        }
        val tagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.accentArgb
            typeface = mono
            textSize = 26f
        }

        val ruleY = cardRect.bottom - 180f
        canvas.drawLine(cardRect.left + 72f, ruleY, cardRect.left + 210f, ruleY, borderPaint)
        canvas.drawText(trackTitle.ifBlank { "Audio Note" }.take(34), cardRect.left + 72f, ruleY + 58f, titlePaint)
        canvas.drawText(artistName.ifBlank { "AuraExtract Studio" }.take(36), cardRect.left + 72f, ruleY + 106f, metaPaint)
        canvas.drawText("AURAEXTRACT", cardRect.right - 250f, cardRect.bottom - 52f, tagPaint)

        val dir = File(context.cacheDir, "quote_cards").apply { mkdirs() }
        val outFile = File(dir, "quote_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 96, fos)
        }
        bmp.recycle()
        outFile
    }
}
