package com.alaminitbd.onecreatorsoft.audio.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * Split-Band Dynamic De-Esser.
 * Extracts vocal sibilance energy (typically 5 kHz - 8 kHz) via Biquad Band-Pass filters
 * for sidechain envelope detection, then smoothly attenuates ONLY the extracted sibilance band
 * so vowels and low-mid body are never dulled.
 */
class DeEsserProcessor(
    private var config: DeEsserConfig = DeEsserConfig()
) : DspProcessor {

    override val id: String = "de_esser"
    override val isEnabled: Boolean
        get() = config.enabled && config.reductionDb > 0.1f

    private var sampleRate: Int = 48000
    private var b0 = 0.0; private var b1 = 0.0; private var b2 = 0.0
    private var a1 = 0.0; private var a2 = 0.0

    private var z1L = 0.0; private var z2L = 0.0
    private var z1R = 0.0; private var z2R = 0.0
    private var sidechainEnvDb = PcmAudioUtils.MIN_DB

    var maxReductionDb: Float = 0f
        private set

    fun updateConfig(newConfig: DeEsserConfig) {
        this.config = newConfig
        computeBandpass()
    }

    override fun prepare(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate.coerceIn(8000, 192000)
        computeBandpass()
        reset()
    }

    private fun computeBandpass() {
        val sr = sampleRate.toDouble()
        val fc = config.frequencyHz.toDouble().coerceIn(2500.0, sr * 0.43)
        val bw = config.bandwidthHz.toDouble().coerceIn(500.0, 8000.0)
        val q = (fc / bw).coerceIn(0.5, 10.0)

        val w0 = 2.0 * PI * fc / sr
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)

        // Constant 0 dB peak gain band-pass filter
        val a0 = 1.0 + alpha
        b0 = alpha / a0
        b1 = 0.0
        b2 = -alpha / a0
        a1 = (-2.0 * cosW0) / a0
        a2 = (1.0 - alpha) / a0
    }

    override fun processFrameBlock(interleavedBuffer: FloatArray, frameCount: Int, channels: Int) {
        if (!isEnabled || frameCount <= 0) return
        val ch = channels.coerceIn(1, 2)
        val thresholdDb = config.thresholdDb.coerceIn(-60f, 0f)
        val maxCutDb = config.reductionDb.coerceIn(0f, 24f)

        val attackCoeff = exp(-1.0 / (2.0 * 0.001 * sampleRate)).toFloat()   // fast 2ms attack catches 's'/'t'
        val releaseCoeff = exp(-1.0 / (45.0 * 0.001 * sampleRate)).toFloat() // smooth 45ms release

        for (f in 0 until frameCount) {
            val baseIdx = f * ch
            if (baseIdx >= interleavedBuffer.size) break

            val xL = PcmAudioUtils.sanitize(interleavedBuffer[baseIdx]).toDouble()
            val sibL = b0 * xL + z1L
            z1L = b1 * xL - a1 * sibL + z2L
            z2L = b2 * xL - a2 * sibL

            val xR: Double
            val sibR: Double
            if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) {
                xR = PcmAudioUtils.sanitize(interleavedBuffer[baseIdx + 1]).toDouble()
                sibR = b0 * xR + z1R
                z1R = b1 * xR - a1 * sibR + z2R
                z2R = b2 * xR - a2 * sibR
            } else {
                xR = xL
                sibR = sibL
            }

            val detLin = max(abs(sibL), abs(sibR)).toFloat()
            val detDb = PcmAudioUtils.linearToDb(detLin)

            sidechainEnvDb = if (detDb > sidechainEnvDb) {
                attackCoeff * sidechainEnvDb + (1f - attackCoeff) * detDb
            } else {
                releaseCoeff * sidechainEnvDb + (1f - releaseCoeff) * detDb
            }

            val overDb = (sidechainEnvDb - thresholdDb).coerceAtLeast(0f)
            val cutDb = (overDb * 0.75f).coerceIn(0f, maxCutDb)
            if (cutDb > maxReductionDb) {
                maxReductionDb = cutDb
            }

            if (cutDb > 0.01f) {
                // Split-band cancellation: output = fullSignal - sib * (1 - sibGain)
                val sibGain = PcmAudioUtils.dbToLinear(-cutDb)
                val removeAmount = (1.0f - sibGain).toDouble()
                interleavedBuffer[baseIdx] = PcmAudioUtils.sanitize((xL - sibL * removeAmount).toFloat())
                if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) {
                    interleavedBuffer[baseIdx + 1] = PcmAudioUtils.sanitize((xR - sibR * removeAmount).toFloat())
                }
            }
        }
    }

    override fun reset() {
        z1L = 0.0; z2L = 0.0
        z1R = 0.0; z2R = 0.0
        sidechainEnvDb = PcmAudioUtils.MIN_DB
        maxReductionDb = 0f
    }
}
