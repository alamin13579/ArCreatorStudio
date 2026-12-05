package com.alaminitbd.onecreatorsoft.audio.dsp

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/**
 * Common interface for modular sample-level audio DSP processors.
 * Implementations operate on normalized Float32 samples in [-1.0f, 1.0f] (with headroom above +/-1.0f preserved internally)
 * and avoid per-block heap allocations inside audio processing loops.
 */
interface DspProcessor {
    val id: String
    val isEnabled: Boolean

    fun prepare(sampleRate: Int, channels: Int)

    /**
     * Processes [frameCount] interleaved frames in [interleavedBuffer] in-place.
     * Length used = frameCount * channels.
     */
    fun processFrameBlock(interleavedBuffer: FloatArray, frameCount: Int, channels: Int)

    fun reset()
}

data class WavMetadata(
    val sampleRate: Int,
    val channels: Int,
    val bitDepth: Int,
    val dataOffsetBytes: Long,
    val dataSizeBytes: Long
) {
    val frameCount: Long
        get() {
            val bytesPerSample = (bitDepth / 8).coerceAtLeast(1)
            val bytesPerFrame = (channels.coerceIn(1, 2) * bytesPerSample).coerceAtLeast(2)
            return dataSizeBytes / bytesPerFrame
        }

    val durationMs: Long
        get() = if (sampleRate > 0) (frameCount * 1000L) / sampleRate else 0L
}

object PcmAudioUtils {

    const val MIN_DB = -96.0f

    inline fun sanitize(value: Float): Float {
        return if (value.isFinite()) value else 0.0f
    }

    fun sanitizeWithCount(buffer: FloatArray, sampleCount: Int): Long {
        var count = 0L
        val safeLen = sampleCount.coerceAtMost(buffer.size)
        for (i in 0 until safeLen) {
            val v = buffer[i]
            if (!v.isFinite()) {
                buffer[i] = 0.0f
                count++
            }
        }
        return count
    }

    fun dbToLinear(db: Float): Float {
        if (!db.isFinite() || db <= MIN_DB) return 0.0f
        return 10.0.pow((db / 20.0)).toFloat()
    }

    fun linearToDb(linear: Float): Float {
        if (!linear.isFinite()) return MIN_DB
        val absLin = abs(linear)
        if (absLin <= 0.000015f) return MIN_DB
        return (20.0f * log10(absLin)).coerceIn(MIN_DB, 24.0f)
    }

    /**
     * Converts little-endian signed 16-bit PCM byte buffer into normalized Float32 [-1.0, 1.0].
     * Returns actual sample count converted.
     */
    fun pcm16BytesToFloats(
        srcBytes: ByteArray,
        bytesRead: Int,
        dstFloats: FloatArray
    ): Int {
        if (bytesRead <= 1 || srcBytes.isEmpty() || dstFloats.isEmpty()) return 0
        val usableBytes = bytesRead.coerceAtMost(srcBytes.size)
        val sampleCount = (usableBytes / 2).coerceAtMost(dstFloats.size)
        for (i in 0 until sampleCount) {
            val lo = srcBytes[i * 2].toInt() and 0xFF
            val hi = srcBytes[i * 2 + 1].toInt()
            val pcm16 = ((hi shl 8) or lo).toShort().toInt()
            dstFloats[i] = pcm16 / 32768.0f
        }
        return sampleCount
    }

    /**
     * Converts little-endian signed 24-bit PCM byte buffer into normalized Float32 [-1.0, 1.0].
     * Returns actual sample count converted.
     */
    fun pcm24BytesToFloats(
        srcBytes: ByteArray,
        bytesRead: Int,
        dstFloats: FloatArray
    ): Int {
        if (bytesRead < 3 || srcBytes.isEmpty() || dstFloats.isEmpty()) return 0
        val usableBytes = bytesRead.coerceAtMost(srcBytes.size)
        val sampleCount = (usableBytes / 3).coerceAtMost(dstFloats.size)
        for (i in 0 until sampleCount) {
            val b0 = srcBytes[i * 3].toInt() and 0xFF
            val b1 = srcBytes[i * 3 + 1].toInt() and 0xFF
            val b2 = srcBytes[i * 3 + 2].toInt() // Signed MSB for sign extension
            val pcm24 = (b2 shl 16) or (b1 shl 8) or b0
            dstFloats[i] = (pcm24 / 8388608.0f).coerceIn(-1.0f, 1.0f)
        }
        return sampleCount
    }

