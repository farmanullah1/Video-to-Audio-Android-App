package com.example.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Ambient drifting aurora & beat-reactive studio atmosphere behind Liquid Glass surfaces.
 * Automatically flattens to a clean solid canvas when [opaque] is true or aurora is disabled,
 * and freezes into a crisp static frame when Reduce Motion is enabled.
 */
@Composable
fun StudioAmbientBackground(
    opaque: Boolean = LocalReduceTransparency.current,
    isPlaying: Boolean = false,
    audioEnergy: Float = 0f,
    modifier: Modifier = Modifier
) {
    val c = Studio.colors
    val custom = LocalStudioCustomization.current
    val reduceMotion = LocalReduceMotion.current
    val intensity = custom.clampedGlassIntensity
    val glowScale = custom.clampedAmbientGlowIntensity

    if (opaque || intensity <= 0.01f || glowScale <= 0.01f || !custom.auroraAmbientEnabled) {
        Canvas(modifier = modifier.fillMaxSize()) {
            drawRect(color = c.background)
        }
        return
    }

    val oledTighten = if (c.isDark && custom.pureOledBlack) 0.72f else 1f
    val mood = custom.backgroundMood
    val secondaryAccent = Studio.secondaryAccent
    val moodPrimary = remember(c.accent, mood, c.isDark) {
        val mColor = Color(if (c.isDark) mood.darkPrimaryHex else mood.lightPrimaryHex)
        if (mood == com.example.domain.AmbientBackgroundMood.STUDIO) c.accent else lerp(c.accent, mColor, 0.58f)
    }
    val moodSecondary = remember(secondaryAccent, c.thirdParty, mood, c.isDark) {
        val mColor = Color(if (c.isDark) mood.darkSecondaryHex else mood.lightSecondaryHex)
        if (mood == com.example.domain.AmbientBackgroundMood.STUDIO) lerp(c.thirdParty, secondaryAccent, 0.45f) else lerp(secondaryAccent, mColor, 0.62f)
    }
    val ambientHighlight = remember(moodPrimary, moodSecondary, c.isDark) {
        lerp(moodPrimary, moodSecondary, 0.5f)
    }

    // Calm zero-churn static ambient backdrop when idle or Reduce Motion is enabled.
    if (!isPlaying || reduceMotion) {
        val primaryAlpha = ((if (c.isDark) 0.17f else 0.085f) * intensity * glowScale * oledTighten).coerceIn(0f, 0.40f)
        val secondaryAlpha = ((if (c.isDark) 0.11f else 0.055f) * intensity * glowScale * oledTighten).coerceIn(0f, 0.30f)
        val tertiaryAlpha = ((if (c.isDark) 0.085f else 0.04f) * intensity * glowScale * oledTighten).coerceIn(0f, 0.24f)
        androidx.compose.foundation.layout.Box(
            modifier = modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val maxDim = maxOf(w, h).coerceAtLeast(1f)
                    val g1 = Brush.radialGradient(
                        colors = listOf(moodPrimary.copy(alpha = primaryAlpha), Color.Transparent),
                        center = Offset(w * 0.18f, h * 0.11f),
                        radius = maxDim * 0.62f
                    )
                    val g2 = Brush.radialGradient(
                        colors = listOf(moodSecondary.copy(alpha = secondaryAlpha), Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.80f),
                        radius = maxDim * 0.56f
                    )
                    val g3 = Brush.radialGradient(
                        colors = listOf(ambientHighlight.copy(alpha = tertiaryAlpha), Color.Transparent),
                        center = Offset(w * 0.56f, h * 0.42f),
                        radius = maxDim * 0.44f
                    )
                    onDrawBehind {
                        drawRect(color = c.background)
                        drawRect(brush = g1)
                        drawRect(brush = g2)
                        drawRect(brush = g3)
                    }
                }
        )
        return
    }

    val infinite = rememberInfiniteTransition(label = "aurora_drift")
    val driftPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_phase"
    )
    val smoothEnergy by animateFloatAsState(
        targetValue = audioEnergy.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 240f),
        label = "aurora_energy"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = c.background)
        val w = size.width
        val h = size.height
        val maxDim = maxOf(w, h).coerceAtLeast(1f)
        val pulse = 1f + smoothEnergy * 0.22f

        val primaryAlpha = ((if (c.isDark) 0.19f else 0.095f) * intensity * glowScale * oledTighten * (1f + smoothEnergy * 0.36f)).coerceIn(0f, 0.42f)
        val secondaryAlpha = ((if (c.isDark) 0.13f else 0.062f) * intensity * glowScale * oledTighten * (1f + smoothEnergy * 0.26f)).coerceIn(0f, 0.34f)
        val tertiaryAlpha = ((if (c.isDark) 0.10f else 0.048f) * intensity * glowScale * oledTighten * (0.85f + smoothEnergy * 0.32f)).coerceIn(0f, 0.28f)

        val x1 = w * (0.16f + 0.12f * sin(driftPhase))
        val y1 = h * (0.10f + 0.07f * cos(driftPhase * 0.9f))
        val x2 = w * (0.86f - 0.11f * cos(driftPhase * 1.1f))
        val y2 = h * (0.78f - 0.09f * sin(driftPhase * 0.8f))
        val x3 = w * (0.50f + 0.18f * cos(driftPhase * 0.7f))
        val y3 = h * (0.42f + 0.11f * sin(driftPhase * 1.2f))

        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(moodPrimary.copy(alpha = primaryAlpha), Color.Transparent),
                center = Offset(x1, y1),
                radius = maxDim * 0.62f * pulse
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(moodSecondary.copy(alpha = secondaryAlpha), Color.Transparent),
                center = Offset(x2, y2),
                radius = maxDim * 0.56f * (0.96f + smoothEnergy * 0.16f)
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(ambientHighlight.copy(alpha = tertiaryAlpha), Color.Transparent),
                center = Offset(x3, y3),
                radius = maxDim * 0.44f * pulse
            )
        )
    }
}

