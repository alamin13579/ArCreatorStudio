package com.alaminitbd.onecreatorsoft.screenrecord

import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneSignalCalculator
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Real-time PCM 16-bit processor and mixer for internal playback audio and microphone input.
 * Supports arbitrary input sample rates, mono/stereo channel conversion, mismatched read buffer sizes,
 * independent 0-100% gain controls, soft-knee clipping protection (zero overflow), silence/overrun handling,
 * and genuine RMS/Peak telemetry using [MicrophoneSignalCalculator].
 */
class AudioPlaybackCaptureMixer(
    val outputSampleRate: Int = 48000,
    val outputChannelCount: Int = 2,
    private val maxQueueFrames: Int = 9600 // ~200ms at 48kHz to prevent unbounded latency/memory
) {
    private val queueLock = Any()
    private val internalQueue = PcmSampleRingBuffer(maxQueueFrames * outputChannelCount)
    private val micQueue = PcmSampleRingBuffer(maxQueueFrames * outputChannelCount)

    @Volatile
    var internalGainPercent: Int = 100
        private set

    @Volatile
    var micGainPercent: Int = 100
        private set

    @Volatile
    var lastInternalTelemetry: SignalMetrics = SignalMetrics.SILENT
        private set

    @Volatile
    var lastMicTelemetry: SignalMetrics = SignalMetrics.SILENT
        private set

    @Volatile
    var lastCombinedTelemetry: SignalMetrics = SignalMetrics.SILENT
        private set

    @Volatile
    var totalNonZeroInternalSamples: Long = 0L
        private set

    @Volatile
    var totalNonZeroMicSamples: Long = 0L
        private set

    @Volatile
    var totalOverrunDrops: Int = 0
        private set

    data class SignalMetrics(
        val rms: Float,
        val peak: Float,
        val db: Float,
        val isClipping: Boolean,
        val isSilent: Boolean
    ) {
        companion object {
            val SILENT = SignalMetrics(
                rms = 0f,
                peak = 0f,
                db = MicrophoneSignalCalculator.MIN_DB,
                isClipping = false,
                isSilent = true
            )
        }
    }

    fun updateGains(internalPercent: Int, micPercent: Int) {
        internalGainPercent = internalPercent.coerceIn(0, 100)
        micGainPercent = micPercent.coerceIn(0, 100)
    }

    fun pushInternalPcmBytes(
        bytes: ByteArray,
        bytesRead: Int,
        sourceSampleRate: Int,
        sourceChannels: Int
    ) {
        if (bytesRead <= 1) return
        val shorts = ShortArray(bytesRead / 2)
        val count = MicrophoneSignalCalculator.bytesToShorts(bytes, bytesRead, shorts)
        pushInternalPcmShorts(shorts, count, sourceSampleRate, sourceChannels)
    }

    fun pushInternalPcmShorts(
        samples: ShortArray,
        sampleCount: Int = samples.size,
        sourceSampleRate: Int,
        sourceChannels: Int
    ) {
        if (sampleCount <= 0 || samples.isEmpty()) return
        val normalized = normalizeFormat(
            samples = samples,
            sampleCount = sampleCount.coerceAtMost(samples.size),
            srcSampleRate = sourceSampleRate,
            srcChannels = sourceChannels,
            dstSampleRate = outputSampleRate,
            dstChannels = outputChannelCount
        )
        val metrics = analyzeChunk(normalized, normalized.size)
        lastInternalTelemetry = metrics
        if (!metrics.isSilent) {
            totalNonZeroInternalSamples += normalized.size
        }
        synchronized(queueLock) {
            totalOverrunDrops += internalQueue.write(normalized, normalized.size)
        }
    }

    fun pushMicPcmBytes(
        bytes: ByteArray,
        bytesRead: Int,
        sourceSampleRate: Int,
        sourceChannels: Int
    ) {
        if (bytesRead <= 1) return
        val shorts = ShortArray(bytesRead / 2)
        val count = MicrophoneSignalCalculator.bytesToShorts(bytes, bytesRead, shorts)
        pushMicPcmShorts(shorts, count, sourceSampleRate, sourceChannels)
    }

    fun pushMicPcmShorts(
        samples: ShortArray,
        sampleCount: Int = samples.size,
        sourceSampleRate: Int,
        sourceChannels: Int
    ) {
        if (sampleCount <= 0 || samples.isEmpty()) return
        val normalized = normalizeFormat(
            samples = samples,
            sampleCount = sampleCount.coerceAtMost(samples.size),
            srcSampleRate = sourceSampleRate,
            srcChannels = sourceChannels,
            dstSampleRate = outputSampleRate,
            dstChannels = outputChannelCount
        )
        val metrics = analyzeChunk(normalized, normalized.size)
        lastMicTelemetry = metrics
        if (!metrics.isSilent) {
            totalNonZeroMicSamples += normalized.size
        }
        synchronized(queueLock) {
            totalOverrunDrops += micQueue.write(normalized, normalized.size)
        }
    }

    fun availableInternalSamples(): Int = synchronized(queueLock) { internalQueue.size }
    fun availableMicSamples(): Int = synchronized(queueLock) { micQueue.size }

    /**
     * Pulls and mixes [framesToRead] aligned output frames (frames * outputChannelCount shorts).
     * When one input has fewer queued samples (e.g. buffer mismatch or temporary silence),
     * missing slots behave as silence (0) so timestamps advance without stalling.
     */
    fun pollMixedChunk(
        framesToRead: Int,
        useInternal: Boolean,
        useMic: Boolean
    ): ShortArray {
        val sampleTarget = (framesToRead.coerceAtLeast(1)) * outputChannelCount
        val internalBuf = ShortArray(sampleTarget)
        val micBuf = ShortArray(sampleTarget)

        val (intRead, micRead) = synchronized(queueLock) {
            val rInt = if (useInternal) internalQueue.read(internalBuf, sampleTarget) else 0
            val rMic = if (useMic) micQueue.read(micBuf, sampleTarget) else 0
            rInt to rMic
        }

        val actualSamples = maxOf(intRead, micRead)
        if (actualSamples <= 0) {
            return ShortArray(0)
        }

        val mixed = mixAlignedBuffers(
            internalSamples = internalBuf,
            internalCount = intRead,
            micSamples = micBuf,
            micCount = micRead,
            outputLength = actualSamples,
            internalGain = if (useInternal) internalGainPercent / 100f else 0f,
            micGain = if (useMic) micGainPercent / 100f else 0f
        )
        lastCombinedTelemetry = analyzeChunk(mixed.samples, mixed.samples.size, mixed.softClipped)
        return mixed.samples
    }

    fun currentSnapshot(isDualFallbackToSingle: Boolean = false): AudioTelemetrySnapshot {
        val i = lastInternalTelemetry
        val m = lastMicTelemetry
        val c = lastCombinedTelemetry
        return AudioTelemetrySnapshot(
            internalLevel = i.rms,
            micLevel = m.rms,
            combinedLevel = c.rms,
            peakLevel = c.peak,
            combinedDb = c.db,
            isClipping = c.isClipping || i.isClipping || m.isClipping,
            isInternalSilent = i.isSilent,
            isMicSilent = m.isSilent,
            isCombinedSilent = c.isSilent,
            isDualFallbackToSingle = isDualFallbackToSingle
        )
    }

    fun clearQueues() {
        synchronized(queueLock) {
            internalQueue.clear()
            micQueue.clear()
        }
    }

    fun reset() {
        clearQueues()
        lastInternalTelemetry = SignalMetrics.SILENT
        lastMicTelemetry = SignalMetrics.SILENT
        lastCombinedTelemetry = SignalMetrics.SILENT
        totalNonZeroInternalSamples = 0L
        totalNonZeroMicSamples = 0L
        totalOverrunDrops = 0
    }

    data class MixedOutput(
        val samples: ShortArray,
        val softClipped: Boolean
    )

    companion object {
        private const val KNEE_START = 29500f
        private const val HEADROOM_SPAN = 3267f // 32767 - 29500

        /**
         * Pure channel-converting + linear-interpolating sample-rate normalizer for 16-bit PCM.
         */
        fun normalizeFormat(
            samples: ShortArray,
            sampleCount: Int = samples.size,
            srcSampleRate: Int,
            srcChannels: Int,
            dstSampleRate: Int,
            dstChannels: Int
        ): ShortArray {
            if (sampleCount <= 0 || samples.isEmpty()) return ShortArray(0)
            val safeSrcCh = srcChannels.coerceIn(1, 2)
            val safeDstCh = dstChannels.coerceIn(1, 2)
            val srcFrames = sampleCount / safeSrcCh
            if (srcFrames <= 0) return ShortArray(0)

            // Step 1: Channel conversion to dstChannels
            val channelMatched = if (safeSrcCh == safeDstCh) {
                samples.copyOfRange(0, srcFrames * safeSrcCh)
            } else if (safeSrcCh == 1 && safeDstCh == 2) {
                ShortArray(srcFrames * 2).also { dst ->
                    for (f in 0 until srcFrames) {
                        val s = samples[f]
                        dst[f * 2] = s
                        dst[f * 2 + 1] = s
                    }
                }
            } else {
                // Stereo -> Mono
                ShortArray(srcFrames).also { dst ->
                    for (f in 0 until srcFrames) {
                        val l = samples[f * 2].toInt()
                        val r = samples[f * 2 + 1].toInt()
                        dst[f] = ((l + r) / 2).toShort()
                    }
                }
            }

            if (srcSampleRate == dstSampleRate || srcSampleRate <= 0 || dstSampleRate <= 0) {
                return channelMatched
            }

            // Step 2: Linear interpolation resampling per channel
            val ratio = dstSampleRate.toDouble() / srcSampleRate.toDouble()
            val dstFrames = (srcFrames * ratio).roundToInt().coerceAtLeast(1)
            val resampled = ShortArray(dstFrames * safeDstCh)

            if (srcFrames == 1) {
                for (df in 0 until dstFrames) {
                    for (c in 0 until safeDstCh) {
                        resampled[df * safeDstCh + c] = channelMatched[c]
                    }
                }
                return resampled
            }

            val maxSrcIdx = (srcFrames - 1).toDouble()
            for (df in 0 until dstFrames) {
                val srcPos = (df.toDouble() / ratio).coerceIn(0.0, maxSrcIdx)
                val idx0 = srcPos.toInt()
                val idx1 = (idx0 + 1).coerceAtMost(srcFrames - 1)
                val frac = srcPos - idx0
                for (c in 0 until safeDstCh) {
                    val s0 = channelMatched[idx0 * safeDstCh + c].toDouble()
                    val s1 = channelMatched[idx1 * safeDstCh + c].toDouble()
                    val interp = (s0 + (s1 - s0) * frac).roundToInt().coerceIn(-32768, 32767)
                    resampled[df * safeDstCh + c] = interp.toShort()
                }
            }
            return resampled
        }

        /**
         * Safely mixes aligned PCM buffers using gain multipliers and soft-knee saturation limiting
         * so concurrent loud peaks never integer-overflow or wrap around.
         */
        fun mixAlignedBuffers(
            internalSamples: ShortArray,
            internalCount: Int,
            micSamples: ShortArray,
            micCount: Int,
            outputLength: Int,
            internalGain: Float,
            micGain: Float
        ): MixedOutput {
            val out = ShortArray(outputLength)
            var clipped = false
            val gInt = internalGain.coerceIn(0f, 1f)
            val gMic = micGain.coerceIn(0f, 1f)

            for (i in 0 until outputLength) {
                val sInt = if (i < internalCount) internalSamples[i].toFloat() else 0f
                val sMic = if (i < micCount) micSamples[i].toFloat() else 0f
                val raw = (sInt * gInt) + (sMic * gMic)
                val absRaw = abs(raw)
                val limited = if (absRaw <= KNEE_START) {
                    raw
                } else {
                    if (absRaw >= MicrophoneSignalCalculator.DEFAULT_CLIP_THRESHOLD_16BIT) {
                        clipped = true
                    }
                    val sign = if (raw >= 0f) 1f else -1f
                    val excess = (absRaw - KNEE_START) / HEADROOM_SPAN
                    sign * (KNEE_START + HEADROOM_SPAN * tanh(excess.toDouble()).toFloat())
                }
                out[i] = limited.roundToInt().coerceIn(-32767, 32767).toShort()
            }
            return MixedOutput(samples = out, softClipped = clipped)
        }

        fun shortsToLittleEndianBytes(samples: ShortArray, length: Int = samples.size): ByteArray {
            val safeLen = length.coerceAtMost(samples.size)
            val out = ByteArray(safeLen * 2)
            for (i in 0 until safeLen) {
                val v = samples[i].toInt()
                out[i * 2] = (v and 0xFF).toByte()
                out[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
            }
            return out
        }

        fun analyzeChunk(
            samples: ShortArray,
            length: Int,
            forceClipFlag: Boolean = false
        ): SignalMetrics {
            if (length <= 0 || samples.isEmpty()) return SignalMetrics.SILENT
            val rms = MicrophoneSignalCalculator.calculateRms(samples, length)
            val peak = MicrophoneSignalCalculator.calculatePeak(samples, length)
            val db = MicrophoneSignalCalculator.amplitudeToDb(rms)
            val clipping = forceClipFlag || MicrophoneSignalCalculator.checkClipping(samples, length)
            val silence = MicrophoneSignalCalculator.checkSilence(db)
            return SignalMetrics(
                rms = rms,
                peak = peak,
                db = db,
                isClipping = clipping,
                isSilent = silence
            )
        }
    }

    private class PcmSampleRingBuffer(private val capacity: Int) {
        private val buffer = ShortArray(capacity.coerceAtLeast(1024))
        private var head = 0
        private var tail = 0
        var size = 0
            private set

        fun write(data: ShortArray, count: Int): Int {
            val safeCount = count.coerceAtMost(data.size)
            var dropped = 0
            for (i in 0 until safeCount) {
                if (size == buffer.size) {
                    // Drop oldest sample on overrun to bound latency
                    head = (head + 1) % buffer.size
                    size--
                    dropped++
                }
                buffer[tail] = data[i]
                tail = (tail + 1) % buffer.size
                size++
            }
            return dropped
        }

        fun read(dest: ShortArray, maxSamples: Int): Int {
            val toRead = minOf(maxSamples, dest.size, size)
            for (i in 0 until toRead) {
                dest[i] = buffer[head]
                head = (head + 1) % buffer.size
            }
            size -= toRead
            return toRead
        }

        fun clear() {
            head = 0
            tail = 0
            size = 0
        }
    }
}
