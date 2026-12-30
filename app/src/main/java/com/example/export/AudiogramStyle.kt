package com.example.export

enum class AudiogramTheme(
    val label: String,
    val bgTopArgb: Int,
    val bgMidArgb: Int,
    val bgBottomArgb: Int,
    val cardArgb: Int,
    val strokeArgb: Int,
    val titleArgb: Int,
    val subtitleArgb: Int,
    val captionTextArgb: Int,
    val captionBoxArgb: Int,
    val inactiveWaveArgb: Int,
    val isLightSurface: Boolean = false
) {
    MIDNIGHT_GLASS(
        label = "Midnight",
        bgTopArgb = 0xFF0A0C12.toInt(),
        bgMidArgb = 0xFF121826.toInt(),
        bgBottomArgb = 0xFF07080D.toInt(),
        cardArgb = 0xBE161820.toInt(),
        strokeArgb = 0x40FFFFFF,
        titleArgb = 0xFFFFFFFF.toInt(),
        subtitleArgb = 0xC8D2D8E4.toInt(),
        captionTextArgb = 0xFFFFFFFF.toInt(),
        captionBoxArgb = 0x72080A10,
        inactiveWaveArgb = 0x5FFFFFFF
    ),
    STUDIO_VINYL(
        label = "Vinyl",
        bgTopArgb = 0xFF15100B.toInt(),
        bgMidArgb = 0xFF281C12.toInt(),
        bgBottomArgb = 0xFF0D0A07.toInt(),
        cardArgb = 0xCC1E1712.toInt(),
        strokeArgb = 0x4DE7B874,
        titleArgb = 0xFFFBF3E4.toInt(),
        subtitleArgb = 0xFFD9C5A0.toInt(),
        captionTextArgb = 0xFFFBF3E4.toInt(),
        captionBoxArgb = 0x80120D09.toInt(),
        inactiveWaveArgb = 0x66E7B874
    ),
    NEON_PULSE(
        label = "Neon",
        bgTopArgb = 0xFF09051A.toInt(),
        bgMidArgb = 0xFF1D0A3A.toInt(),
        bgBottomArgb = 0xFF061124.toInt(),
        cardArgb = 0xBF120D28.toInt(),
        strokeArgb = 0x6658F2FF,
        titleArgb = 0xFFEAFBFF.toInt(),
        subtitleArgb = 0xFFA2E9FF.toInt(),
        captionTextArgb = 0xFFFFFFFF.toInt(),
        captionBoxArgb = 0x88160830.toInt(),
        inactiveWaveArgb = 0x667B9BFF
    ),
    EDITORIAL_PAPER(
        label = "Paper",
        bgTopArgb = 0xFFF6F1E7.toInt(),
        bgMidArgb = 0xFFECE4D4.toInt(),
        bgBottomArgb = 0xFFE3D9C5.toInt(),
        cardArgb = 0xEBFFFDF9.toInt(),
        strokeArgb = 0x261A1815,
        titleArgb = 0xFF181715.toInt(),
        subtitleArgb = 0xFF5D574E.toInt(),
        captionTextArgb = 0xFF181715.toInt(),
        captionBoxArgb = 0x22181715,
        inactiveWaveArgb = 0x42181715,
        isLightSurface = true
    ),
    SUNLIT_PEARL(
        label = "Pearl",
        bgTopArgb = 0xFFFFFFFF.toInt(),
        bgMidArgb = 0xFFFFF8E8.toInt(),
        bgBottomArgb = 0xFFF8EED5.toInt(),
        cardArgb = 0xEBFFFFFF.toInt(),
        strokeArgb = 0x33C67F00,
        titleArgb = 0xFF14110B.toInt(),
        subtitleArgb = 0xFF6B5A3A.toInt(),
        captionTextArgb = 0xFF14110B.toInt(),
        captionBoxArgb = 0x1EC67F00,
        inactiveWaveArgb = 0x40C67F00,
        isLightSurface = true
    ),
    AMBER_OLED(
        label = "Amber",
        bgTopArgb = 0xFF000000.toInt(),
        bgMidArgb = 0xFF110C02.toInt(),
        bgBottomArgb = 0xFF000000.toInt(),
        cardArgb = 0xCC120E06.toInt(),
        strokeArgb = 0x59FFBE1A,
        titleArgb = 0xFFFFF8E6.toInt(),
        subtitleArgb = 0xFFE0C580.toInt(),
        captionTextArgb = 0xFFFFF8E6.toInt(),
        captionBoxArgb = 0x800B0802.toInt(),
        inactiveWaveArgb = 0x5CFFBE1A
    )
}