/**
 * Applies hardware-accelerated RenderEffect blur on Android 12+ (API 31+).
 * Safely no-ops on older versions (where callers rely on downsampled pre-blurred bitmaps).
 */
fun Modifier.hardwareBlur(radiusDp: Dp): Modifier = composed {
    val blurScale = LocalStudioCustomization.current.clampedBlurStrength
    this.graphicsLayer {
        val scaled = radiusDp.value * blurScale
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && scaled > 0.5f) {
            val px = (scaled * density).coerceAtLeast(1f)
            renderEffect = RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP)
                .asComposeRenderEffect()
        }
    }
}

/**
 * Restrained diagonal specular glass shimmer sweep for hero banners and primary CTAs.
 * Honors Reduce Motion, Reduce Transparency, and the user's glass shimmer preference.
 */
fun Modifier.glassShimmer(
    enabled: Boolean = true,
    durationMs: Int = 5200
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val reduceTransparency = LocalReduceTransparency.current
    val custom = LocalStudioCustomization.current
    val isDark = Studio.colors.isDark

    if (!enabled || reduceMotion || reduceTransparency || !custom.glassShimmerEnabled) {
        return@composed this
    }

    val infinite = rememberInfiniteTransition(label = "glass_shimmer")
    val progress by infinite.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_sweep"
    )

    val sheenAlpha = if (isDark) 0.10f else 0.18f
    this.drawWithContent {
        drawContent()
        if (progress in -0.2f..1.25f) {
            val w = size.width
            val h = size.height
            val startX = w * (progress - 0.22f)
            val endX = w * (progress + 0.18f)
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = sheenAlpha),
                        Color.Transparent
                    ),
                    start = Offset(startX, 0f),
                    end = Offset(endX, h)
                )
            )
        }
    }
}

