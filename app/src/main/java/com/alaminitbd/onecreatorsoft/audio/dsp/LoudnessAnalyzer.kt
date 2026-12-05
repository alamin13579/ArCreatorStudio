package com.alaminitbd.onecreatorsoft.audio.dsp

import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Genuine audio loudness and signal integrity analyzer.
 * Computes exact Sample RMS (dBFS), Sample Peak (dBFS), clipping sample counts,
 * silence regions, crest factor, and clipping-safe normalization headroom.
 *
 * Explicitly does NOT fabricate ITU-R BS.1770 LUFS values.
 */
object LoudnessAnalyzer {

    private const val SILENCE_THRESHOLD_DB = -55.0f
    private const val MIN_SILENCE_REGION_MS = 250L
    private const val PCM16_CLIP_SAMPLE_THRESHOLD = 32760

    fun analyzeWavFile(
        wavFile: File,
        targetRmsDb: Float = -18.0f,
        peakCeilingDb: Float = -1.0f
    ): LoudnessAnalysisResult? {
        val meta = PcmAudioUtils.parseWavMetadata(wavFile) ?: return null
        val bytesPerSample = (meta.bitDepth / 8).coerceAtLeast(2)
        val bytesPerFrame = meta.channels * bytesPerSample
        if (bytesPerFrame <= 0 || meta.dataSizeBytes <= 0L) return null

        val blockFrames = 4096
        val byteBuf = ByteArray(blockFrames * bytesPerFrame)
        val floatBuf = FloatArray(blockFrames * meta.channels)

        var sumSquares = 0.0
        var totalSampleCount = 0L
        var peakAbsLin = 0f
        var clipCount = 0L

        // Silence region tracking in 50ms windows
        val silenceWindowFrames = (meta.sampleRate / 20).coerceAtLeast(1)
        var winSqAcc = 0.0
        var winFramesAcc = 0
        var inSilenceRun = false
        var currentSilenceFrames = 0L
        var silenceRegionsCount = 0
        var totalSilenceFrames = 0L

        RandomAccessFile(wavFile, "r").use { raf ->
            raf.seek(meta.dataOffsetBytes)
            var remainingBytes = meta.dataSizeBytes
            while (remainingBytes > 0) {
                val toRead = min(byteBuf.size.toLong(), remainingBytes).toInt()
                val read = raf.read(byteBuf, 0, toRead)
                if (read <= 0) break
                remainingBytes -= read

                val samplesRead = PcmAudioUtils.pcmBytesToFloats(byteBuf, read, floatBuf, meta.bitDepth)
                val framesRead = samplesRead / meta.channels

                for (i in 0 until samplesRead) {
                    val s = PcmAudioUtils.sanitize(floatBuf[i])
                    val absS = abs(s)
                    if (absS > peakAbsLin) peakAbsLin = absS
                    if (absS >= (PCM16_CLIP_SAMPLE_THRESHOLD / 32768f)) clipCount++
                    sumSquares += (s * s).toDouble()
                    totalSampleCount++
                }

                for (f in 0 until framesRead) {
                    val base = f * meta.channels
                    var frameEnergy = 0.0
                    for (c in 0 until meta.channels) {
                        val v = floatBuf[base + c]
                        frameEnergy += (v * v).toDouble()
                    }
                    winSqAcc += frameEnergy / meta.channels
                    winFramesAcc++

                    if (winFramesAcc >= silenceWindowFrames) {
                        val winRms = sqrt(winSqAcc / winFramesAcc).toFloat()
                        val winDb = PcmAudioUtils.linearToDb(winRms)
                        if (winDb <= SILENCE_THRESHOLD_DB) {
                            currentSilenceFrames += winFramesAcc
                            inSilenceRun = true
                        } else if (inSilenceRun) {
                            val runMs = (currentSilenceFrames * 1000L) / meta.sampleRate
                            if (runMs >= MIN_SILENCE_REGION_MS) {
                                silenceRegionsCount++
                                totalSilenceFrames += currentSilenceFrames
                            }
                            inSilenceRun = false
                            currentSilenceFrames = 0L
                        }
                        winSqAcc = 0.0
                        winFramesAcc = 0
                    }
                }
            }
        }

        if (inSilenceRun && currentSilenceFrames > 0L) {
            val runMs = (currentSilenceFrames * 1000L) / meta.sampleRate
            if (runMs >= MIN_SILENCE_REGION_MS) {
                silenceRegionsCount++
                totalSilenceFrames += currentSilenceFrames
            }
        }

        val rmsLin = if (totalSampleCount > 0L) sqrt(sumSquares / totalSampleCount).toFloat() else 0f
        val rmsDb = PcmAudioUtils.linearToDb(rmsLin)
        val peakDb = PcmAudioUtils.linearToDb(peakAbsLin)
        val peakHeadroomDb = (0f - peakDb).coerceAtLeast(0f)
        val crestDb = (peakDb - rmsDb).coerceAtLeast(0f)
        val safeGainDb = computeSafeGainDb(rmsDb, peakDb, targetRmsDb, peakCeilingDb)

        return LoudnessAnalysisResult(
            sampleRate = meta.sampleRate,
            channels = meta.channels,
            totalFrames = meta.frameCount,
            durationMs = meta.durationMs,
            rmsLinear = rmsLin,
            rmsDb = rmsDb,
            samplePeakLinear = peakAbsLin,
            samplePeakDb = peakDb,
            clippingSampleCount = clipCount,
            silenceRegionsCount = silenceRegionsCount,
            totalSilenceMs = (totalSilenceFrames * 1000L) / meta.sampleRate,
            crestFactorDb = crestDb,
            suggestedSafeGainDb = safeGainDb,
            peakHeadroomDb = peakHeadroomDb
        )
    }

