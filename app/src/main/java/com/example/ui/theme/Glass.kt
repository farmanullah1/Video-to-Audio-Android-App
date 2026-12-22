package com.example.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/**
 * Ambient radial studio atmosphere behind Liquid Glass surfaces.
 * Automatically flattens to a clean solid canvas when [opaque] is true.
 */
@Composable
fun StudioAmbientBackground(
    opaque: Boolean = LocalReduceTransparency.current,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val intensity = LocalStudioCustomization.current.clampedGlassIntensity
    if (opaque || intensity <= 0.01f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            drawRect(color = c.background)
        }
        return
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = c.background)

        val primaryAlpha = (if (c.isDark) 0.18f else 0.095f) * intensity
        val secondaryAlpha = (if (c.isDark) 0.12f else 0.06f) * intensity
        val maxDim = maxOf(size.width, size.height).coerceAtLeast(1f)

        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(c.accent.copy(alpha = primaryAlpha), Color.Transparent),
                center = Offset(size.width * 0.14f, size.height * 0.08f),
                radius = maxDim * 0.68f
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(c.thirdParty.copy(alpha = secondaryAlpha), Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.82f),
                radius = maxDim * 0.62f
            )
        )
    }
}

/**
 * Refined Liquid Glass surface styling:
 * - When [opaque] is true (reduceTransparency enabled) or glassIntensity == 0, renders crisp solid elevated surfaces.
 * - Otherwise scales vertical translucency gradient and specular rim stroke by [glassIntensity].
 */
@Composable
fun Modifier.glass(
    shape: Shape,
    opaque: Boolean = LocalReduceTransparency.current,
    accentTint: Color? = null,
    elevated: Boolean = false,
    glassIntensity: Float = LocalStudioCustomization.current.clampedGlassIntensity
): Modifier {
    val c = Studio.colors
    val effectiveIntensity = if (opaque) 0f else glassIntensity.coerceIn(0f, 1f)
    if (effectiveIntensity <= 0.01f) {
        val solidBase = if (elevated) c.surfaceHighlight else c.surfaceElevated
        val tintedSolid = if (accentTint != null) {
            lerp(solidBase, accentTint, if (c.isDark) 0.10f else 0.06f)
        } else {
            solidBase
        }
        return this
            .clip(shape)
            .background(tintedSolid)
            .border(0.75.dp, accentTint?.copy(alpha = 0.35f) ?: c.separator, shape)
    }

    val tintMix = if (accentTint != null) {
        accentTint.copy(alpha = (if (c.isDark) 0.14f else 0.08f) * (0.4f + 0.6f * effectiveIntensity))
    } else {
        null
    }

    val fillBrush = remember(c, accentTint, elevated, effectiveIntensity) {
        val solidBase = if (elevated) c.surfaceHighlight else c.surfaceElevated
        val rawTop = when {
            tintMix != null -> lerp(c.glassHighlight, tintMix, 0.55f)
            elevated -> c.glassHighlight
            else -> c.glassHighlight.copy(alpha = c.glassHighlight.alpha * 0.96f)
        }
        val rawMid = when {
            tintMix != null -> lerp(c.glass, tintMix, 0.42f)
            else -> lerp(c.glassHighlight, c.glass, 0.55f)
        }
        val rawBottom = when {
            tintMix != null -> lerp(c.glass, tintMix, 0.30f)
            else -> c.glass
        }
        val top = lerp(solidBase, rawTop, effectiveIntensity)
        val mid = lerp(solidBase, rawMid, effectiveIntensity)
        val bottom = lerp(solidBase, rawBottom, effectiveIntensity)
        Brush.verticalGradient(colors = listOf(top, mid, bottom))
    }

    val rimBrush = remember(c, accentTint, elevated, effectiveIntensity) {
        val baseRim = if (accentTint != null) {
            lerp(c.glassSpecularStroke, accentTint, 0.35f)
        } else {
            c.glassSpecularStroke
        }
        val topRim = lerp(c.separator, baseRim, effectiveIntensity)
        val bottomRim = if (accentTint != null) {
            accentTint.copy(alpha = (if (c.isDark) 0.34f else 0.25f) * effectiveIntensity)
        } else {
            lerp(c.separator, c.glassStroke, effectiveIntensity)
        }
        Brush.linearGradient(colors = listOf(topRim, lerp(c.separator, c.glassStroke, effectiveIntensity), bottomRim))
    }

    return this
        .clip(shape)
        .background(brush = fillBrush)
        .border(width = if (elevated) 1.dp else 0.85.dp, brush = rimBrush, shape = shape)
}
