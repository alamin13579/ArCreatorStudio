package com.alaminitbd.onecreatorsoft.audio.dsp

/**
 * Algorithmic Schroeder-Moorer Stereo/Mono Reverb.
 * Uses 4 parallel damped feedback comb filters feeding 2 series all-pass diffusers per channel.
 * Unconditionally bounded feedback prevents runaway oscillation or harsh ringing.
 */
class ReverbProcessor(
    private var config: ReverbConfig = ReverbConfig()
) : DspProcessor {

    override val id: String = "reverb"
    override val isEnabled: Boolean
        get() = config.enabled && config.presetId != "none" && config.wetMix > 0.005f

    private var sampleRate: Int = 48000

    private class DampedCombFilter(size: Int) {
        private val buffer = FloatArray(size.coerceAtLeast(16))
        private var pos = 0
        private var filterStore = 0f

        fun process(input: Float, feedback: Float, damping: Float): Float {
            val out = buffer[pos]
            filterStore = out * (1f - damping) + filterStore * damping
            buffer[pos] = PcmAudioUtils.sanitize(input + filterStore * feedback)
            pos = (pos + 1) % buffer.size
            return out
        }

        fun reset() {
            buffer.fill(0f)
            pos = 0
            filterStore = 0f
        }
    }

    private class AllPassDiffuser(size: Int, private val coeff: Float = 0.5f) {
        private val buffer = FloatArray(size.coerceAtLeast(8))
        private var pos = 0

        fun process(input: Float): Float {
            val bufOut = buffer[pos]
            val out = -input + bufOut
            buffer[pos] = PcmAudioUtils.sanitize(input + bufOut * coeff)
            pos = (pos + 1) % buffer.size
            return out
        }

        fun reset() {
            buffer.fill(0f)
            pos = 0
        }
    }

    private var combsL: List<DampedCombFilter> = emptyList()
    private var combsR: List<DampedCombFilter> = emptyList()
    private var allPassesL: List<AllPassDiffuser> = emptyList()
    private var allPassesR: List<AllPassDiffuser> = emptyList()

    fun updateConfig(newConfig: ReverbConfig) {
        val roomChanged = this.config.roomSize != newConfig.roomSize
        this.config = newConfig
        if (roomChanged) {
            buildNetwork()
        }
    }

    override fun prepare(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate.coerceIn(8000, 192000)
        buildNetwork()
    }

    private fun buildNetwork() {
        val srScale = sampleRate / 44100f
        val sizeScale = (0.55f + config.roomSize.coerceIn(0.1f, 1.0f) * 0.9f) * srScale
        // Classic Schroeder mutually prime delay lengths (samples at 44.1 kHz)
        val combBaseL = intArrayOf(1116, 1188, 1277, 1356)
        val combBaseR = intArrayOf(1139, 1211, 1300, 1379) // Stereo spread +23 samples
        val apBaseL = intArrayOf(556, 441)
        val apBaseR = intArrayOf(579, 464)

        combsL = combBaseL.map { DampedCombFilter((it * sizeScale).toInt()) }
        combsR = combBaseR.map { DampedCombFilter((it * sizeScale).toInt()) }
        allPassesL = apBaseL.map { AllPassDiffuser((it * srScale).toInt()) }
        allPassesR = apBaseR.map { AllPassDiffuser((it * srScale).toInt()) }
    }

    override fun processFrameBlock(interleavedBuffer: FloatArray, frameCount: Int, channels: Int) {
        if (!isEnabled || frameCount <= 0 || combsL.isEmpty()) return
        val ch = channels.coerceIn(1, 2)

        val feedback = (0.45f + config.decay.coerceIn(0f, 1f) * 0.39f).coerceIn(0.2f, 0.84f)
        val damp = config.damping.coerceIn(0.05f, 0.9f)
        val wet = config.wetMix.coerceIn(0f, 0.85f)
        val dry = 1.0f - wet * 0.45f // Keep dry vocal articulate

        for (f in 0 until frameCount) {
            val baseIdx = f * ch
            if (baseIdx >= interleavedBuffer.size) break

            val inL = PcmAudioUtils.sanitize(interleavedBuffer[baseIdx])
            val inR = if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) PcmAudioUtils.sanitize(interleavedBuffer[baseIdx + 1]) else inL

            var sumL = 0f
            val feedIn = inL * 0.25f
            for (c in combsL.indices) {
                sumL += combsL[c].process(feedIn, feedback, damp)
            }
            var diffL = sumL
            for (ap in allPassesL.indices) {
                diffL = allPassesL[ap].process(diffL)
            }
            interleavedBuffer[baseIdx] = PcmAudioUtils.sanitize(inL * dry + diffL * wet * 0.35f)

            if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) {
                var sumR = 0f
                val feedInR = inR * 0.25f
                for (c in combsR.indices) {
                    sumR += combsR[c].process(feedInR, feedback, damp)
                }
                var diffR = sumR
                for (ap in allPassesR.indices) {
                    diffR = allPassesR[ap].process(diffR)
                }
                interleavedBuffer[baseIdx + 1] = PcmAudioUtils.sanitize(inR * dry + diffR * wet * 0.35f)
            }
        }
    }

    override fun reset() {
        combsL.forEach { it.reset() }
        combsR.forEach { it.reset() }
        allPassesL.forEach { it.reset() }
        allPassesR.forEach { it.reset() }
    }
}
