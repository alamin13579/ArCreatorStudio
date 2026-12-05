package com.alaminitbd.onecreatorsoft.audio.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Multi-band Parametric Equalizer using Direct Form II Transposed double-precision biquad filters.
 * Supports High-Pass, Low-Pass, Low-Shelf, Peaking, and High-Shelf filters across mono & stereo.
 */
class ParametricEqualizerProcessor(
    private var config: ParametricEqConfig = ParametricEqConfig()
) : DspProcessor {

    override val id: String = "parametric_eq"
    override val isEnabled: Boolean
        get() = config.enabled && config.bands.any { it.enabled }

    private var sampleRate: Int = 48000
    private var channels: Int = 1

    internal data class BiquadCoeffs(
        var b0: Double = 1.0,
        var b1: Double = 0.0,
        var b2: Double = 0.0,
        var a1: Double = 0.0,
        var a2: Double = 0.0
    )

    private class BiquadState {
        var z1L: Double = 0.0
        var z2L: Double = 0.0
        var z1R: Double = 0.0
        var z2R: Double = 0.0
        var coeffs: BiquadCoeffs = BiquadCoeffs()
        var active: Boolean = true
    }

    private var bandStates: Array<BiquadState> = emptyArray()

    fun updateConfig(newConfig: ParametricEqConfig) {
        this.config = newConfig
        rebuildFilters()
    }

    override fun prepare(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate.coerceIn(8000, 192000)
        this.channels = channels.coerceIn(1, 2)
        rebuildFilters()
    }

    private fun rebuildFilters() {
        val bands = config.bands
        if (bandStates.size != bands.size) {
            bandStates = Array(bands.size) { BiquadState() }
        }
        for (i in bands.indices) {
            val band = bands[i]
            val state = bandStates[i]
            state.active = band.enabled && (band.type == BiquadFilterType.HIGH_PASS || band.type == BiquadFilterType.LOW_PASS || abs(band.gainDb) > 0.01f)
            computeBiquadCoeffs(band, sampleRate, state.coeffs)
        }
    }

    override fun processFrameBlock(interleavedBuffer: FloatArray, frameCount: Int, channels: Int) {
        if (!isEnabled || frameCount <= 0) return
        val ch = channels.coerceIn(1, 2)
        val totalSamples = (frameCount * ch).coerceAtMost(interleavedBuffer.size)

        if (ch == 1) {
            for (b in bandStates.indices) {
                val st = bandStates[b]
                if (!st.active) continue
                val c = st.coeffs
                var z1 = st.z1L
                var z2 = st.z2L
                for (i in 0 until totalSamples) {
                    val x = PcmAudioUtils.sanitize(interleavedBuffer[i]).toDouble()
                    val y = c.b0 * x + z1
                    z1 = c.b1 * x - c.a1 * y + z2
                    z2 = c.b2 * x - c.a2 * y
                    interleavedBuffer[i] = PcmAudioUtils.sanitize(y.toFloat())
                }
                st.z1L = if (z1.isFinite()) z1 else 0.0
                st.z2L = if (z2.isFinite()) z2 else 0.0
            }
        } else {
            for (b in bandStates.indices) {
                val st = bandStates[b]
                if (!st.active) continue
                val c = st.coeffs
                var z1L = st.z1L
                var z2L = st.z2L
                var z1R = st.z1R
                var z2R = st.z2R
                var idx = 0
                while (idx + 1 < totalSamples) {
                    val xL = PcmAudioUtils.sanitize(interleavedBuffer[idx]).toDouble()
                    val yL = c.b0 * xL + z1L
                    z1L = c.b1 * xL - c.a1 * yL + z2L
                    z2L = c.b2 * xL - c.a2 * yL
                    interleavedBuffer[idx] = PcmAudioUtils.sanitize(yL.toFloat())

                    val xR = PcmAudioUtils.sanitize(interleavedBuffer[idx + 1]).toDouble()
                    val yR = c.b0 * xR + z1R
                    z1R = c.b1 * xR - c.a1 * yR + z2R
                    z2R = c.b2 * xR - c.a2 * yR
                    interleavedBuffer[idx + 1] = PcmAudioUtils.sanitize(yR.toFloat())

                    idx += 2
                }
                st.z1L = if (z1L.isFinite()) z1L else 0.0
                st.z2L = if (z2L.isFinite()) z2L else 0.0
                st.z1R = if (z1R.isFinite()) z1R else 0.0
                st.z2R = if (z2R.isFinite()) z2R else 0.0
            }
        }
    }

    override fun reset() {
        for (st in bandStates) {
            st.z1L = 0.0
            st.z2L = 0.0
            st.z1R = 0.0
            st.z2R = 0.0
        }
    }

    companion object {
        internal fun computeBiquadCoeffs(
            band: EqBandConfig,
            sampleRate: Int,
            out: BiquadCoeffs = BiquadCoeffs()
        ): BiquadCoeffs {
            val sr = sampleRate.coerceIn(8000, 192000).toDouble()
            val nyquistLimit = sr * 0.45
            val freq = band.frequencyHz.toDouble().coerceIn(20.0, nyquistLimit)
            val q = band.q.toDouble().coerceIn(0.2, 12.0)
            val gainDb = band.gainDb.toDouble().coerceIn(-18.0, 18.0)

            val w0 = 2.0 * PI * freq / sr
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)
            val aLin = 10.0.pow(gainDb / 40.0)

            var b0 = 1.0
            var b1 = 0.0
            var b2 = 0.0
            var a0 = 1.0
            var a1 = 0.0
            var a2 = 0.0

            when (band.type) {
                BiquadFilterType.HIGH_PASS -> {
                    b0 = (1.0 + cosW0) / 2.0
                    b1 = -(1.0 + cosW0)
                    b2 = (1.0 + cosW0) / 2.0
                    a0 = 1.0 + alpha
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha
                }
                BiquadFilterType.LOW_PASS -> {
                    b0 = (1.0 - cosW0) / 2.0
                    b1 = 1.0 - cosW0
                    b2 = (1.0 - cosW0) / 2.0
                    a0 = 1.0 + alpha
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha
                }
                BiquadFilterType.PEAKING -> {
                    b0 = 1.0 + alpha * aLin
                    b1 = -2.0 * cosW0
                    b2 = 1.0 - alpha * aLin
                    a0 = 1.0 + alpha / aLin
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha / aLin
                }
                BiquadFilterType.LOW_SHELF -> {
                    val sqrtA2 = 2.0 * sqrt(aLin) * alpha
                    b0 = aLin * ((aLin + 1.0) - (aLin - 1.0) * cosW0 + sqrtA2)
                    b1 = 2.0 * aLin * ((aLin - 1.0) - (aLin + 1.0) * cosW0)
                    b2 = aLin * ((aLin + 1.0) - (aLin - 1.0) * cosW0 - sqrtA2)
                    a0 = (aLin + 1.0) + (aLin - 1.0) * cosW0 + sqrtA2
                    a1 = -2.0 * ((aLin - 1.0) + (aLin + 1.0) * cosW0)
                    a2 = (aLin + 1.0) + (aLin - 1.0) * cosW0 - sqrtA2
                }
                BiquadFilterType.HIGH_SHELF -> {
                    val sqrtA2 = 2.0 * sqrt(aLin) * alpha
                    b0 = aLin * ((aLin + 1.0) + (aLin - 1.0) * cosW0 + sqrtA2)
                    b1 = -2.0 * aLin * ((aLin - 1.0) + (aLin + 1.0) * cosW0)
                    b2 = aLin * ((aLin + 1.0) + (aLin - 1.0) * cosW0 - sqrtA2)
                    a0 = (aLin + 1.0) - (aLin - 1.0) * cosW0 + sqrtA2
                    a1 = 2.0 * ((aLin - 1.0) - (aLin + 1.0) * cosW0)
                    a2 = (aLin + 1.0) - (aLin - 1.0) * cosW0 - sqrtA2
                }
            }

            if (abs(a0) < 1e-12) a0 = 1.0
            out.b0 = b0 / a0
            out.b1 = b1 / a0
            out.b2 = b2 / a0
            out.a1 = a1 / a0
            out.a2 = a2 / a0
            return out
        }

        /**
         * Evaluates combined analytical magnitude response |H(e^{jw})| in dB across all active EQ bands.
         * Used for accurate Compose Canvas EQ curve visualization.
         */
        fun computeCombinedResponseDb(
            bands: List<EqBandConfig>,
            freqHz: Float,
            sampleRate: Int = 48000
        ): Float {
            val sr = sampleRate.coerceIn(8000, 192000).toDouble()
            val w = 2.0 * PI * freqHz.coerceIn(20f, (sr * 0.45).toFloat()) / sr
            val cosW = cos(w)
            val cos2W = cos(2.0 * w)
            val sinW = sin(w)
            val sin2W = sin(2.0 * w)

            var totalMagSq = 1.0
            val coeffs = BiquadCoeffs()
            for (band in bands) {
                if (!band.enabled) continue
                computeBiquadCoeffs(band, sampleRate, coeffs)
                val numRe = coeffs.b0 + coeffs.b1 * cosW + coeffs.b2 * cos2W
                val numIm = -(coeffs.b1 * sinW + coeffs.b2 * sin2W)
                val denRe = 1.0 + coeffs.a1 * cosW + coeffs.a2 * cos2W
                val denIm = -(coeffs.a1 * sinW + coeffs.a2 * sin2W)

                val denSq = (denRe * denRe + denIm * denIm).coerceAtLeast(1e-18)
                val numSq = numRe * numRe + numIm * numIm
                totalMagSq *= (numSq / denSq)
            }
            val db = 10.0 * log10(totalMagSq.coerceAtLeast(1e-12))
            return db.toFloat().coerceIn(-36f, 24f)
        }
    }
}
