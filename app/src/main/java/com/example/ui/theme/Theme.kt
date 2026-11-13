package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class AppearanceMode { SYSTEM, LIGHT, DARK }

val LocalStudioColors = staticCompositionLocalOf { LightColors }

object Studio {
    val colors: StudioColors
        @Composable get() = LocalStudioColors.current
    val cardShape = RoundedCornerShape(24.dp)
    val sheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val pill = RoundedCornerShape(percent = 50)
    val screenPadding = 20.dp
}

@Composable
fun StudioTheme(
    mode: AppearanceMode = AppearanceMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.accent,
            background = c.background,
            surface = c.surface,
            surfaceVariant = c.surfaceElevated,
            onBackground = c.label,
            onSurface = c.label,
            error = c.danger
        )
    } else {
        lightColorScheme(
            primary = c.accent,
            background = c.background,
            surface = c.surface,
            surfaceVariant = c.surfaceElevated,
            onBackground = c.label,
            onSurface = c.label,
            error = c.danger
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

    CompositionLocalProvider(LocalStudioColors provides c) {
        MaterialTheme(
            colorScheme = scheme,
            typography = M3Typography,
            shapes = Shapes(
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(24.dp)
            ),
            content = content
        )
    }
}
