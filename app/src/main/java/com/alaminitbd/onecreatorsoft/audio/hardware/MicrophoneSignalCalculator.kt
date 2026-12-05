package com.alaminitbd.onecreatorsoft.audio.hardware

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Pure mathematical DSP calculations for real-time PCM audio input telemetry.
 * Operates on 16-bit signed linear PCM samples. Zero fake or simulated values.
 */
object MicrophoneSignalCalculator {

    const val DEFAULT_CLIP_THRESHOLD_16BIT = 32760 // Near full scale 32767 (~ -0.002 dBFS)
    const val DEFAULT_SILENCE_THRESHOLD_DB = -55.0f // Standard studio vocal silence floor
    const val MIN_DB = -96.0f // 16-bit theoretical dynamic range floor

    /**
     * Calculates genuine Root-Mean-Square (RMS) amplitude from signed 16-bit PCM samples.
     * RMS = sqrt(sum(sample^2) / sample_count), normalized to [0.0f, 1.0f].
     */
    fun calculateRms(samples: ShortArray, length: Int = samples.size): Float {
        if (samples.isEmpty() || length <= 0) return 0f
        val safeLen = length.coerceAtMost(samples.size)
        var sumSquares = 0.0
        for (i in 0 until safeLen) {
            val sampleVal = samples[i].toDouble()
            sumSquares += sampleVal * sampleVal
        }
        val meanSquare = sumSquares / safeLen.toDouble()
        val rmsRaw = sqrt(meanSquare)
        return (rmsRaw / 32768.0).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Calculates maximum absolute sample amplitude from signed 16-bit PCM samples.
     * Normalized output: [0.0f, 1.0f].
     */
    fun calculatePeak(samples: ShortArray, length: Int = samples.size): Float {
        if (samples.isEmpty() || length <= 0) return 0f
        val safeLen = length.coerceAtMost(samples.size)
        var maxAbs = 0
        for (i in 0 until safeLen) {
            val raw = samples[i].toInt()
            // Handle Short.MIN_VALUE (-32768) cleanly without Int overflow
            val mag = if (raw == Int.MIN_VALUE) 32768 else abs(raw)
            if (mag > maxAbs) {
                maxAbs = mag
            }
        }
        return (maxAbs.toFloat() / 32768f).coerceIn(0f, 1f)
    }

    /**
     * Converts normalized linear amplitude (0.0 to 1.0) into dBFS (-96.0 to 0.0).
     */
    fun amplitudeToDb(normalizedAmp: Float): Float {
        if (normalizedAmp.isNaN() || normalizedAmp <= 0.000015f) {
            return MIN_DB
        }
        val db = 20.0f * log10(normalizedAmp)
        return db.coerceIn(MIN_DB, 0.0f)
    }

    /**
     * Determines whether digital clipping occurred using configurable sample threshold.
     */
    fun checkClipping(
        samples: ShortArray,
        length: Int = samples.size,
        thresholdSample: Int = DEFAULT_CLIP_THRESHOLD_16BIT
    ): Boolean {
        if (samples.isEmpty() || length <= 0) return false
        val safeLen = length.coerceAtMost(samples.size)
        val safeThreshold = thresholdSample.coerceIn(1, 32768)
        for (i in 0 until safeLen) {
            if (abs(samples[i].toInt()) >= safeThreshold) {
                return true
            }
        }
        return false
    }

    /**
     * Checks if current RMS level is at or below silence threshold.
     */
    fun checkSilence(rmsDb: Float, thresholdDb: Float = DEFAULT_SILENCE_THRESHOLD_DB): Boolean {
        if (rmsDb.isNaN()) return true
        return rmsDb <= thresholdDb
    }

    /**
     * Converts little-endian 16-bit PCM bytes into ShortArray safely.
     * Drops trailing odd byte if an incomplete frame is encountered.
     */
    fun bytesToShorts(bytes: ByteArray, bytesRead: Int, destination: ShortArray): Int {
        if (bytes.isEmpty() || bytesRead <= 1 || destination.isEmpty()) return 0
        val usableBytes = bytesRead.coerceAtMost(bytes.size)
        val shortCount = usableBytes / 2
        val safeCount = shortCount.coerceAtMost(destination.size)
        for (i in 0 until safeCount) {
            val bLow = bytes[i * 2].toInt() and 0xFF
            val bHigh = bytes[i * 2 + 1].toInt()
            destination[i] = ((bHigh shl 8) or bLow).toShort()
        }
        return safeCount
    }
}
