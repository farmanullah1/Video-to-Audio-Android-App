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
    AMBER("Warm Amber Gold", 0xFFC67F00, 0xFFFFBE1A),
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
    background = Color(0xFFFFFFFF),
    surface = Color(0xE0F9FAFC),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceHighlight = Color(0xFFF2F2F7),
    glass = Color(0xDCFBFBFD),
    glassHighlight = Color(0xF6FFFFFF),
    glassStroke = Color(0x18000000),
    glassSpecularStroke = Color(0xFFFFFFFF),
    label = Color(0xFF0B0B0F),
    labelSecondary = Color(0xFF52525B),
    labelTertiary = Color(0xFF71717A),
    separator = Color(0xFFE5E5EA),
    accent = Color(0xFFC67F00),
    accentSoft = Color(0x1FC67F00),
    success = Color(0xFF28CD41),
    warning = Color(0xFFC67F00),
    danger = Color(0xFFFF3B30),
    thirdParty = Color(0xFFD99B26),
)

val DarkColors = StudioColors(
    isDark = true,
    background = Color(0xFF050508),
    surface = Color(0xCC121218),
    surfaceElevated = Color(0xE81B1B24),
    surfaceHighlight = Color(0xFF252530),
    glass = Color(0xD4121214),
    glassHighlight = Color(0xEA1E1E22),
    glassStroke = Color(0x28FFFFFF),
    glassSpecularStroke = Color(0x5CFFFFFF),
    label = Color(0xFFFFFFFF),
    labelSecondary = Color(0xFFB8B8C4),
    labelTertiary = Color(0xFF8C8C9A),
    separator = Color(0xFF2A2A35),
    accent = Color(0xFFFFBE1A),
    accentSoft = Color(0x2AFFBE1A),
    success = Color(0xFF30D158),
    warning = Color(0xFFFFBE1A),
    danger = Color(0xFFFF453A),
    thirdParty = Color(0xFFF5B700),
)

val OledDarkColors = DarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xE0060609),
    surfaceElevated = Color(0xF50B0B10),
    surfaceHighlight = Color(0xFF14141B),
    glass = Color(0xDC08080A),
    glassHighlight = Color(0xF0141418),
    glassStroke = Color(0x30FFFFFF),
    glassSpecularStroke = Color(0x66FFFFFF),
    separator = Color(0xFF1E1E24),
)

