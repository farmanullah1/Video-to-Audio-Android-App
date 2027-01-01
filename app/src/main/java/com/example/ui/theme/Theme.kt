package com.example.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.domain.AccentColorUtils
import com.example.domain.HapticIntensity
import com.example.domain.StudioCustomizationConfig

enum class AppearanceMode { SYSTEM, LIGHT, DARK }

@Immutable
data class StudioShapeSet(
    val card: RoundedCornerShape = RoundedCornerShape(22.dp),
    val sheet: RoundedCornerShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    val medium: RoundedCornerShape = RoundedCornerShape(16.dp),
    val small: RoundedCornerShape = RoundedCornerShape(12.dp)
)

val LocalStudioColors = staticCompositionLocalOf { LightColors }
val LocalReduceTransparency = staticCompositionLocalOf { false }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalStudioCustomization = staticCompositionLocalOf { StudioCustomizationConfig() }
val LocalStudioShapes = staticCompositionLocalOf { StudioShapeSet() }
val LocalStudioType = staticCompositionLocalOf { DefaultStudioTypography }
val LocalOnAccentColor = staticCompositionLocalOf { Color.White }
val LocalSecondaryAccentColor = staticCompositionLocalOf { Color(0xFF0A84FF) }

/**
 * Haptic trigger helper that automatically respects the user's [HapticIntensity] and [HapticFeelProfile] preferences.
 */
