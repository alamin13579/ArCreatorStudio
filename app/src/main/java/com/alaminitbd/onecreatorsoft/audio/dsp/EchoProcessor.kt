package com.alaminitbd.onecreatorsoft.audio.dsp

/**
 * Damped Vocal Echo Delay Processor with bounded feedback to prevent clipping or runaway oscillation.
 */
class EchoProcessor(
    private var config: EchoConfig = EchoConfig()
) : DspProcessor {

    override val id: String = "echo"
    override val isEnabled: Boolean
        get() = config.enabled && config.wetMix > 0.005f

    private var sampleRate: Int = 48000
    private var delayFrames: Int = 10560
    private var delayBufL: FloatArray = FloatArray(10560)
    private var delayBufR: FloatArray = FloatArray(10560)
    private var delayPos: Int = 0
    private var dampL: Float = 0f
    private var dampR: Float = 0f

    fun updateConfig(newConfig: EchoConfig) {
        val delayChanged = this.config.delayMs != newConfig.delayMs
        this.config = newConfig
        if (delayChanged) {
            allocateBuffer()
        }
    }

    override fun prepare(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate.coerceIn(8000, 192000)
        allocateBuffer()
        reset()
    }

    private fun allocateBuffer() {
        val newFrames = ((config.delayMs.coerceIn(20f, 1200f) * 0.001f) * sampleRate).toInt().coerceAtLeast(64)
        if (delayBufL.size != newFrames) {
            delayBufL = FloatArray(newFrames)
            delayBufR = FloatArray(newFrames)
            delayFrames = newFrames
            delayPos = 0
        }
    }

    override fun processFrameBlock(interleavedBuffer: FloatArray, frameCount: Int, channels: Int) {
        if (!isEnabled || frameCount <= 0 || delayFrames <= 0) return
        val ch = channels.coerceIn(1, 2)

        val feedback = config.feedback.coerceIn(0f, 0.75f)
        val wet = config.wetMix.coerceIn(0f, 0.80f)
        val dry = 1.0f - wet * 0.30f
        val dampCoeff = 0.35f // Gentle HF roll-off per repeat for warm vocal echo

        for (f in 0 until frameCount) {
            val baseIdx = f * ch
            if (baseIdx >= interleavedBuffer.size) break

            val inL = PcmAudioUtils.sanitize(interleavedBuffer[baseIdx])
            val delayedL = delayBufL[delayPos]
            dampL = delayedL * (1f - dampCoeff) + dampL * dampCoeff
            delayBufL[delayPos] = PcmAudioUtils.sanitize(inL + dampL * feedback)
            interleavedBuffer[baseIdx] = PcmAudioUtils.sanitize(inL * dry + delayedL * wet)

            if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) {
                val inR = PcmAudioUtils.sanitize(interleavedBuffer[baseIdx + 1])
                val delayedR = delayBufR[delayPos]
                dampR = delayedR * (1f - dampCoeff) + dampR * dampCoeff
                delayBufR[delayPos] = PcmAudioUtils.sanitize(inR + dampR * feedback)
                interleavedBuffer[baseIdx + 1] = PcmAudioUtils.sanitize(inR * dry + delayedR * wet)
            }

            delayPos = (delayPos + 1) % delayFrames
        }
    }

    override fun reset() {
        delayBufL.fill(0f)
        delayBufR.fill(0f)
        delayPos = 0
        dampL = 0f
        dampR = 0f
    }
}
