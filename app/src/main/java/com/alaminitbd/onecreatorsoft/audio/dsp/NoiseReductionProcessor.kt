package com.alaminitbd.onecreatorsoft.audio.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Offline STFT Spectral Noise Reduction Processor (Hann Window + 50% Overlap-Add Radix-2 FFT).
 * Supports both:
 * 1. Explicit Noise Profile Capture from a selected background noise segment.
 * 2. Conservative Adaptive Noise Estimation mode when no noise profile is available.
 *
 * Includes temporal smoothing & speech-harmonic preservation to reduce metallic "musical noise"
 * and avoid excessive vocal suppression.
 */
class NoiseReductionProcessor(
    private var config: NoiseReductionConfig = NoiseReductionConfig()
) : DspProcessor {

    override val id: String = "noise_reduction"
    override val isEnabled: Boolean
        get() = config.enabled && config.amount > 0.01f

    private val fftSize = 1024
    private val hopSize = 512
    private val binCount = fftSize / 2 + 1

    private var sampleRate: Int = 48000
    private var channels: Int = 1

    // Pre-computed Hann analysis/synthesis window (sqrt-Hann satisfies COLA at 50% overlap)
    private val sqrtHann = FloatArray(fftSize) { i ->
        sqrt(0.5 * (1.0 - cos(2.0 * PI * i / fftSize))).toFloat()
    }

    // Channel 0 & Channel 1 circular overlap-add / STFT buffers (zero allocations in process loop)
    private class ChannelStftState(fftSize: Int, hopSize: Int) {
        val inputAccum = FloatArray(fftSize)
        val outputOverlap = FloatArray(fftSize)
        val outputQueue = FloatArray(fftSize)
        var inFillPos = hopSize // Start half-filled so OLA stays causal
        var outReadPos = 0
        var outAvailable = 0

        val fftRe = FloatArray(fftSize)
        val fftIm = FloatArray(fftSize)
        val prevGain = FloatArray(fftSize / 2 + 1) { 1.0f }
        val adaptiveNoiseMag = FloatArray(fftSize / 2 + 1) { 0f }
        var adaptiveInitialized = false
        var minFrameRms = 1.0f

        fun reset() {
            inputAccum.fill(0f)
            outputOverlap.fill(0f)
            outputQueue.fill(0f)
            inFillPos = 512
            outReadPos = 0
            outAvailable = 0
            fftRe.fill(0f)
            fftIm.fill(0f)
            prevGain.fill(1.0f)
            adaptiveNoiseMag.fill(0f)
            adaptiveInitialized = false
            minFrameRms = 1.0f
        }
    }

    private val stateL = ChannelStftState(fftSize, hopSize)
    private val stateR = ChannelStftState(fftSize, hopSize)
    private val profileNoiseMag = FloatArray(binCount)
    private var hasValidProfile = false

    var lastAverageAttenuationDb: Float = 0f
        private set
    private var attenuationAcc = 0.0
    private var attenuationFrames = 0L

    fun updateConfig(newConfig: NoiseReductionConfig) {
        this.config = newConfig
        syncNoiseProfile()
    }

    override fun prepare(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate.coerceIn(8000, 192000)
        this.channels = channels.coerceIn(1, 2)
        syncNoiseProfile()
        reset()
    }

    private fun syncNoiseProfile() {
        val prof = config.noiseProfileMagnitude
        if (config.mode == NoiseReductionMode.NOISE_PROFILE && prof.size == binCount) {
            for (b in 0 until binCount) {
                profileNoiseMag[b] = PcmAudioUtils.sanitize(prof[b]).coerceAtLeast(0f)
            }
            hasValidProfile = true
        } else {
            profileNoiseMag.fill(0f)
            hasValidProfile = false
        }
    }

    override fun processFrameBlock(interleavedBuffer: FloatArray, frameCount: Int, channels: Int) {
        if (!isEnabled || frameCount <= 0) return
        val ch = channels.coerceIn(1, 2)

        for (f in 0 until frameCount) {
            val baseIdx = f * ch
            if (baseIdx >= interleavedBuffer.size) break

            val dryL = PcmAudioUtils.sanitize(interleavedBuffer[baseIdx])
            val stftOutL = processSampleStft(dryL, stateL)
            interleavedBuffer[baseIdx] = PcmAudioUtils.sanitize(stftOutL)

            if (ch == 2 && baseIdx + 1 < interleavedBuffer.size) {
                val dryR = PcmAudioUtils.sanitize(interleavedBuffer[baseIdx + 1])
                val stftOutR = processSampleStft(dryR, stateR)
                interleavedBuffer[baseIdx + 1] = PcmAudioUtils.sanitize(stftOutR)
            }
        }
        if (attenuationFrames > 0L) {
            lastAverageAttenuationDb = (attenuationAcc / attenuationFrames).toFloat()
        }
    }

    private fun processSampleStft(sample: Float, st: ChannelStftState): Float {
        st.inputAccum[st.inFillPos++] = sample
        if (st.inFillPos >= fftSize) {
            processHopFrame(st)
            // Shift second half to first half for 50% overlap
            System.arraycopy(st.inputAccum, hopSize, st.inputAccum, 0, hopSize)
            st.inFillPos = hopSize
        }

        return if (st.outAvailable > 0) {
            val out = st.outputQueue[st.outReadPos++]
            st.outAvailable--
            if (st.outAvailable == 0) st.outReadPos = 0
            out
        } else {
            sample
        }
    }

    private fun processHopFrame(st: ChannelStftState) {
        // Window & transform
        for (i in 0 until fftSize) {
            st.fftRe[i] = st.inputAccum[i] * sqrtHann[i]
            st.fftIm[i] = 0f
        }
        FftTransform.fft(st.fftRe, st.fftIm)

        // Determine preset aggressiveness (Conservative default preserves consonants)
        val (overSubFactor, spectralFloor) = when (config.profilePreset.lowercase()) {
            "stronger" -> Pair(2.15f, 0.08f)
            "balanced" -> Pair(1.55f, 0.13f)
            else -> Pair(1.10f, 0.20f) // "conservative"
        }
        val blendAmount = config.amount.coerceIn(0f, 1f)
        val binHz = sampleRate.toFloat() / fftSize.toFloat()

        // Compute frame RMS and spectral mean magnitude to distinguish broadband noise from tonal voice harmonics
        var sqSum = 0.0
        for (i in 0 until fftSize) {
            val s = st.inputAccum[i].toDouble()
            sqSum += s * s
        }
        val frameRms = sqrt(sqSum / fftSize).toFloat()
        if (!st.adaptiveInitialized) {
            st.minFrameRms = frameRms.coerceAtLeast(1e-6f)
        } else if (frameRms < st.minFrameRms) {
            st.minFrameRms = 0.70f * st.minFrameRms + 0.30f * frameRms
        } else {
            st.minFrameRms = 0.996f * st.minFrameRms + 0.004f * frameRms
        }
        val isQuietNoiseFrame = frameRms <= st.minFrameRms * 1.85f

        var magSum = 0.0
        for (k in 0 until binCount) {
            val re = st.fftRe[k]
            val im = st.fftIm[k]
            magSum += sqrt(re * re + im * im)
        }
        val meanBinMag = (magSum / binCount).toFloat().coerceAtLeast(1e-6f)

        // First bin (DC) + symmetric positive bins
        var frameGainSum = 0.0
        for (k in 0 until binCount) {
            val re = st.fftRe[k]
            val im = st.fftIm[k]
            val mag = sqrt(re * re + im * im)

            val noiseFloorMag: Float
            if (hasValidProfile) {
                noiseFloorMag = profileNoiseMag[k]
            } else {
                // Spectral cap prevents loud vocal fundamentals/harmonics from entering adaptive noise floor
                val harmonicCappedMag = min(mag, meanBinMag * 2.0f)
                if (!st.adaptiveInitialized) {
                    st.adaptiveNoiseMag[k] = harmonicCappedMag
                } else if (mag < st.adaptiveNoiseMag[k]) {
                    st.adaptiveNoiseMag[k] = 0.80f * st.adaptiveNoiseMag[k] + 0.20f * mag
                } else if (isQuietNoiseFrame) {
                    val capped = min(harmonicCappedMag, st.adaptiveNoiseMag[k] * 1.15f)
                    st.adaptiveNoiseMag[k] = 0.990f * st.adaptiveNoiseMag[k] + 0.010f * capped
                }
                noiseFloorMag = st.adaptiveNoiseMag[k]
            }

            // Protect core vocal pitch & vowel harmonics (200Hz - 3500Hz) with gentler over-subtraction
            val freq = k * binHz
            val harmonicProtection = if (freq in 200f..3500f) 0.85f else 1.0f

            // Spectral Wiener-style suppression ratio: max(floor, (mag - alpha * noise) / mag)
            val snrSubtracted = if (mag > 1e-7f) {
                val cleanMag = (mag - overSubFactor * harmonicProtection * noiseFloorMag)
                (cleanMag / mag).coerceIn(spectralFloor, 1.0f)
            } else {
                spectralFloor
            }

            // Blend with unity (1.0) using user Amount slider
            val targetGain = 1.0f - blendAmount * (1.0f - snrSubtracted)

            // Smooth gain transitions in time to eliminate musical noise speckles
            val smoothAlpha = if (targetGain > st.prevGain[k]) 0.40f else 0.18f
            val smoothedGain = st.prevGain[k] + smoothAlpha * (targetGain - st.prevGain[k])
            st.prevGain[k] = smoothedGain

            frameGainSum += smoothedGain

            // Apply symmetrically to positive and negative frequency bins
            st.fftRe[k] = re * smoothedGain
            st.fftIm[k] = im * smoothedGain
            if (k in 1 until (fftSize / 2)) {
                val mirror = fftSize - k
                st.fftRe[mirror] *= smoothedGain
                st.fftIm[mirror] *= smoothedGain
            }
        }
        st.adaptiveInitialized = true

        val avgGain = (frameGainSum / binCount).toFloat().coerceIn(0.01f, 1.0f)
        val avgDbAtten = -PcmAudioUtils.linearToDb(avgGain)
        attenuationAcc += avgDbAtten
        attenuationFrames++

        // Inverse FFT + sqrtHann window + Overlap-Add
        FftTransform.ifft(st.fftRe, st.fftIm)
        for (i in 0 until hopSize) {
            val synthesized = st.outputOverlap[i] + st.fftRe[i] * sqrtHann[i]
            st.outputQueue[i] = PcmAudioUtils.sanitize(synthesized)
            st.outputOverlap[i] = st.fftRe[i + hopSize] * sqrtHann[i + hopSize]
        }
        st.outReadPos = 0
        st.outAvailable = hopSize
    }

    override fun reset() {
        stateL.reset()
        stateR.reset()
        attenuationAcc = 0.0
        attenuationFrames = 0L
        lastAverageAttenuationDb = 0f
    }

    companion object {
        /**
         * Captures average noise magnitude spectrum across a Float32 mono/stereo noise-only region.
         */
        fun captureNoiseProfile(
            samples: FloatArray,
            sampleRate: Int,
            fftSize: Int = 1024
        ): Pair<List<Float>, Float> {
            if (samples.isEmpty()) return Pair(emptyList(), PcmAudioUtils.MIN_DB)
            val hop = fftSize / 2
            val bins = fftSize / 2 + 1
            val hann = FloatArray(fftSize) { i ->
                sqrt(0.5 * (1.0 - cos(2.0 * PI * i / fftSize))).toFloat()
            }
            val accumMag = DoubleArray(bins)
            val re = FloatArray(fftSize)
            val im = FloatArray(fftSize)
            var windowCount = 0

            var offset = 0
            var sqSum = 0.0
            for (s in samples) {
                val clean = PcmAudioUtils.sanitize(s)
                sqSum += clean * clean
            }
            val regionRms = sqrt(sqSum / samples.size.coerceAtLeast(1)).toFloat()
            val regionRmsDb = PcmAudioUtils.linearToDb(regionRms)

            if (samples.size < fftSize) {
                re.fill(0f)
                im.fill(0f)
                for (i in samples.indices) {
                    re[i] = PcmAudioUtils.sanitize(samples[i]) * hann[i]
                }
                FftTransform.fft(re, im)
                for (b in 0 until bins) {
                    accumMag[b] += sqrt(re[b] * re[b] + im[b] * im[b]).toDouble()
                }
                windowCount = 1
            } else {
                while (offset + fftSize <= samples.size) {
                    for (i in 0 until fftSize) {
                        re[i] = PcmAudioUtils.sanitize(samples[offset + i]) * hann[i]
                        im[i] = 0f
                    }
                    FftTransform.fft(re, im)
                    for (b in 0 until bins) {
                        accumMag[b] += sqrt(re[b] * re[b] + im[b] * im[b]).toDouble()
                    }
                    windowCount++
                    offset += hop
                }
            }

            val result = if (windowCount > 0) {
                accumMag.map { (it / windowCount).toFloat() }
            } else {
                emptyList()
            }
            return Pair(result, regionRmsDb)
        }
    }
}