enum class AudiogramWaveStyle(val label: String) {
    BARS("Bars"),
    WAVE("Ribbon"),
    RING("Orbital Ring")
}

enum class AudiogramCaptionPosition(val label: String) {
    BOTTOM("Bottom"),
    CENTER("Center Stage")
}

enum class AudiogramCaptionScale(val label: String, val scaleMultiplier: Float) {
    COMPACT("Compact", 0.85f),
    STANDARD("Medium", 1.0f),
    BOLD("Bold", 1.24f)
}

enum class AudiogramFontStyle(val label: String) {
    SANS("Studio Sans"),
    DISPLAY("Display"),
    SERIF("Editorial"),
    MONO("Mono")
}

enum class AudiogramWatermarkPosition(val label: String) {
    TOP_END("Top Corner"),
    BOTTOM_CENTER("Bottom Footer")
}

enum class AudiogramBackgroundMode(val label: String) {
    THEME("Theme"),
    COVER_BLUR("Cover Blur"),
    CUSTOM_PHOTO("Photo")
}

enum class AudiogramFrameLayout(val label: String) {
    CENTERED_CARD("Centered"),
    EDITORIAL_SPLIT("Editorial Split")
}

object AudiogramGrainPattern {
    data class GrainSpeck(
        val xFraction: Float,
        val yFraction: Float,
        val alpha: Float,
        val isBright: Boolean
    )

    fun sampleSpecks(count: Int = 180, seed: Int = 7331): List<GrainSpeck> {
        var state = seed.toLong() and 0xFFFFFFFFL
        return List(count.coerceIn(0, 600)) {
            state = (state * 1664525L + 1013904223L) and 0xFFFFFFFFL
            val x = (state and 0xFFFFL).toFloat() / 65535f
            state = (state * 1664525L + 1013904223L) and 0xFFFFFFFFL
            val y = (state and 0xFFFFL).toFloat() / 65535f
            state = (state * 1664525L + 1013904223L) and 0xFFFFFFFFL
            val a = 0.025f + ((state and 0xFFL).toFloat() / 255f) * 0.06f
            GrainSpeck(
                xFraction = x,
                yFraction = y,
                alpha = a,
                isBright = (state and 1L) == 0L
            )
        }
    }
}