/**
 * Refined Liquid Glass surface styling with layered ambient + tinted spot depth shadows:
 * - When [opaque] is true (reduceTransparency enabled) or glassIntensity == 0, renders crisp solid elevated surfaces.
 * - Otherwise scales vertical translucency gradient, specular rim stroke, and soft elevation shadow by [glassIntensity].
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
    val custom = LocalStudioCustomization.current
    val effectiveIntensity = if (opaque) 0f else glassIntensity.coerceIn(0f, 1f)
    val borderScale = custom.clampedGlassBorderIntensity
    val tintScale = 0.55f + 0.45f * custom.clampedSurfaceTintOpacity
    if (effectiveIntensity <= 0.01f) {
        val solidBase = if (elevated) c.surfaceHighlight else c.surfaceElevated
        val tintedSolid = if (accentTint != null) {
            lerp(solidBase, accentTint, (if (c.isDark) 0.10f else 0.06f) * tintScale)
        } else {
            solidBase
        }
        val borderColor = (accentTint?.copy(alpha = 0.35f) ?: c.separator)
        return this
            .clip(shape)
            .background(tintedSolid)
            .border(0.75.dp, borderColor.copy(alpha = (borderColor.alpha * borderScale).coerceIn(0f, 1f)), shape)
    }

    val tintMix = if (accentTint != null) {
        accentTint.copy(alpha = (if (c.isDark) 0.14f else 0.08f) * (0.4f + 0.6f * effectiveIntensity) * tintScale)
    } else {
        null
    }

    val fillBrush = remember(c, accentTint, elevated, effectiveIntensity, tintScale) {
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
        val top = lerp(solidBase, rawTop, effectiveIntensity * tintScale)
        val mid = lerp(solidBase, rawMid, effectiveIntensity * tintScale)
        val bottom = lerp(solidBase, rawBottom, effectiveIntensity * tintScale)
        Brush.verticalGradient(colors = listOf(top, mid, bottom))
    }

    val rimBrush = remember(c, accentTint, elevated, effectiveIntensity, borderScale) {
        val baseRim = if (accentTint != null) {
            lerp(c.glassSpecularStroke, accentTint, 0.35f)
        } else {
            c.glassSpecularStroke
        }
        val topRim = lerp(c.separator, baseRim, effectiveIntensity)
        val midRim = lerp(c.separator, c.glassStroke, effectiveIntensity)
        val bottomRim = if (accentTint != null) {
            accentTint.copy(alpha = (if (c.isDark) 0.34f else 0.25f) * effectiveIntensity)
        } else {
            lerp(c.separator, c.glassStroke, effectiveIntensity)
        }
        Brush.linearGradient(
            colors = listOf(
                topRim.copy(alpha = (topRim.alpha * borderScale).coerceIn(0f, 1f)),
                midRim.copy(alpha = (midRim.alpha * borderScale).coerceIn(0f, 1f)),
                bottomRim.copy(alpha = (bottomRim.alpha * borderScale).coerceIn(0f, 1f))
            )
        )
    }

    val shadowScale = custom.clampedShadowIntensity
    val shadowElevation = (if (elevated) {
        (if (c.isDark) 10f else 6f) * effectiveIntensity
    } else {
        (if (c.isDark) 4f else 2.5f) * effectiveIntensity
    }) * shadowScale
    val spotShadowColor = (accentTint ?: Color.Black).copy(
        alpha = ((if (accentTint != null) (if (c.isDark) 0.26f else 0.16f) else (if (c.isDark) 0.38f else 0.09f)) * effectiveIntensity * shadowScale.coerceAtMost(1.3f)).coerceIn(0f, 0.72f)
    )

    val topSheenAlpha = ((if (c.isDark) 0.08f else 0.34f) * effectiveIntensity).coerceIn(0f, 0.42f)

    return this
        .then(
            if (shadowElevation > 0.5f) {
                Modifier.shadow(
                    elevation = shadowElevation.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = (if (c.isDark) 0.35f else 0.08f) * effectiveIntensity),
                    spotColor = spotShadowColor
                )
            } else Modifier
        )
        .clip(shape)
        .background(brush = fillBrush)
        .drawWithCache {
            val sheenHeight = (size.height * 0.28f).coerceAtMost(28.dp.toPx()).coerceAtLeast(1f)
            val sheenBrush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = topSheenAlpha),
                    Color.Transparent
                ),
                startY = 0f,
                endY = sheenHeight
            )
            onDrawBehind {
                drawRect(brush = sheenBrush)
            }
        }
        .border(width = if (elevated) 1.dp else 0.85.dp, brush = rimBrush, shape = shape)
}
