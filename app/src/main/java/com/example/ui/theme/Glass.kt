package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/**
 * Refined Liquid Glass surface styling:
 * - When [opaque] is true (reduceTransparency enabled), renders crisp solid elevated surfaces.
 * - Otherwise layers a subtle top-lit vertical translucency gradient with a specular rim stroke.
 */
@Composable
fun Modifier.glass(
    shape: Shape,
    opaque: Boolean = LocalReduceTransparency.current,
    accentTint: Color? = null,
    elevated: Boolean = false
): Modifier {
    val c = Studio.colors
    if (opaque) {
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
        accentTint.copy(alpha = if (c.isDark) 0.14f else 0.08f)
    } else {
        null
    }

    val fillBrush = remember(c, accentTint, elevated) {
        val top = when {
            tintMix != null -> lerp(c.glassHighlight, tintMix, 0.55f)
            elevated -> c.glassHighlight
            else -> c.glassHighlight.copy(alpha = c.glassHighlight.alpha * 0.96f)
        }
        val mid = when {
            tintMix != null -> lerp(c.glass, tintMix, 0.42f)
            else -> lerp(c.glassHighlight, c.glass, 0.55f)
        }
        val bottom = when {
            tintMix != null -> lerp(c.glass, tintMix, 0.30f)
            else -> c.glass
        }
        Brush.verticalGradient(colors = listOf(top, mid, bottom))
    }

    val rimBrush = remember(c, accentTint, elevated) {
        val topRim = if (accentTint != null) {
            lerp(c.glassSpecularStroke, accentTint, 0.35f)
        } else {
            c.glassSpecularStroke
        }
        val bottomRim = if (accentTint != null) {
            accentTint.copy(alpha = if (c.isDark) 0.32f else 0.24f)
        } else {
            c.glassStroke
        }
        Brush.linearGradient(colors = listOf(topRim, c.glassStroke, bottomRim))
    }

    return this
        .clip(shape)
        .background(brush = fillBrush)
        .border(width = if (elevated) 1.dp else 0.85.dp, brush = rimBrush, shape = shape)
}