data class AudiogramStyleConfig(
    val theme: AudiogramTheme = AudiogramTheme.MIDNIGHT_GLASS,
    val waveStyle: AudiogramWaveStyle = AudiogramWaveStyle.BARS,
    val captionPosition: AudiogramCaptionPosition = AudiogramCaptionPosition.BOTTOM,
    val captionScale: AudiogramCaptionScale = AudiogramCaptionScale.STANDARD,
    val fontStyle: AudiogramFontStyle = AudiogramFontStyle.SANS,
    val showWatermark: Boolean = false,
    val watermarkText: String = "",
    val watermarkPosition: AudiogramWatermarkPosition = AudiogramWatermarkPosition.TOP_END,
    val backgroundMode: AudiogramBackgroundMode = AudiogramBackgroundMode.THEME,
    val backgroundImagePath: String? = null,
    val backgroundBlurRadius: Float = DEFAULT_BLUR_RADIUS,
    val backgroundDimAlpha: Float = DEFAULT_DIM_ALPHA,
    val showParticles: Boolean = true,
    val showRadialGlow: Boolean = true,
    val showVignette: Boolean = true,
    val frameLayout: AudiogramFrameLayout = AudiogramFrameLayout.CENTERED_CARD,
    val showFilmGrain: Boolean = false
) {
    val sanitizedWatermark: String
        get() = watermarkText.trim().take(MAX_WATERMARK_LENGTH)

    val clampedBlurRadius: Float
        get() = backgroundBlurRadius.coerceIn(MIN_BLUR_RADIUS, MAX_BLUR_RADIUS)

    val clampedDimAlpha: Float
        get() = backgroundDimAlpha.coerceIn(MIN_DIM_ALPHA, MAX_DIM_ALPHA)

    companion object {
        const val MAX_WATERMARK_LENGTH = 36
        const val MIN_BLUR_RADIUS = 0f
        const val MAX_BLUR_RADIUS = 25f
        const val DEFAULT_BLUR_RADIUS = 16f
        const val MIN_DIM_ALPHA = 0f
        const val MAX_DIM_ALPHA = 0.80f
        const val DEFAULT_DIM_ALPHA = 0.45f

        fun fromNames(
            themeName: String?,
            waveStyleName: String?,
            captionPositionName: String?,
            captionScaleName: String?,
            fontStyleName: String? = null,
            showWatermark: Boolean = false,
            watermarkText: String? = null,
            watermarkPositionName: String? = null,
            backgroundModeName: String? = null,
            backgroundImagePath: String? = null,
            backgroundBlurRadius: Float = DEFAULT_BLUR_RADIUS,
            backgroundDimAlpha: Float = DEFAULT_DIM_ALPHA,
            showParticles: Boolean = true,
            showRadialGlow: Boolean = true,
            showVignette: Boolean = true,
            frameLayoutName: String? = null,
            showFilmGrain: Boolean = false
        ): AudiogramStyleConfig = AudiogramStyleConfig(
            theme = themeName?.let { runCatching { AudiogramTheme.valueOf(it) }.getOrNull() }
                ?: AudiogramTheme.MIDNIGHT_GLASS,
            waveStyle = waveStyleName?.let { runCatching { AudiogramWaveStyle.valueOf(it) }.getOrNull() }
                ?: AudiogramWaveStyle.BARS,
            captionPosition = captionPositionName?.let { runCatching { AudiogramCaptionPosition.valueOf(it) }.getOrNull() }
                ?: AudiogramCaptionPosition.BOTTOM,
            captionScale = captionScaleName?.let { runCatching { AudiogramCaptionScale.valueOf(it) }.getOrNull() }
                ?: AudiogramCaptionScale.STANDARD,
            fontStyle = fontStyleName?.let { runCatching { AudiogramFontStyle.valueOf(it) }.getOrNull() }
                ?: AudiogramFontStyle.SANS,
            showWatermark = showWatermark,
            watermarkText = watermarkText.orEmpty().trim().take(MAX_WATERMARK_LENGTH),
            watermarkPosition = watermarkPositionName?.let { runCatching { AudiogramWatermarkPosition.valueOf(it) }.getOrNull() }
                ?: AudiogramWatermarkPosition.TOP_END,
            backgroundMode = backgroundModeName?.let { runCatching { AudiogramBackgroundMode.valueOf(it) }.getOrNull() }
                ?: AudiogramBackgroundMode.THEME,
            backgroundImagePath = backgroundImagePath?.takeIf { it.isNotBlank() },
            backgroundBlurRadius = backgroundBlurRadius.coerceIn(MIN_BLUR_RADIUS, MAX_BLUR_RADIUS),
            backgroundDimAlpha = backgroundDimAlpha.coerceIn(MIN_DIM_ALPHA, MAX_DIM_ALPHA),
            showParticles = showParticles,
            showRadialGlow = showRadialGlow,
            showVignette = showVignette,
            frameLayout = frameLayoutName?.let { runCatching { AudiogramFrameLayout.valueOf(it) }.getOrNull() }
                ?: AudiogramFrameLayout.CENTERED_CARD,
            showFilmGrain = showFilmGrain
        )
    }
}
