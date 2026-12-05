package com.alaminitbd.onecreatorsoft.audio.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Speech-safe Noise Gate with stereo-linked RMS/envelope detector, hysteresis, attack, hold,
 * release, and configurable reduction range (never jarring digital zero snaps unless configured).
 */
class NoiseGateProcessor(
    private var config: NoiseGateConfig = NoiseGateConfig()
) : DspProcessor {

    override val id: String = "noise_gate"
    override val isEnabled: Boolean
        get() = config.enabled

    private var sampleRate: Int = 48000
    private var rmsSqEnvelope: Float = 0f
    private var currentGain: Float = 1.0f
    private var isGateOpen: Boolean = false
    private var holdCounterFrames: Int = 0

    var totalFramesProcessed: Long = 0L
        private set
    var closedFramesCount: Long = 0L
        private set

    fun getClosedPercentage(): Float {
        return if (totalFramesProcessed > 0L) {
            (closedFramesCount.toFloat() / totalFramesProcessed.toFloat()) * 100f
        } else 0f
    }

    fun updateConfig(newConfig: NoiseGateConfig) {
        this.config = newConfig
    }

    override fun prepare(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate.coerceIn(8000, 192000)
        reset()
    }

    override fun processFrameBlock(interleavedBuffer: FloatArray, frameCount: Int, channels: Int) {
        if (!isEnabled || frameCount <= 0) return
        val ch = channels.coerceIn(1, 2)

        val openThresholdLin = PcmAudioUtils.dbToLinear(config.thresholdDb)
        val closeThresholdLin = PcmAudioUtils.dbToLinear(config.thresholdDb - config.hysteresisDb.coerceAtLeast(0f))
        val floorGain = PcmAudioUtils.dbToLinear(config.rangeDb.coerceIn(-80f, 0f))

        val attackCoeff = exp(-1.0 / (config.attackMs.coerceAtLeast(0.5f) * 0.001 * sampleRate)).toFloat()
        val releaseCoeff = exp(-1.0 / (config.releaseMs.coerceAtLeast(5.0f) * 0.001 * sampleRate)).toFloat()
        val rmsWindowCoeff = exp(-1.0 / (10.0 * 0.001 * sampleRate)).toFloat() // 10ms RMS window
        val holdFramesTotal = ((config.holdMs.coerceAtLeast(0f) * 0.001f) * sampleRate).toInt()

        for (f in 0 until frameCount) {
            val baseIdx = f * ch
            if (baseIdx >= interleavedBuffer.size) break

            val l = PcmAudioUtils.sanitize(interleavedBuffer[baseIdx])
            val r = if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) PcmAudioUtils.sanitize(interleavedBuffer[baseIdx + 1]) else l
            val framePower = 0.5f * (l * l + r * r)

            rmsSqEnvelope = rmsWindowCoeff * rmsSqEnvelope + (1f - rmsWindowCoeff) * framePower
            val envLin = max(sqrt(rmsSqEnvelope.coerceAtLeast(0f)), 0.5f * (abs(l) + abs(r)) * 0.5f)

            if (envLin >= openThresholdLin) {
                isGateOpen = true
                holdCounterFrames = holdFramesTotal
            } else if (isGateOpen) {
                if (envLin >= closeThresholdLin) {
                    holdCounterFrames = holdFramesTotal
                } else if (holdCounterFrames > 0) {
                    holdCounterFrames--
                } else {
                    isGateOpen = false
                }
            }

            val targetGain = if (isGateOpen) 1.0f else floorGain
            currentGain = if (targetGain > currentGain) {
                attackCoeff * currentGain + (1f - attackCoeff) * targetGain
            } else {
                releaseCoeff * currentGain + (1f - releaseCoeff) * targetGain
            }

            totalFramesProcessed++
            if (!isGateOpen && currentGain < 0.9f) {
                closedFramesCount++
            }

            interleavedBuffer[baseIdx] = PcmAudioUtils.sanitize(l * currentGain)
            if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) {
                interleavedBuffer[baseIdx + 1] = PcmAudioUtils.sanitize(r * currentGain)
            }
        }
    }

    override fun reset() {
        rmsSqEnvelope = 0f
        currentGain = 1.0f
        isGateOpen = false
        holdCounterFrames = 0
        totalFramesProcessed = 0L
        closedFramesCount = 0L
    }
}
