package com.example.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader

enum class CoverAspectPreset(val label: String, val ratio: Float) {
    SQUARE_1_1("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    WIDE_16_9("16:9", 16f / 9f)
}

enum class CoverFilterPreset(
    val label: String,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val warmth: Float,
    val vignette: Float
) {
    ORIGINAL("Original", 0f, 1f, 1f, 0f, 0f),
    NOIR_VINYL("Noir Vinyl", -0.05f, 1.28f, 0.0f, 0f, 0.45f),
    WARM_ANALOG("Warm Analog", 0.03f, 1.08f, 1.12f, 0.35f, 0.25f),
    COBALT_NEON("Cobalt Neon", 0.02f, 1.22f, 1.32f, -0.35f, 0.30f),
    MATTE_FILM("Matte Film", 0.06f, 0.88f, 0.82f, 0.12f, 0.22f)
}

data class CoverEditParams(
    val aspect: CoverAspectPreset = CoverAspectPreset.SQUARE_1_1,
    val zoom: Float = 1f,
    val panX: Float = 0f, // -1f..1f
    val panY: Float = 0f, // -1f..1f
    val rotationQuarters: Int = 0, // 0..3
    val flipHorizontal: Boolean = false,
    val brightness: Float = 0f,   // -0.4f..0.4f
    val contrast: Float = 1f,     // 0.6f..1.6f
    val saturation: Float = 1f,   // 0f..1.8f
    val warmth: Float = 0f,       // -0.5f..0.5f
    val vignette: Float = 0f,     // 0f..0.75f
    val preset: CoverFilterPreset = CoverFilterPreset.ORIGINAL
) {
    val clampedZoom: Float get() = zoom.coerceIn(1f, 3f)
    val clampedPanX: Float get() = panX.coerceIn(-1f, 1f)
    val clampedPanY: Float get() = panY.coerceIn(-1f, 1f)
    val normalizedRotation: Int get() = ((rotationQuarters % 4) + 4) % 4
}

/**
 * Pure crop-rectangle math + Bitmap rendering pipeline for the interactive Cover Crop & Filter Editor.
 */
object CoverImageProcessor {

    fun computeCropRect(
        srcWidth: Int,
        srcHeight: Int,
        aspectRatio: Float,
        zoom: Float,
        panX: Float,
        panY: Float
    ): Rect {
        val w = srcWidth.coerceAtLeast(1)
        val h = srcHeight.coerceAtLeast(1)
        val safeAspect = aspectRatio.coerceIn(0.5f, 2.2f)
        val srcRatio = w.toFloat() / h.toFloat()

        val baseW: Float
        val baseH: Float
        if (srcRatio > safeAspect) {
            baseH = h.toFloat()
            baseW = baseH * safeAspect
        } else {
            baseW = w.toFloat()
            baseH = baseW / safeAspect
        }

        val z = zoom.coerceIn(1f, 3f)
        val cropW = (baseW / z).coerceIn(1f, w.toFloat())
        val cropH = (baseH / z).coerceIn(1f, h.toFloat())

        val maxOffsetX = (w - cropW) * 0.5f
        val maxOffsetY = (h - cropH) * 0.5f
        val cx = w * 0.5f + panX.coerceIn(-1f, 1f) * maxOffsetX
        val cy = h * 0.5f + panY.coerceIn(-1f, 1f) * maxOffsetY

        val left = (cx - cropW * 0.5f).toInt().coerceIn(0, (w - 1).coerceAtLeast(0))
        val top = (cy - cropH * 0.5f).toInt().coerceIn(0, (h - 1).coerceAtLeast(0))
        val right = (left + cropW.toInt()).coerceIn(left + 1, w)
        val bottom = (top + cropH.toInt()).coerceIn(top + 1, h)
        return Rect(left, top, right, bottom)
    }

    fun buildColorMatrix(params: CoverEditParams): ColorMatrix {
        val satMatrix = ColorMatrix().apply { setSaturation(params.saturation.coerceIn(0f, 1.8f)) }
        val c = params.contrast.coerceIn(0.6f, 1.6f)
        val b = params.brightness.coerceIn(-0.4f, 0.4f) * 255f
        val shift = (1f - c) * 128f + b
        val w = params.warmth.coerceIn(-0.5f, 0.5f)
        val rMul = (1f + w * 0.35f).coerceIn(0.6f, 1.4f)
        val bMul = (1f - w * 0.35f).coerceIn(0.6f, 1.4f)

        val toneMatrix = ColorMatrix(
            floatArrayOf(
                c * rMul, 0f, 0f, 0f, shift,
                0f, c, 0f, 0f, shift,
                0f, 0f, c * bMul, 0f, shift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        toneMatrix.preConcat(satMatrix)
        return toneMatrix
    }

    fun renderEditedCover(source: Bitmap, params: CoverEditParams, outMaxDim: Int = 768): Bitmap {
        val matrix = Matrix().apply {
            if (params.flipHorizontal) postScale(-1f, 1f)
            if (params.normalizedRotation != 0) postRotate(params.normalizedRotation * 90f)
        }
        val transformed = if (params.flipHorizontal || params.normalizedRotation != 0) {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        val crop = computeCropRect(
            srcWidth = transformed.width,
            srcHeight = transformed.height,
            aspectRatio = params.aspect.ratio,
            zoom = params.clampedZoom,
            panX = params.clampedPanX,
            panY = params.clampedPanY
        )

        val outW: Int
        val outH: Int
        if (params.aspect.ratio >= 1f) {
            outW = outMaxDim
            outH = (outMaxDim / params.aspect.ratio).toInt().coerceAtLeast(1)
        } else {
            outH = outMaxDim
            outW = (outMaxDim * params.aspect.ratio).toInt().coerceAtLeast(1)
        }

        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildColorMatrix(params))
        }
        canvas.drawBitmap(transformed, crop, Rect(0, 0, outW, outH), paint)

        val vig = params.vignette.coerceIn(0f, 0.75f)
        if (vig > 0.01f) {
            val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    outW * 0.5f,
                    outH * 0.5f,
                    maxOf(outW, outH) * 0.72f,
                    intArrayOf(Color.TRANSPARENT, Color.argb((vig * 210f).toInt().coerceIn(0, 220), 0, 0, 0)),
                    floatArrayOf(0.42f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), vPaint)
        }

        if (transformed !== source && !transformed.isRecycled) {
            transformed.recycle()
        }
        return out
    }
}
