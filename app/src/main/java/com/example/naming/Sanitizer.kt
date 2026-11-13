package com.example.naming

object Sanitizer {
    private val ILLEGAL_CHARS = Regex("""[/\:*?"<>|\x00-\x1F]""")
    private val MULTI_SPACE = Regex("""\s+""")
    private val PREFIX_PATTERNS = Regex("""^(VID_|IMG_|WhatsApp Video |AUD_|RECORDING_)+""", RegexOption.IGNORE_CASE)
    private val TRAILING_INDEX = Regex("""\s*\(\d+\)$""")

    /**
     * Sanitizes a file base name by removing illegal filesystem characters,
     * collapsing whitespace, and optionally stripping device camera/messenger prefixes.
     */
    fun sanitize(raw: String, cleanPrefixes: Boolean = true): String {
        var clean = raw.trim()
        if (cleanPrefixes) {
            clean = clean.replace(PREFIX_PATTERNS, "")
            clean = clean.replace(TRAILING_INDEX, "")
        }
        clean = clean.replace(ILLEGAL_CHARS, "_")
            .replace(MULTI_SPACE, " ")
            .trim('.', ' ')

        if (clean.isBlank()) {
            clean = "audio_clip"
        }

        // Limit to 200 bytes for filesystem safety
        val bytes = clean.toByteArray(Charsets.UTF_8)
        if (bytes.size > 200) {
            clean = String(bytes.sliceArray(0 until 200), Charsets.UTF_8).substringBeforeLast(" ")
            if (clean.isBlank()) clean = "audio_clip"
        }
        return clean
    }
}
