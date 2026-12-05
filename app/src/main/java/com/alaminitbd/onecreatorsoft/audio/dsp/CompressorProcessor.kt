package com.alaminitbd.onecreatorsoft.audio.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * Feed-forward stereo-linked Soft-Knee Dynamic Range Compressor.
 * Measures and tracks genuine gain reduction in dB from actual signal envelope.
 */
class CompressorProcessor(
    private var config: CompressorConfig = CompressorConfig()
) : DspProcessor {

    override val id: String = "compressor"
    override val isEnabled: Boolean
        get() = config.enabled

    private var sampleRate: Int = 48000
    private var envelopeDb: Float = PcmAudioUtils.MIN_DB

    var maxGainReductionDb: Float = 0f
        private set
    var lastGainReductionDb: Float = 0f
        private set

    fun updateConfig(newConfig: CompressorConfig) {
        this.config = newConfig
    }

    override fun prepare(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate.coerceIn(8000, 192000)
        reset()
    }

    override fun processFrameBlock(interleavedBuffer: FloatArray, frameCount: Int, channels: Int) {
        if (!isEnabled || frameCount <= 0) return
        val ch = channels.coerceIn(1, 2)

        val thresholdDb = config.thresholdDb.coerceIn(-60f, 0f)
        val ratio = config.ratio.coerceIn(1.0f, 20.0f)
        val kneeDb = config.kneeDb.coerceIn(0f, 24f)
        val halfKnee = kneeDb * 0.5f
        val makeupLin = PcmAudioUtils.dbToLinear(config.makeupGainDb.coerceIn(-12f, 24f))

        val attackCoeff = exp(-1.0 / (config.attackMs.coerceAtLeast(0.5f) * 0.001 * sampleRate)).toFloat()
        val releaseCoeff = exp(-1.0 / (config.releaseMs.coerceAtLeast(5.0f) * 0.001 * sampleRate)).toFloat()

        for (f in 0 until frameCount) {
            val baseIdx = f * ch
            if (baseIdx >= interleavedBuffer.size) break

            val l = PcmAudioUtils.sanitize(interleavedBuffer[baseIdx])
            val r = if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) PcmAudioUtils.sanitize(interleavedBuffer[baseIdx + 1]) else l
            val detectorLin = max(abs(l), abs(r))
            val detectorDb = PcmAudioUtils.linearToDb(detectorLin)

            // Smooth level detector in dB domain
            envelopeDb = if (detectorDb > envelopeDb) {
                attackCoeff * envelopeDb + (1f - attackCoeff) * detectorDb
            } else {
                releaseCoeff * envelopeDb + (1f - releaseCoeff) * detectorDb
            }

            // Soft-knee gain curve
            val overDb = envelopeDb - thresholdDb
            val targetOutputDb = when {
                kneeDb <= 0.1f -> {
                    if (overDb > 0f) thresholdDb + overDb / ratio else envelopeDb
                }
                2f * overDb < -kneeDb -> envelopeDb
                2f * abs(overDb) <= kneeDb -> {
                    val temp = overDb + halfKnee
                    envelopeDb + (1f / ratio - 1f) * (temp * temp) / (2f * kneeDb)
                }
                else -> thresholdDb + overDb / ratio
            }

            val gainReductionDb = (targetOutputDb - envelopeDb).coerceAtMost(0f) // <= 0 dB
            val absGr = -gainReductionDb
            lastGainReductionDb = absGr
            if (absGr > maxGainReductionDb) {
                maxGainReductionDb = absGr
            }

            val totalGain = PcmAudioUtils.dbToLinear(gainReductionDb) * makeupLin
            interleavedBuffer[baseIdx] = PcmAudioUtils.sanitize(l * totalGain)
            if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) {
                interleavedBuffer[baseIdx + 1] = PcmAudioUtils.sanitize(r * totalGain)
            }
        }
    }

    override fun reset() {
        envelopeDb = PcmAudioUtils.MIN_DB
        maxGainReductionDb = 0f
        lastGainReductionDb = 0f
    }
}
