package com.example.dsp

data class FftCalibration(
    val gain: Float = DEFAULT_GAIN,
    val noiseFloor: Float = DEFAULT_NOISE_FLOOR,
    val smoothing: Float = DEFAULT_SMOOTHING
) {
    fun clamped(): FftCalibration = FftCalibration(
        gain = gain.coerceIn(MIN_GAIN, MAX_GAIN),
        noiseFloor = noiseFloor.coerceIn(MIN_FLOOR, MAX_FLOOR),
        smoothing = smoothing.coerceIn(MIN_SMOOTHING, MAX_SMOOTHING)
    )

    fun apply(rawBands: List<Float>, prevSmoothed: List<Float>? = null): List<Float> {
        val c = clamped()
        val floorDenom = (1f - c.noiseFloor).coerceAtLeast(0.05f)
        return List(rawBands.size) { idx ->
            val raw = rawBands[idx].coerceIn(0f, 1f)
            val gated = if (raw <= c.noiseFloor) {
                0f
            } else {
                ((raw - c.noiseFloor) / floorDenom).coerceIn(0f, 1f)
            }
            val boosted = (gated * c.gain).coerceIn(0.04f, 1f)
            val prev = prevSmoothed?.getOrNull(idx)
            if (prev == null || c.smoothing <= 0f) {
                boosted
            } else {
                (prev * c.smoothing + boosted * (1f - c.smoothing)).coerceIn(0.04f, 1f)
            }
        }
    }

    companion object {
        const val DEFAULT_GAIN = 1.0f
        const val MIN_GAIN = 0.5f
        const val MAX_GAIN = 2.5f

        const val DEFAULT_NOISE_FLOOR = 0.0f
        const val MIN_FLOOR = 0.0f
        const val MAX_FLOOR = 0.30f

        const val DEFAULT_SMOOTHING = 0.35f
        const val MIN_SMOOTHING = 0.0f
        const val MAX_SMOOTHING = 0.85f
    }
}
