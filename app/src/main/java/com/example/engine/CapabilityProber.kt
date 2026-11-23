package com.example.engine

import android.media.MediaCodecList
import android.media.MediaFormat
import com.example.domain.OutputFormat

data class CodecInfo(
    val name: String,
    val mimeType: String,
    val isEncoder: Boolean,
    val isHardwareAccelerated: Boolean
)

data class ProbedCapabilities(
    val hasAac: Boolean,
    val hasFlac: Boolean,
    val hasOpus: Boolean,
    val hasMp3: Boolean,
    val hardwareEncoderCount: Int = 0,
    val softwareEncoderCount: Int = 0,
    val decoderCount: Int = 0,
    val supportedFormats: List<OutputFormat>
)

object CapabilityProber {

    fun probeSystemCodecs(): List<CodecInfo> {
        val list = mutableListOf<CodecInfo>()
        val codecList = MediaCodecList(MediaCodecList.ALL_CODECS)
        for (info in codecList.codecInfos) {
            val isEncoder = info.isEncoder
            for (type in info.supportedTypes) {
                if (type.startsWith("audio/")) {
                    val isHw = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        info.isHardwareAccelerated
                    } else {
                        !info.name.startsWith("OMX.google.") && !info.name.startsWith("c2.android.")
                    }
                    list.add(CodecInfo(name = info.name, mimeType = type, isEncoder = isEncoder, isHardwareAccelerated = isHw))
                }
            }
        }
        return list
    }

    fun probe(): ProbedCapabilities {
        val codecs = probeSystemCodecs()
        val encoderCodecs = codecs.filter { it.isEncoder }
        val decoderCodecs = codecs.filterNot { it.isEncoder }
        val encoders = encoderCodecs.map { it.mimeType.lowercase() }.toSet()
        val hasAac = encoders.any { it.contains("mp4a-latm") || it.contains("aac") }
        val hasFlac = encoders.contains(MediaFormat.MIMETYPE_AUDIO_FLAC.lowercase())
        val hasOpus = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q &&
            (encoders.contains(MediaFormat.MIMETYPE_AUDIO_OPUS.lowercase()) || encoders.contains("audio/opus"))
        val hasMp3 = encoders.contains(MediaFormat.MIMETYPE_AUDIO_MPEG.lowercase()) ||
            encoders.any { it.contains("mp3") }
        return ProbedCapabilities(
            hasAac = hasAac,
            hasFlac = hasFlac,
            hasOpus = hasOpus,
            hasMp3 = hasMp3,
            hardwareEncoderCount = encoderCodecs.count { it.isHardwareAccelerated },
            softwareEncoderCount = encoderCodecs.count { !it.isHardwareAccelerated },
            decoderCount = decoderCodecs.size,
            supportedFormats = buildSupportedFormats(hasMp3 = hasMp3, hasFlac = hasFlac, hasOpus = hasOpus)
        )
    }

    private fun buildSupportedFormats(
        hasMp3: Boolean,
        hasFlac: Boolean,
        hasOpus: Boolean
    ): List<OutputFormat> {
        val supported = mutableListOf<OutputFormat>()
        supported.add(OutputFormat.ORIGINAL)
        supported.add(OutputFormat.WAV)
        supported.add(OutputFormat.M4A)
        if (hasMp3) supported.add(OutputFormat.MP3)
        if (hasFlac) supported.add(OutputFormat.FLAC)
        if (hasOpus) supported.add(OutputFormat.OGG)
        return supported
    }

    /**
     * Determines which output formats can be produced natively on this specific device.
     */
    fun supportedOutputFormats(): List<OutputFormat> {
        val caps = probe()
        return caps.supportedFormats
    }
}
