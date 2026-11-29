package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class StudioAccentPalette(
    val label: String,
    val lightHex: Long,
    val darkHex: Long
) {
    AZURE("Electric Azure", 0xFF007AFF, 0xFF0A84FF),
    CRIMSON("Studio Crimson", 0xFFE11D48, 0xFFFF375F),
    EMERALD("Emerald Synth", 0xFF059669, 0xFF30D158),
    AMBER("Amber Tape", 0xFFD97706, 0xFFFF9F0A),
    VIOLET("Neon Violet", 0xFF7C3AED, 0xFFBF5AF2);

    fun resolveColor(isDark: Boolean): Color = Color(if (isDark) darkHex else lightHex)
}

@Immutable
data class StudioColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighlight: Color,
    val glass: Color,
    val glassStroke: Color,
    val label: Color,
    val labelSecondary: Color,
    val labelTertiary: Color,
    val separator: Color,
    val accent: Color,
    val accentSoft: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
)

val LightColors = StudioColors(
    isDark = false,
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFF5F5F7),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceHighlight = Color(0xFFE6E6EC),
    glass = Color(0xEEFFFFFF),
    glassStroke = Color(0x22000000),
    label = Color(0xFF0B0B0F),
    labelSecondary = Color(0xFF52525B),
    labelTertiary = Color(0xFF767680),
    separator = Color(0xFFE2E2E8),
    accent = Color(0xFF007AFF),
    accentSoft = Color(0x18007AFF),
    success = Color(0xFF28CD41),
    warning = Color(0xFFD97706),
    danger = Color(0xFFFF3B30),
)

val DarkColors = StudioColors(
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF111114),
    surfaceElevated = Color(0xFF1A1A1F),
    surfaceHighlight = Color(0xFF26262E),
    glass = Color(0xE8141418),
    glassStroke = Color(0x33FFFFFF),
    label = Color(0xFFFFFFFF),
    labelSecondary = Color(0xFFB8B8C2),
    labelTertiary = Color(0xFF8E8E98),
    separator = Color(0xFF2C2C35),
    accent = Color(0xFF0A84FF),
    accentSoft = Color(0x280A84FF),
    success = Color(0xFF30D158),
    warning = Color(0xFFFF9F0A),
    danger = Color(0xFFFF453A),
)
