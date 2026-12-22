package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.StudioFontPairing

val StudioDisplayFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val StudioEditorialFamily = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
    Font(R.font.playfair_display, FontWeight.Medium),
    Font(R.font.playfair_display, FontWeight.SemiBold),
    Font(R.font.playfair_display, FontWeight.Bold)
)

val StudioSansFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val StudioMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium)
)

@Immutable
data class StudioTypographySet(
    val largeTitle: TextStyle,
    val title: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val subhead: TextStyle,
    val footnote: TextStyle,
    val caption: TextStyle,
    val sectionLabel: TextStyle,
    val mono: TextStyle
)

fun buildStudioTypography(
    pairing: StudioFontPairing = StudioFontPairing.GROTESK,
    textScale: Float = 1.0f
): StudioTypographySet {
    val scale = textScale.coerceIn(0.85f, 1.25f)
    val display = when (pairing) {
        StudioFontPairing.GROTESK -> StudioDisplayFamily
        StudioFontPairing.EDITORIAL -> StudioEditorialFamily
        StudioFontPairing.MONO -> StudioMonoFamily
        StudioFontPairing.CLEAN_SANS -> StudioSansFamily
    }
    val body = when (pairing) {
        StudioFontPairing.GROTESK -> StudioSansFamily
        StudioFontPairing.EDITORIAL -> StudioSansFamily
        StudioFontPairing.MONO -> StudioDisplayFamily
        StudioFontPairing.CLEAN_SANS -> StudioSansFamily
    }
    fun spS(v: Float) = (v * scale).sp
    return StudioTypographySet(
        largeTitle = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = spS(31f),
            lineHeight = spS(36f),
            letterSpacing = if (pairing == StudioFontPairing.EDITORIAL) (-0.4).sp else (-0.75).sp
        ),
        title = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = spS(21f),
            lineHeight = spS(27f),
            letterSpacing = if (pairing == StudioFontPairing.EDITORIAL) (-0.2).sp else (-0.4).sp
        ),
        headline = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = spS(16f),
            lineHeight = spS(22f),
            letterSpacing = (-0.15).sp
        ),
        body = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = spS(15f),
            lineHeight = spS(22f)
        ),
        subhead = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = spS(14f),
            lineHeight = spS(19f)
        ),
        footnote = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = spS(13f),
            lineHeight = spS(18f)
        ),
        caption = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = spS(12f),
            lineHeight = spS(16f)
        ),
        sectionLabel = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = spS(11f),
            lineHeight = spS(14f),
            letterSpacing = 0.85.sp
        ),
        mono = TextStyle(
            fontFamily = StudioMonoFamily,
            fontWeight = FontWeight.Normal,
            fontSize = spS(12f),
            lineHeight = spS(16f),
            fontFeatureSettings = "tnum"
        )
    )
}

fun buildM3Typography(set: StudioTypographySet): Typography = Typography(
    headlineLarge = set.largeTitle,
    titleLarge = set.title,
    titleMedium = set.headline,
    bodyLarge = set.body,
    bodyMedium = set.subhead,
    bodySmall = set.footnote,
    labelSmall = set.caption
)

val DefaultStudioTypography = buildStudioTypography(StudioFontPairing.GROTESK, 1.0f)

object StudioType {
    val largeTitle: TextStyle
        get() = DefaultStudioTypography.largeTitle
    val title: TextStyle
        get() = DefaultStudioTypography.title
    val headline: TextStyle
        get() = DefaultStudioTypography.headline
    val body: TextStyle
        get() = DefaultStudioTypography.body
    val subhead: TextStyle
        get() = DefaultStudioTypography.subhead
    val footnote: TextStyle
        get() = DefaultStudioTypography.footnote
    val caption: TextStyle
        get() = DefaultStudioTypography.caption
    val sectionLabel: TextStyle
        get() = DefaultStudioTypography.sectionLabel
    val mono: TextStyle
        get() = DefaultStudioTypography.mono
}

val M3Typography = buildM3Typography(DefaultStudioTypography)

