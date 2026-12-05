package com.alaminitbd.onecreatorsoft.audio.dsp

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Peak-Safe RMS Loudness Normalizer.
 * Computes exact safe gain within target RMS & peak ceiling, preventing clipping.
 */
object LoudnessNormalizer {

    data class NormalizationResult(
        val appliedGainDb: Float,
        val beforeRmsDb: Float,
        val afterPeakDb: Float
    )

    fun normalizeFloatBuffer(
        samples: FloatArray,
        sampleRate: Int,
        channels: Int,
        config: NormalizationConfig
    ): NormalizationResult {
        if (!config.enabled || samples.isEmpty()) {
            val analysis = LoudnessAnalyzer.analyzeFloatBuffer(samples, sampleRate, channels)
            return NormalizationResult(0f, analysis.rmsDb, analysis.samplePeakDb)
        }

        val analysis = LoudnessAnalyzer.analyzeFloatBuffer(
            samples = samples,
            sampleRate = sampleRate,
            channels = channels,
            targetRmsDb = config.targetRmsDb,
            peakCeilingDb = config.peakCeilingDb
        )
        val safeGainDb = analysis.suggestedSafeGainDb
        val gainLin = PcmAudioUtils.dbToLinear(safeGainDb)
        val ceilingLin = PcmAudioUtils.dbToLinear(config.peakCeilingDb.coerceIn(-12f, -0.05f))

        var peakAfter = 0f
        for (i in samples.indices) {
            var v = PcmAudioUtils.sanitize(samples[i]) * gainLin
            if (abs(v) > ceilingLin) {
                v = if (v >= 0f) ceilingLin else -ceilingLin
            }
            samples[i] = v
            if (abs(v) > peakAfter) peakAfter = abs(v)
        }

        return NormalizationResult(
            appliedGainDb = safeGainDb,
            beforeRmsDb = analysis.rmsDb,
            afterPeakDb = PcmAudioUtils.linearToDb(peakAfter)
        )
    }

    /**
     * Streams a raw 16-bit PCM file into a normalized output PCM file using pre-measured or two-pass gain.
     */
    fun normalizeRawPcmFile(
        inputPcm: File,
        outputPcm: File,
        sampleRate: Int,
        channels: Int,
        config: NormalizationConfig,
        onProgress: ((Float) -> Unit)? = null
    ): Float {
        if (!inputPcm.exists() || inputPcm.length() <= 0L) return 0f
        val byteLen = inputPcm.length()

        val bufferBytes = ByteArray(16384)
        val floatBuf = FloatArray(8192)

        // Pass 1: Measure exact RMS & Peak on raw PCM
        var sumSq = 0.0
        var totalSamples = 0L
        var peakAbs = 0f

        FileInputStream(inputPcm).use { fis ->
            var read: Int
            var bytesReadTotal = 0L
            while (fis.read(bufferBytes).also { read = it } > 0) {
                val count = PcmAudioUtils.pcm16BytesToFloats(bufferBytes, read, floatBuf)
                for (i in 0 until count) {
                    val v = PcmAudioUtils.sanitize(floatBuf[i])
                    val absV = abs(v)
                    if (absV > peakAbs) peakAbs = absV
                    sumSq += (v * v).toDouble()
                    totalSamples++
                }
                bytesReadTotal += read
                onProgress?.invoke((bytesReadTotal.toFloat() / byteLen.toFloat()) * 0.45f)
            }
        }

        val rmsLin = if (totalSamples > 0L) kotlin.math.sqrt(sumSq / totalSamples).toFloat() else 0f
        val rmsDb = PcmAudioUtils.linearToDb(rmsLin)
        val peakDb = PcmAudioUtils.linearToDb(peakAbs)

        val safeGainDb = if (config.enabled) {
            LoudnessAnalyzer.computeSafeGainDb(rmsDb, peakDb, config.targetRmsDb, config.peakCeilingDb)
        } else 0f
        val gainLin = PcmAudioUtils.dbToLinear(safeGainDb)
        val ceilingLin = PcmAudioUtils.dbToLinear(config.peakCeilingDb.coerceIn(-12f, -0.05f))

        // Pass 2: Apply exact linear gain with ceiling clamp
        val outBytes = ByteArray(16384)
        FileInputStream(inputPcm).use { fis ->
            FileOutputStream(outputPcm).use { fos ->
                var read: Int
                var writtenTotal = 0L
                while (fis.read(bufferBytes).also { read = it } > 0) {
                    val count = PcmAudioUtils.pcm16BytesToFloats(bufferBytes, read, floatBuf)
                    for (i in 0 until count) {
                        var v = PcmAudioUtils.sanitize(floatBuf[i]) * gainLin
                        if (abs(v) > ceilingLin) {
                            v = if (v >= 0f) ceilingLin else -ceilingLin
                        }
                        floatBuf[i] = v
                    }
                    val (bCount, _) = PcmAudioUtils.floatsToPcm16Bytes(floatBuf, count, outBytes)
                    fos.write(outBytes, 0, bCount)
                    writtenTotal += bCount
                    onProgress?.invoke(0.45f + (writtenTotal.toFloat() / max(1L, byteLen).toFloat()) * 0.55f)
                }
                fos.flush()
            }
        }

        return safeGainDb
    }
}
