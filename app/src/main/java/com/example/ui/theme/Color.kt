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
    val glassHighlight: Color,
    val glassStroke: Color,
    val glassSpecularStroke: Color,
    val label: Color,
    val labelSecondary: Color,
    val labelTertiary: Color,
    val separator: Color,
    val accent: Color,
    val accentSoft: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val thirdParty: Color,
)

val LightColors = StudioColors(
    isDark = false,
    background = Color(0xFFF6F7FB),
    surface = Color(0xCCFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceHighlight = Color(0xFFE9ECF4),
    glass = Color(0xDDFDFEFF),
    glassHighlight = Color(0xF5FFFFFF),
    glassStroke = Color(0x1E0B1220),
    glassSpecularStroke = Color(0xE6FFFFFF),
    label = Color(0xFF0B0B0F),
    labelSecondary = Color(0xFF52525B),
    labelTertiary = Color(0xFF71717A),
    separator = Color(0xFFE0E2EC),
    accent = Color(0xFF007AFF),
    accentSoft = Color(0x1A007AFF),
    success = Color(0xFF28CD41),
    warning = Color(0xFFD97706),
    danger = Color(0xFFFF3B30),
    thirdParty = Color(0xFF9333EA),
)

val DarkColors = StudioColors(
    isDark = true,
    background = Color(0xFF050508),
    surface = Color(0xCC121218),
    surfaceElevated = Color(0xE81B1B24),
    surfaceHighlight = Color(0xFF252530),
    glass = Color(0xD814141D),
    glassHighlight = Color(0xEE22222E),
    glassStroke = Color(0x2BFFFFFF),
    glassSpecularStroke = Color(0x58FFFFFF),
    label = Color(0xFFFFFFFF),
    labelSecondary = Color(0xFFB8B8C4),
    labelTertiary = Color(0xFF8C8C9A),
    separator = Color(0xFF2A2A35),
    accent = Color(0xFF0A84FF),
    accentSoft = Color(0x280A84FF),
    success = Color(0xFF30D158),
    warning = Color(0xFFFF9F0A),
    danger = Color(0xFFFF453A),
    thirdParty = Color(0xFFBF5AF2),
)

val OledDarkColors = DarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xE0060609),
    surfaceElevated = Color(0xF50B0B10),
    surfaceHighlight = Color(0xFF14141B),
    glass = Color(0xDC050508),
    glassHighlight = Color(0xF00D0D13),
    glassStroke = Color(0x30FFFFFF),
    glassSpecularStroke = Color(0x66FFFFFF),
    separator = Color(0xFF1E1E28),
)