/**
 * Pure-Kotlin in-place Radix-2 Cooley-Tukey FFT & IFFT. Zero heap allocation during execution.
 */
object FftTransform {
    fun fft(real: FloatArray, imag: FloatArray) {
        val n = real.size
        if (n <= 1 || (n and (n - 1)) != 0) return

        // Bit-reversal permutation
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val angleStep = -2.0 * PI / len
            val wStepRe = cos(angleStep)
            val wStepIm = sin(angleStep)

            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until halfLen) {
                    val idx1 = i + k
                    val idx2 = idx1 + halfLen
                    val tRe = (wRe * real[idx2] - wIm * imag[idx2]).toFloat()
                    val tIm = (wRe * imag[idx2] + wIm * real[idx2]).toFloat()

                    real[idx2] = real[idx1] - tRe
                    imag[idx2] = imag[idx1] - tIm
                    real[idx1] += tRe
                    imag[idx1] += tIm

                    val nextWRe = wRe * wStepRe - wIm * wStepIm
                    wIm = wRe * wStepIm + wIm * wStepRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }

    fun ifft(real: FloatArray, imag: FloatArray) {
        val n = real.size
        for (i in 0 until n) {
            imag[i] = -imag[i]
        }
        fft(real, imag)
        val invN = 1.0f / n.toFloat()
        for (i in 0 until n) {
            real[i] = real[i] * invN
            imag[i] = -imag[i] * invN
        }
    }
}
