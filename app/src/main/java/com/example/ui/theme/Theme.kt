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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class AppearanceMode { SYSTEM, LIGHT, DARK }

val LocalStudioColors = staticCompositionLocalOf { LightColors }
val LocalReduceTransparency = staticCompositionLocalOf { false }
val LocalReduceMotion = staticCompositionLocalOf { false }

object Studio {
    val colors: StudioColors
        @Composable get() = LocalStudioColors.current
    val cardShape = RoundedCornerShape(22.dp)
    val chipShape = RoundedCornerShape(percent = 50)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val pill = RoundedCornerShape(percent = 50)
    val screenPadding = 20.dp
    val topHeaderSpacing = 12.dp
    val sectionSpacing = 16.dp
    val cardPadding = 16.dp
}

@Composable
fun StudioTheme(
    mode: AppearanceMode = AppearanceMode.SYSTEM,
    accentPalette: StudioAccentPalette = StudioAccentPalette.AZURE,
    dynamicArtworkAccent: Color? = null,
    reduceTransparency: Boolean = false,
    reduceMotion: Boolean = reduceTransparency,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val base = if (dark) DarkColors else LightColors
    val targetAccent = dynamicArtworkAccent ?: accentPalette.resolveColor(dark)
    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = if (reduceMotion) 0 else 420),
        label = "studio_accent_color"
    )
    val c = base.copy(
        accent = animatedAccent,
        accentSoft = animatedAccent.copy(alpha = if (dark) 0.18f else 0.11f)
    )

    val scheme = if (dark) {
        darkColorScheme(
            primary = c.accent,
            onPrimary = Color.White,
            primaryContainer = c.accentSoft,
            onPrimaryContainer = Color.White,
            secondary = c.accent,
            onSecondary = Color.White,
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
            onPrimary = Color.White,
            primaryContainer = c.accentSoft,
            onPrimaryContainer = c.accent,
            secondary = c.accent,
            onSecondary = Color.White,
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
        LocalContentColor provides c.label
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = M3Typography,
            shapes = Shapes(
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(22.dp)
            ),
            content = content
        )
    }
}