    fun pcmBytesToFloats(
        srcBytes: ByteArray,
        bytesRead: Int,
        dstFloats: FloatArray,
        bitDepth: Int
    ): Int {
        return when (bitDepth) {
            24 -> pcm24BytesToFloats(srcBytes, bytesRead, dstFloats)
            else -> pcm16BytesToFloats(srcBytes, bytesRead, dstFloats)
        }
    }

    /**
     * Converts normalized Float32 samples to little-endian signed 16-bit PCM bytes.
     * Clamps strictly within [-32768, 32767] and sanitizes NaN/Infinity safely.
     * Returns pair(bytesWritten, clippedOrSanitizedCount).
     */
    fun floatsToPcm16Bytes(
        srcFloats: FloatArray,
        sampleCount: Int,
        dstBytes: ByteArray
    ): Pair<Int, Long> {
        if (sampleCount <= 0 || srcFloats.isEmpty() || dstBytes.isEmpty()) return Pair(0, 0L)
        val safeCount = sampleCount.coerceAtMost(srcFloats.size).coerceAtMost(dstBytes.size / 2)
        var nonFiniteOrClipped = 0L
        for (i in 0 until safeCount) {
            var sample = srcFloats[i]
            if (!sample.isFinite()) {
                sample = 0f
                nonFiniteOrClipped++
            }
            val scaled = (sample * 32767.0f)
            val intSample = when {
                scaled >= 32767.0f -> {
                    if (scaled > 32767.5f) nonFiniteOrClipped++
                    32767
                }
                scaled <= -32768.0f -> {
                    if (scaled < -32768.5f) nonFiniteOrClipped++
                    -32768
                }
                else -> kotlin.math.round(scaled).toInt()
            }
            dstBytes[i * 2] = (intSample and 0xFF).toByte()
            dstBytes[i * 2 + 1] = ((intSample shr 8) and 0xFF).toByte()
        }
        return Pair(safeCount * 2, nonFiniteOrClipped)
    }

    /**
     * Converts normalized Float32 samples to little-endian signed 24-bit PCM bytes.
     * Clamps strictly within [-8388608, 8388607] and sanitizes NaN/Infinity safely.
     * Returns pair(bytesWritten, clippedOrSanitizedCount).
     */
    fun floatsToPcm24Bytes(
        srcFloats: FloatArray,
        sampleCount: Int,
        dstBytes: ByteArray
    ): Pair<Int, Long> {
        if (sampleCount <= 0 || srcFloats.isEmpty() || dstBytes.isEmpty()) return Pair(0, 0L)
        val safeCount = sampleCount.coerceAtMost(srcFloats.size).coerceAtMost(dstBytes.size / 3)
        var nonFiniteOrClipped = 0L
        for (i in 0 until safeCount) {
            var sample = srcFloats[i]
            if (!sample.isFinite()) {
                sample = 0f
                nonFiniteOrClipped++
            }
            val scaled = sample.toDouble() * 8388607.0
            val intSample = when {
                scaled >= 8388607.0 -> {
                    if (scaled > 8388607.5) nonFiniteOrClipped++
                    8388607
                }
                scaled <= -8388608.0 -> {
                    if (scaled < -8388608.5) nonFiniteOrClipped++
                    -8388608
                }
                else -> kotlin.math.round(scaled).toInt()
            }
            dstBytes[i * 3] = (intSample and 0xFF).toByte()
            dstBytes[i * 3 + 1] = ((intSample shr 8) and 0xFF).toByte()
            dstBytes[i * 3 + 2] = ((intSample shr 16) and 0xFF).toByte()
        }
        return Pair(safeCount * 3, nonFiniteOrClipped)
    }

