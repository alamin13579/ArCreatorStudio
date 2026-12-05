package com.alaminitbd.onecreatorsoft.audio.mastering

import android.media.MediaCodecList
import android.media.MediaFormat

data class CodecSupportStatus(
    val wav16Supported: Boolean = true,
    val wav24Supported: Boolean = true,
    val aacM4aSupported: Boolean = false,
    val aacEncoderName: String? = null,
    val mp3Supported: Boolean = false,
    val mp3EncoderName: String? = null,
    val mp3UnavailableReason: String = "MP3 encoding is unavailable: Android MediaCodec does not provide an audio/mpeg hardware/software encoder and no native MP3 encoder (such as LAME/FFmpeg) is bundled."
)

/**
 * Inspects actual device MediaCodecList encoder capabilities rather than guessing or faking format support.
 */
object AudioCodecCapabilities {

    fun probeSupport(): CodecSupportStatus {
        var aacEncoder: String? = null
        var mp3Encoder: String? = null

        try {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            for (info in codecList.codecInfos) {
                if (!info.isEncoder) continue
                for (type in info.supportedTypes) {
                    if (type.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true) && aacEncoder == null) {
                        aacEncoder = info.name
                    }
                    if (type.equals(MediaFormat.MIMETYPE_AUDIO_MPEG, ignoreCase = true) && mp3Encoder == null) {
                        mp3Encoder = info.name
                    }
                }
            }
        } catch (_: Throwable) {
            // In pure JVM unit tests without Android MediaCodec service, MediaCodecList may throw or be unstubbed.
            // WAV PCM remains software-implemented in Kotlin; AAC/MP3 encoders remain null unless verified.
        }

        return CodecSupportStatus(
            wav16Supported = true,
            wav24Supported = true,
            aacM4aSupported = aacEncoder != null,
            aacEncoderName = aacEncoder,
            mp3Supported = mp3Encoder != null,
            mp3EncoderName = mp3Encoder
        )
    }

    fun isFormatSupported(format: MasteringExportFormat, support: CodecSupportStatus = probeSupport()): Boolean {
        return when (format) {
            MasteringExportFormat.WAV_16 -> support.wav16Supported
            MasteringExportFormat.WAV_24 -> support.wav24Supported
            MasteringExportFormat.AAC_M4A -> support.aacM4aSupported
            MasteringExportFormat.MP3_UNAVAILABLE -> support.mp3Supported
        }
    }

    fun estimateExportSizeBytes(
        durationMs: Long,
        sampleRate: Int,
        channels: Int,
        format: MasteringExportFormat,
        aacBitrateKbps: Int
    ): Long {
        if (durationMs <= 0L) return 0L
        val seconds = durationMs / 1000.0
        return when (format) {
            MasteringExportFormat.WAV_16 -> 44L + (seconds * sampleRate * channels * 2).toLong()
            MasteringExportFormat.WAV_24 -> 44L + (seconds * sampleRate * channels * 3).toLong()
            MasteringExportFormat.AAC_M4A,
            MasteringExportFormat.MP3_UNAVAILABLE -> {
                val payload = (seconds * (aacBitrateKbps.coerceIn(64, 320) * 1000.0 / 8.0)).toLong()
                // MP4/M4A container overhead (~2%)
                payload + (payload / 50L) + 2048L
            }
        }
    }
}
