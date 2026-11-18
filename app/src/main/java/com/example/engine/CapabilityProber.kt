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
        val hasOpus = encoders.contains(MediaFormat.MIMETYPE_AUDIO_OPUS.lowercase()) || encoders.contains("audio/opus")
        return ProbedCapabilities(
            hasAac = hasAac,
            hasFlac = hasFlac,
            hasOpus = hasOpus,
            hasMp3 = true,
            hardwareEncoderCount = encoderCodecs.count { it.isHardwareAccelerated },
            softwareEncoderCount = encoderCodecs.count { !it.isHardwareAccelerated },
            decoderCount = decoderCodecs.size,
            supportedFormats = supportedOutputFormats()
        )
    }

    /**
     * Determines which output formats can be produced on this specific device.
     */
    fun supportedOutputFormats(): List<OutputFormat> {
        val codecs = probeSystemCodecs()
        val encoders = codecs.filter { it.isEncoder }.map { it.mimeType.lowercase() }.toSet()

        val supported = mutableListOf<OutputFormat>()
        // Original stream copy and WAV PCM are always universally supported
        supported.add(OutputFormat.ORIGINAL)
        supported.add(OutputFormat.WAV)
        supported.add(OutputFormat.M4A) // AAC encoder is standard on Android
        supported.add(OutputFormat.MP3) // Handled via our hardware & software pipeline

        if (encoders.contains(MediaFormat.MIMETYPE_AUDIO_FLAC.lowercase())) {
            supported.add(OutputFormat.FLAC)
        }
        if (encoders.contains(MediaFormat.MIMETYPE_AUDIO_VORBIS.lowercase()) || encoders.contains(MediaFormat.MIMETYPE_AUDIO_OPUS.lowercase())) {
            supported.add(OutputFormat.OGG)
        }
        return supported
    }
}
