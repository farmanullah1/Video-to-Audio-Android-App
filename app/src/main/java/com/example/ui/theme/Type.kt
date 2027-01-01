package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.MonoNumberStyle
import com.example.domain.StudioBodyWeightOption
import com.example.domain.StudioFontPairing
import com.example.domain.StudioFontWeightOption
import com.example.domain.TypographyRhythm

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
    textScale: Float = 1.0f,
    rhythm: TypographyRhythm = TypographyRhythm.BALANCED,
    headingWeight: StudioFontWeightOption = StudioFontWeightOption.BOLD,
    bodyWeight: StudioBodyWeightOption = StudioBodyWeightOption.NORMAL,
    monoNumberStyle: MonoNumberStyle = MonoNumberStyle.TABULAR,
    uppercaseSectionLabels: Boolean = true
): StudioTypographySet {
    val scale = textScale.coerceIn(0.85f, 1.25f)
    val lhMult = rhythm.lineHeightMultiplier
    val lsDelta = rhythm.letterSpacingDeltaSp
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
    val resolvedHeadingWeight = FontWeight(headingWeight.weightValue)
    val resolvedTitleWeight = FontWeight((headingWeight.weightValue - 100).coerceAtLeast(400))
    val resolvedBodyWeight = FontWeight(bodyWeight.weightValue)
    val monoFamily = when (monoNumberStyle) {
        MonoNumberStyle.TABULAR -> StudioMonoFamily
        MonoNumberStyle.PROPORTIONAL -> body
        MonoNumberStyle.ROUNDED -> StudioDisplayFamily
    }
    val monoFeatures = if (monoNumberStyle == MonoNumberStyle.TABULAR) "tnum" else null
    fun spS(v: Float) = (v * scale).sp
    fun lhS(v: Float) = (v * scale * lhMult).sp
    fun lsS(base: Float) = (base + lsDelta).sp
    return StudioTypographySet(
        largeTitle = TextStyle(
            fontFamily = display,
            fontWeight = resolvedHeadingWeight,
            fontSize = spS(31f),
            lineHeight = lhS(36f),
            letterSpacing = lsS(if (pairing == StudioFontPairing.EDITORIAL) -0.4f else -0.75f)
        ),
        title = TextStyle(
            fontFamily = display,
            fontWeight = resolvedTitleWeight,
            fontSize = spS(21f),
            lineHeight = lhS(27f),
            letterSpacing = lsS(if (pairing == StudioFontPairing.EDITORIAL) -0.2f else -0.4f)
        ),
        headline = TextStyle(
            fontFamily = body,
            fontWeight = resolvedTitleWeight,
            fontSize = spS(16f),
            lineHeight = lhS(22f),
            letterSpacing = lsS(-0.15f)
        ),
        body = TextStyle(
            fontFamily = body,
            fontWeight = resolvedBodyWeight,
            fontSize = spS(15f),
            lineHeight = lhS(22f),
            letterSpacing = lsS(0f)
        ),
        subhead = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = spS(14f),
            lineHeight = lhS(19f),
            letterSpacing = lsS(0f)
        ),
        footnote = TextStyle(
            fontFamily = body,
            fontWeight = resolvedBodyWeight,
            fontSize = spS(13f),
            lineHeight = lhS(18f),
            letterSpacing = lsS(0f)
        ),
        caption = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = spS(12f),
            lineHeight = lhS(16f),
            letterSpacing = lsS(0f)
        ),
        sectionLabel = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = spS(if (uppercaseSectionLabels) 11f else 12.5f),
            lineHeight = lhS(if (uppercaseSectionLabels) 14f else 16f),
            letterSpacing = lsS(if (uppercaseSectionLabels) 0.85f else 0.1f)
        ),
        mono = TextStyle(
            fontFamily = monoFamily,
            fontWeight = resolvedBodyWeight,
            fontSize = spS(12f),
            lineHeight = lhS(16f),
            fontFeatureSettings = monoFeatures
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
        @Composable get() = LocalStudioType.current.largeTitle
    val title: TextStyle
        @Composable get() = LocalStudioType.current.title
    val headline: TextStyle
        @Composable get() = LocalStudioType.current.headline
    val body: TextStyle
        @Composable get() = LocalStudioType.current.body
    val subhead: TextStyle
        @Composable get() = LocalStudioType.current.subhead
    val footnote: TextStyle
        @Composable get() = LocalStudioType.current.footnote
    val caption: TextStyle
        @Composable get() = LocalStudioType.current.caption
    val sectionLabel: TextStyle
        @Composable get() = LocalStudioType.current.sectionLabel
    val mono: TextStyle
        @Composable get() = LocalStudioType.current.mono
}

val M3Typography = buildM3Typography(DefaultStudioTypography)

/**
 * Formats section label copy according to [uppercase]: preserves uppercase when true,
 * or converts uppercase tokens to readable title case when false while keeping acronyms intact.
 */
fun formatSectionLabelText(raw: String, uppercase: Boolean): String {
    if (uppercase) return raw.uppercase()
    val acronyms = setOf("AI", "EQ", "DSP", "SRT", "LRC", "ZIP", "FX", "VU", "UI", "USB", "LAN", "QR", "BPM", "LUFS", "AB")
    return raw.split(" ").joinToString(" ") { word ->
        val cleanUpper = word.uppercase()
        when {
            word.isEmpty() -> word
            cleanUpper in acronyms -> cleanUpper
            word.all { !it.isLetter() || it.isUpperCase() } -> {
                word.lowercase().replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase() else ch.toString()
                }
            }
            else -> word
        }
    }
}