    fun analyzeFloatBuffer(
        samples: FloatArray,
        sampleRate: Int,
        channels: Int,
        targetRmsDb: Float = -18.0f,
        peakCeilingDb: Float = -1.0f
    ): LoudnessAnalysisResult {
        val ch = channels.coerceIn(1, 2)
        val frames = samples.size / ch
        if (samples.isEmpty() || frames <= 0) {
            return LoudnessAnalysisResult(sampleRate = sampleRate, channels = ch)
        }

        var sumSq = 0.0
        var peakAbs = 0f
        var clipCount = 0L

        for (i in samples.indices) {
            val s = PcmAudioUtils.sanitize(samples[i])
            val absS = abs(s)
            if (absS > peakAbs) peakAbs = absS
            if (absS >= 32760f / 32768f) clipCount++
            sumSq += (s * s).toDouble()
        }

        val rmsLin = sqrt(sumSq / samples.size).toFloat()
        val rmsDb = PcmAudioUtils.linearToDb(rmsLin)
        val peakDb = PcmAudioUtils.linearToDb(peakAbs)
        val safeGainDb = computeSafeGainDb(rmsDb, peakDb, targetRmsDb, peakCeilingDb)

        return LoudnessAnalysisResult(
            sampleRate = sampleRate,
            channels = ch,
            totalFrames = frames.toLong(),
            durationMs = (frames.toLong() * 1000L) / sampleRate.coerceAtLeast(1),
            rmsLinear = rmsLin,
            rmsDb = rmsDb,
            samplePeakLinear = peakAbs,
            samplePeakDb = peakDb,
            clippingSampleCount = clipCount,
            silenceRegionsCount = 0,
            totalSilenceMs = 0L,
            crestFactorDb = (peakDb - rmsDb).coerceAtLeast(0f),
            suggestedSafeGainDb = safeGainDb,
            peakHeadroomDb = (0f - peakDb).coerceAtLeast(0f)
        )
    }

    /**
     * Computes gain required to bring RMS toward targetRmsDb while strictly honoring peakCeilingDb.
     * Prevents boosting silence floor or clipping transients.
     */
    fun computeSafeGainDb(
        currentRmsDb: Float,
        currentPeakDb: Float,
        targetRmsDb: Float,
        peakCeilingDb: Float
    ): Float {
        if (!currentRmsDb.isFinite() || currentRmsDb <= -72.0f) return 0.0f // Do not boost pure silence
        val desiredGain = (targetRmsDb - currentRmsDb).coerceIn(-18.0f, 18.0f)
        val maxAllowedByCeiling = peakCeilingDb - currentPeakDb
        return min(desiredGain, maxAllowedByCeiling)
    }
}