    /**
     * Parses a RIFF/WAVE file, locating fmt and data chunks accurately even when extra metadata chunks exist.
     * Supports uncompressed PCM 16-bit and 24-bit WAV containers.
     */
    fun parseWavMetadata(wavFile: File): WavMetadata? {
        if (!wavFile.exists() || wavFile.length() < 44L) return null
        return try {
            RandomAccessFile(wavFile, "r").use { raf ->
                val header12 = ByteArray(12)
                if (raf.read(header12) != 12) return null
                val riff = String(header12, 0, 4)
                val wave = String(header12, 8, 4)
                if (riff != "RIFF" || wave != "WAVE") return null

                var sampleRate = 48000
                var channels = 1
                var bitDepth = 16
                var foundFmt = false
                var dataOffset = -1L
                var dataSize = 0L

                val chunkHeader = ByteArray(8)
                val fileLen = raf.length()
                while (raf.filePointer + 8 <= fileLen) {
                    if (raf.read(chunkHeader) != 8) break
                    val chunkId = String(chunkHeader, 0, 4)
                    val chunkSize = readLeInt32Unsigned(chunkHeader, 4)
                    val payloadPos = raf.filePointer

                    if (chunkId == "fmt ") {
                        if (chunkSize >= 16 && payloadPos + 16 <= fileLen) {
                            val fmtBuf = ByteArray(16)
                            raf.readFully(fmtBuf)
                            val audioFormat = readLeInt16(fmtBuf, 0)
                            if (audioFormat != 1) return null // Support uncompressed PCM only
                            channels = readLeInt16(fmtBuf, 2).coerceIn(1, 2)
                            sampleRate = readLeInt32(fmtBuf, 4).coerceIn(8000, 192000)
                            bitDepth = readLeInt16(fmtBuf, 14)
                            if (bitDepth != 16 && bitDepth != 24) return null
                            foundFmt = true
                        }
                        val nextPos = payloadPos + chunkSize + (chunkSize and 1L)
                        raf.seek(nextPos.coerceAtMost(fileLen))
                    } else if (chunkId == "data") {
                        dataOffset = payloadPos
                        dataSize = chunkSize.coerceAtMost((fileLen - payloadPos).coerceAtLeast(0L))
                        break
                    } else {
                        val nextPos = payloadPos + chunkSize + (chunkSize and 1L)
                        raf.seek(nextPos.coerceAtMost(fileLen))
                    }
                }

                if (!foundFmt || dataOffset < 0 || dataSize <= 0L) {
                    null
                } else {
                    WavMetadata(
                        sampleRate = sampleRate,
                        channels = channels,
                        bitDepth = bitDepth,
                        dataOffsetBytes = dataOffset,
                        dataSizeBytes = dataSize
                    )
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    fun buildWavHeader(
        pcmDataSizeBytes: Long,
        sampleRate: Int,
        channels: Int,
        bitDepth: Int = 16
    ): ByteArray {
        val totalDataLen = pcmDataSizeBytes + 36L
        val byteRate = sampleRate.toLong() * channels * (bitDepth / 8)
        val blockAlign = channels * (bitDepth / 8)

        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xffL).toByte()
        header[5] = ((totalDataLen shr 8) and 0xffL).toByte()
        header[6] = ((totalDataLen shr 16) and 0xffL).toByte()
        header[7] = ((totalDataLen shr 24) and 0xffL).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
        header[20] = 1; header[21] = 0
        header[22] = channels.toByte(); header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xffL).toByte()
        header[29] = ((byteRate shr 8) and 0xffL).toByte()
        header[30] = ((byteRate shr 16) and 0xffL).toByte()
        header[31] = ((byteRate shr 24) and 0xffL).toByte()
        header[32] = blockAlign.toByte(); header[33] = 0
        header[34] = bitDepth.toByte(); header[35] = 0
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (pcmDataSizeBytes and 0xffL).toByte()
        header[41] = ((pcmDataSizeBytes shr 8) and 0xffL).toByte()
        header[42] = ((pcmDataSizeBytes shr 16) and 0xffL).toByte()
        header[43] = ((pcmDataSizeBytes shr 24) and 0xffL).toByte()
        return header
    }

    fun writeRawPcmToWav(
        pcmFile: File,
        wavFile: File,
        sampleRate: Int,
        channels: Int,
        bitDepth: Int = 16
    ) {
        val pcmSize = pcmFile.length()
        val header = buildWavHeader(pcmSize, sampleRate, channels, bitDepth)
        FileOutputStream(wavFile).use { fos ->
            fos.write(header)
            FileInputStream(pcmFile).use { fis ->
                val buf = ByteArray(64 * 1024)
                var read: Int
                while (fis.read(buf).also { read = it } != -1) {
                    fos.write(buf, 0, read)
                }
            }
            fos.flush()
        }
    }

    private fun readLeInt16(buf: ByteArray, offset: Int): Int {
        return (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readLeInt32(buf: ByteArray, offset: Int): Int {
        return (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun readLeInt32Unsigned(buf: ByteArray, offset: Int): Long {
        return ((buf[offset].toLong() and 0xFFL) or
            ((buf[offset + 1].toLong() and 0xFFL) shl 8) or
            ((buf[offset + 2].toLong() and 0xFFL) shl 16) or
            ((buf[offset + 3].toLong() and 0xFFL) shl 24))
    }
}
