package com.alaminitbd.onecreatorsoft.audio.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Lookahead Sample-Peak Limiter with configurable ceiling, attack, release, and overshoot guard.
 * Note: Enforces sample peak ceiling (does not claim ITU-R BS.1770 4x oversampled inter-sample true-peak).
 */
class LimiterProcessor(
    private var config: LimiterConfig = LimiterConfig()
) : DspProcessor {

    override val id: String = "limiter"
    override val isEnabled: Boolean
        get() = config.enabled

    private var sampleRate: Int = 48000
    private var lookaheadFrames: Int = 96
    private var delayBufL: FloatArray = FloatArray(128)
    private var delayBufR: FloatArray = FloatArray(128)
    private var delayPos: Int = 0
    private var currentGain: Float = 1.0f

    var maxReductionDb: Float = 0f
        private set

    fun updateConfig(newConfig: LimiterConfig) {
        this.config = newConfig
        rebuildBuffers()
    }

    override fun prepare(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate.coerceIn(8000, 192000)
        rebuildBuffers()
        reset()
    }

    private fun rebuildBuffers() {
        val targetLookahead = ((config.lookaheadMs.coerceIn(0f, 10f) * 0.001f) * sampleRate).toInt().coerceIn(1, 1024)
        lookaheadFrames = targetLookahead
        if (delayBufL.size != lookaheadFrames) {
            delayBufL = FloatArray(lookaheadFrames)
            delayBufR = FloatArray(lookaheadFrames)
            delayPos = 0
        }
    }

    override fun processFrameBlock(interleavedBuffer: FloatArray, frameCount: Int, channels: Int) {
        if (!isEnabled || frameCount <= 0) return
        val ch = channels.coerceIn(1, 2)

        val ceilingLin = PcmAudioUtils.dbToLinear(config.ceilingDb.coerceIn(-12f, -0.05f)).coerceIn(0.1f, 0.999f)
        val attackCoeff = exp(-1.0 / (config.attackMs.coerceIn(0.05f, 10f) * 0.001 * sampleRate)).toFloat()
        val releaseCoeff = exp(-1.0 / (config.releaseMs.coerceIn(10f, 500f) * 0.001 * sampleRate)).toFloat()

        for (f in 0 until frameCount) {
            val baseIdx = f * ch
            if (baseIdx >= interleavedBuffer.size) break

            val inL = PcmAudioUtils.sanitize(interleavedBuffer[baseIdx])
            val inR = if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) PcmAudioUtils.sanitize(interleavedBuffer[baseIdx + 1]) else inL

            // Read delayed sample while writing incoming sample into lookahead ring
            val delayedL = delayBufL[delayPos]
            val delayedR = delayBufR[delayPos]
            delayBufL[delayPos] = inL
            delayBufR[delayPos] = inR
            delayPos = (delayPos + 1) % lookaheadFrames

            // Peak detection looks ahead on incoming audio + delayed sample
            val peakIn = max(abs(inL), abs(inR))
            val peakDelayed = max(abs(delayedL), abs(delayedR))
            val effectivePeak = max(peakIn, peakDelayed)

            val desiredGain = if (effectivePeak > ceilingLin && effectivePeak > 1e-6f) {
                ceilingLin / effectivePeak
            } else {
                1.0f
            }

            currentGain = if (desiredGain < currentGain) {
                // Fast attack toward gain reduction
                min(desiredGain, attackCoeff * currentGain + (1f - attackCoeff) * desiredGain)
            } else {
                releaseCoeff * currentGain + (1f - releaseCoeff) * desiredGain
            }

            // Hard sample overshoot guard on the delayed output
            var outL = delayedL * currentGain
            var outR = delayedR * currentGain
            val outPeak = max(abs(outL), abs(outR))
            if (outPeak > ceilingLin && outPeak > 1e-6f) {
                val guardScale = ceilingLin / outPeak
                outL *= guardScale
                outR *= guardScale
                currentGain = min(currentGain, currentGain * guardScale)
            }

            val grDb = (-PcmAudioUtils.linearToDb(currentGain.coerceIn(0.001f, 1.0f))).coerceAtLeast(0f)
            if (grDb > maxReductionDb) {
                maxReductionDb = grDb
            }

            interleavedBuffer[baseIdx] = PcmAudioUtils.sanitize(outL)
            if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) {
                interleavedBuffer[baseIdx + 1] = PcmAudioUtils.sanitize(outR)
            }
        }
    }

    override fun reset() {
        delayBufL.fill(0f)
        delayBufR.fill(0f)
        delayPos = 0
        currentGain = 1.0f
        maxReductionDb = 0f
    }
}