class StudioHaptics(
    private val feedback: HapticFeedback,
    private val intensity: HapticIntensity,
    private val profile: com.example.domain.HapticFeelProfile = com.example.domain.HapticFeelProfile.CRISP
) {
    fun tick() {
        if (intensity == HapticIntensity.OFF) return
        when {
            intensity == HapticIntensity.SUBTLE -> {
                if (profile == com.example.domain.HapticFeelProfile.MECHANICAL) {
                    feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            profile == com.example.domain.HapticFeelProfile.MECHANICAL ->
                feedback.performHapticFeedback(HapticFeedbackType.LongPress)
            profile == com.example.domain.HapticFeelProfile.SOFT ->
                feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            else ->
                feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun confirm() {
        when (intensity) {
            HapticIntensity.OFF -> Unit
            HapticIntensity.SUBTLE -> feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            HapticIntensity.FULL -> when (profile) {
                com.example.domain.HapticFeelProfile.SOFT -> feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                com.example.domain.HapticFeelProfile.CRISP -> feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                com.example.domain.HapticFeelProfile.MECHANICAL -> feedback.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }
}

@Composable
fun rememberStudioHaptics(): StudioHaptics {
    val feedback = LocalHapticFeedback.current
    val custom = LocalStudioCustomization.current
    return remember(feedback, custom.hapticIntensity, custom.hapticFeelProfile) {
        StudioHaptics(feedback, custom.hapticIntensity, custom.hapticFeelProfile)
    }
}

object Studio {
    val colors: StudioColors
        @Composable get() = LocalStudioColors.current
    val cardShape: RoundedCornerShape
        @Composable get() = LocalStudioShapes.current.card
    val chipShape = RoundedCornerShape(percent = 50)
    val sheetShape: RoundedCornerShape
        @Composable get() = LocalStudioShapes.current.sheet
    val pill = RoundedCornerShape(percent = 50)
    val type: StudioTypographySet
        @Composable get() = LocalStudioType.current
    val onAccent: Color
        @Composable get() = LocalOnAccentColor.current
    val secondaryAccent: Color
        @Composable get() = LocalSecondaryAccentColor.current
    val customization: StudioCustomizationConfig
        @Composable get() = LocalStudioCustomization.current
    @Composable
    fun formatSectionLabel(raw: String): String =
        formatSectionLabelText(raw, LocalStudioCustomization.current.uppercaseSectionLabels)
    val screenPadding = 20.dp
    val topHeaderSpacing = 12.dp
    val sectionSpacing = 16.dp
    val cardPadding = 16.dp
}

@Composable
fun StudioTheme(
    mode: AppearanceMode = AppearanceMode.SYSTEM,
    accentPalette: StudioAccentPalette = StudioAccentPalette.AMBER,
    dynamicArtworkAccent: Color? = null,
    reduceTransparency: Boolean = false,
    reduceMotion: Boolean = reduceTransparency,
    customization: StudioCustomizationConfig = StudioCustomizationConfig(),
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val base = when {
        dark && customization.pureOledBlack -> OledDarkColors
        dark -> DarkColors
        else -> LightColors
    }
    val presetOrCustom = customization.customAccentHex?.let { Color(it) } ?: accentPalette.resolveColor(dark)
    val targetAccent = dynamicArtworkAccent ?: presetOrCustom
    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 420),
        label = "studio_accent_color"
    )
    val onAccentColor = remember(targetAccent) {
        Color(AccentColorUtils.computeOnAccentArgb(targetAccent.toArgb().toLong() and 0xFFFFFFFFL))
    }
    val mood = customization.backgroundMood
    val targetSecondaryAccent = remember(targetAccent, customization.secondaryAccentHex, mood, dark) {
        customization.secondaryAccentHex?.let { Color(it) } ?: run {
            if (mood == com.example.domain.AmbientBackgroundMood.STUDIO) {
                val (h, s, l) = AccentColorUtils.argbToHsl(targetAccent.toArgb().toLong() and 0xFFFFFFFFL)
                Color(AccentColorUtils.hslToArgb((h + 48f) % 360f, s.coerceIn(0.45f, 0.92f), l.coerceIn(0.42f, 0.68f)))
            } else {
                Color(if (dark) mood.darkSecondaryHex else mood.lightSecondaryHex)
            }
        }
    }
    val animatedSecondaryAccent by animateColorAsState(
        targetValue = targetSecondaryAccent,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 420),
        label = "studio_secondary_accent_color"
    )
    val customBgHex = if (dark) customization.customDarkBackgroundHex else customization.customLightBackgroundHex
    val customCardHex = if (dark) customization.customDarkCardHex else customization.customLightCardHex
    val resolvedBg = customBgHex?.let { Color(it) } ?: base.background
    val resolvedSurface = customCardHex?.let { Color(it) } ?: base.surface
    val resolvedElevated = customCardHex?.let {
        val mix = if (dark) Color.White else Color.Black
        lerp(Color(it), mix, if (dark) 0.06f else 0.03f)
    } ?: base.surfaceElevated
    val resolvedHighlight = customCardHex?.let {
        val mix = if (dark) Color.White else Color.Black
        lerp(Color(it), mix, if (dark) 0.12f else 0.06f)
    } ?: base.surfaceHighlight
    val c = base.copy(
        background = resolvedBg,
        surface = resolvedSurface,
        surfaceElevated = resolvedElevated,
        surfaceHighlight = resolvedHighlight,
        accent = animatedAccent,
        accentSoft = animatedAccent.copy(alpha = if (dark) 0.18f else 0.11f)
    )

    val studioType = remember(
        customization.fontPairing,
        customization.clampedTextScale,
        customization.typographyRhythm,
        customization.headingFontWeight,
        customization.bodyFontWeight,
        customization.monoNumberStyle,
        customization.uppercaseSectionLabels
    ) {
        buildStudioTypography(
            pairing = customization.fontPairing,
            textScale = customization.clampedTextScale,
            rhythm = customization.typographyRhythm,
            headingWeight = customization.headingFontWeight,
            bodyWeight = customization.bodyFontWeight,
            monoNumberStyle = customization.monoNumberStyle,
            uppercaseSectionLabels = customization.uppercaseSectionLabels
        )
    }
    val m3Typography = remember(studioType) { buildM3Typography(studioType) }
    val cornerScale = customization.clampedCornerRadiusScale
    val studioShapes = remember(customization.cornerStyle, cornerScale) {
        val cs = customization.cornerStyle
        StudioShapeSet(
            card = RoundedCornerShape((cs.cardDp * cornerScale).coerceIn(0f, 38f).dp),
            sheet = RoundedCornerShape(
                topStart = (cs.sheetDp * cornerScale).coerceIn(0f, 44f).dp,
                topEnd = (cs.sheetDp * cornerScale).coerceIn(0f, 44f).dp
            ),
            medium = RoundedCornerShape((cs.mediumDp * cornerScale).coerceIn(0f, 28f).dp),
            small = RoundedCornerShape((cs.smallDp * cornerScale).coerceIn(0f, 22f).dp)
        )
    }

    val scheme = if (dark) {
        darkColorScheme(
            primary = c.accent,
            onPrimary = onAccentColor,
            primaryContainer = c.accentSoft,
            onPrimaryContainer = Color.White,
            secondary = c.accent,
            onSecondary = onAccentColor,
            secondaryContainer = c.accentSoft,
            onSecondaryContainer = Color.White,
            background = c.background,
            onBackground = c.label,
            surface = c.surface,
            onSurface = c.label,
            surfaceVariant = c.surfaceElevated,
            onSurfaceVariant = c.labelSecondary,
            surfaceContainerLowest = c.background,
            surfaceContainerLow = c.surface,
            surfaceContainer = c.surface,
            surfaceContainerHigh = c.surfaceElevated,
            surfaceContainerHighest = c.surfaceHighlight,
            outline = c.separator,
            outlineVariant = c.separator,
            error = c.danger,
            onError = Color.White,
            errorContainer = c.danger.copy(alpha = 0.2f),
            onErrorContainer = Color.White
        )
    } else {
        lightColorScheme(
            primary = c.accent,
            onPrimary = onAccentColor,
            primaryContainer = c.accentSoft,
            onPrimaryContainer = c.accent,
            secondary = c.accent,
            onSecondary = onAccentColor,
            secondaryContainer = c.accentSoft,
            onSecondaryContainer = c.accent,
            background = c.background,
            onBackground = c.label,
            surface = c.surface,
            onSurface = c.label,
            surfaceVariant = c.surfaceElevated,
            onSurfaceVariant = c.labelSecondary,
            surfaceContainerLowest = c.background,
            surfaceContainerLow = c.surface,
            surfaceContainer = c.surface,
            surfaceContainerHigh = c.surfaceElevated,
            surfaceContainerHighest = c.surfaceHighlight,
            outline = c.separator,
            outlineVariant = c.separator,
            error = c.danger,
            onError = Color.White,
            errorContainer = c.danger.copy(alpha = 0.12f),
            onErrorContainer = c.danger
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val ctrl = WindowCompat.getInsetsController(window, view)
            ctrl.isAppearanceLightStatusBars = !dark
            ctrl.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(
        LocalStudioColors provides c,
        LocalReduceTransparency provides reduceTransparency,
        LocalReduceMotion provides reduceMotion,
        LocalStudioCustomization provides customization,
        LocalStudioShapes provides studioShapes,
        LocalStudioType provides studioType,
        LocalOnAccentColor provides onAccentColor,
        LocalSecondaryAccentColor provides animatedSecondaryAccent,
        LocalContentColor provides c.label
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = m3Typography,
            shapes = Shapes(
                small = studioShapes.small,
                medium = studioShapes.medium,
                large = studioShapes.card
            ),
            content = content
        )
    }
}

/**
 * Applies an optional per-screen accent override for Convert / Library / Settings destinations.
 */
@Composable
fun ScreenAccentScope(
    screenKey: String,
    content: @Composable () -> Unit
) {
    val custom = LocalStudioCustomization.current
    val baseColors = LocalStudioColors.current
    val overrideHex = custom.perScreenAccentHex[screenKey.uppercase()]?.takeIf { it != 0L }
    if (overrideHex == null) {
        content()
        return
    }
    val reduceMotion = LocalReduceMotion.current
    val animatedAccent by animateColorAsState(
        targetValue = Color(overrideHex),
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 320),
        label = "screen_accent_$screenKey"
    )
    val onAccent = remember(overrideHex) {
        Color(AccentColorUtils.computeOnAccentArgb(overrideHex))
    }
    val scopedColors = remember(baseColors, animatedAccent) {
        baseColors.copy(
            accent = animatedAccent,
            accentSoft = animatedAccent.copy(alpha = if (baseColors.isDark) 0.18f else 0.11f)
        )
    }
    val scheme = MaterialTheme.colorScheme.copy(
        primary = animatedAccent,
        onPrimary = onAccent,
        primaryContainer = scopedColors.accentSoft,
        secondary = animatedAccent,
        onSecondary = onAccent,
        secondaryContainer = scopedColors.accentSoft
    )
    CompositionLocalProvider(
        LocalStudioColors provides scopedColors,
        LocalOnAccentColor provides onAccent
    ) {
        MaterialTheme(
            colorScheme = scheme,
            content = content
        )
    }
}
