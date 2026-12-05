package com.alaminitbd.onecreatorsoft.audio.mastering

import com.alaminitbd.onecreatorsoft.audio.dsp.BiquadFilterType
import com.alaminitbd.onecreatorsoft.audio.dsp.CompressorConfig
import com.alaminitbd.onecreatorsoft.audio.dsp.CompressorProcessor
import com.alaminitbd.onecreatorsoft.audio.dsp.EqBandConfig
import com.alaminitbd.onecreatorsoft.audio.dsp.LimiterConfig
import com.alaminitbd.onecreatorsoft.audio.dsp.LimiterProcessor
import com.alaminitbd.onecreatorsoft.audio.dsp.LoudnessAnalysisResult
import com.alaminitbd.onecreatorsoft.audio.dsp.LoudnessAnalyzer
import com.alaminitbd.onecreatorsoft.audio.dsp.ParametricEqConfig
import com.alaminitbd.onecreatorsoft.audio.dsp.ParametricEqualizerProcessor
import com.alaminitbd.onecreatorsoft.audio.dsp.PcmAudioUtils
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Dedicated Float32 mastering DSP engine.
 * Reuses ParametricEqualizerProcessor, CompressorProcessor, LimiterProcessor, LoudnessAnalyzer, and PcmAudioUtils.
 * Never overwrites source audio files. Preserves original sample rate/channels unless explicitly requested.
 */
object AudioMasteringEngine {

    private const val BLOCK_FRAMES = 2048

    fun resolveTargetSampleRate(sourceRate: Int, config: MasteringConfiguration): Int {
        return if (config.targetSampleRate in listOf(44100, 48000)) {
            config.targetSampleRate
        } else {
            sourceRate.coerceIn(8000, 192000)
        }
    }

    fun resolveTargetChannels(sourceChannels: Int, config: MasteringConfiguration): Int {
        val src = sourceChannels.coerceIn(1, 2)
        return when (config.channelMode) {
            ChannelOutputMode.PRESERVE_SOURCE -> src
            ChannelOutputMode.MONO -> 1
            ChannelOutputMode.STEREO -> 2
        }
    }

    fun resolveTargetBitDepth(config: MasteringConfiguration): Int {
        return when (config.exportFormat) {
            MasteringExportFormat.WAV_24 -> 24
            else -> 16
        }
    }

    /**
     * Masters a WAV file non-destructively into [outputWavFile] in 16-bit or 24-bit PCM.
     * Supports [maxDurationMs] for fast A/B auditioning or full-length mastering when null.
     */
    fun masterWavFile(
        sourceWavFile: File,
        outputWavFile: File,
        configuration: MasteringConfiguration,
        maxDurationMs: Long? = null,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float, ExportStage) -> Unit = { _, _ -> }
    ): MasteringResult? {
        if (!sourceWavFile.exists()) return null
        if (sourceWavFile.absolutePath == outputWavFile.absolutePath) return null

        val meta = PcmAudioUtils.parseWavMetadata(sourceWavFile) ?: return null
        val config = configuration.clamped()
        val outSampleRate = resolveTargetSampleRate(meta.sampleRate, config)
        val outChannels = resolveTargetChannels(meta.channels, config)
        val outBitDepth = resolveTargetBitDepth(config)

        onProgress(0.05f, ExportStage.PREPARING)
        val sourceAnalysis = LoudnessAnalyzer.analyzeWavFile(
            wavFile = sourceWavFile,
            targetRmsDb = config.targetRmsDb,
            peakCeilingDb = config.limiterCeilingDb
        ) ?: return null

        if (cancelFlag.get()) return null

        outputWavFile.parentFile?.mkdirs()
        val tempFloatFile = File(
            outputWavFile.parentFile ?: sourceWavFile.parentFile,
            ".tmp_master_${System.nanoTime()}.f32"
        )

        var sanitizedCount = 0L
        var sumSquares = 0.0
        var totalSamplesProcessed = 0L
        var peakAbsLin = 0.0f

        return try {
            // Prepare reusable DSP chain
            val eqProcessor = ParametricEqualizerProcessor(buildMasteringEqConfig(config))
            val compressor = CompressorProcessor(
                CompressorConfig(
                    enabled = !config.bypassMastering && config.gentleGlueCompressorEnabled,
                    thresholdDb = config.compressorThresholdDb,
                    ratio = config.compressorRatio,
                    attackMs = 15.0f,
                    releaseMs = 140.0f,
                    kneeDb = 6.0f,
                    makeupGainDb = 0.0f
                )
            )
            eqProcessor.prepare(outSampleRate, outChannels)
            compressor.prepare(outSampleRate, outChannels)

            val masterGainLin = if (config.bypassMastering) 1.0f else PcmAudioUtils.dbToLinear(config.masterGainDb)

            val maxSourceFrames = if (maxDurationMs != null && maxDurationMs > 0L) {
                min(meta.frameCount, (maxDurationMs * meta.sampleRate) / 1000L).coerceAtLeast(1L)
            } else {
                meta.frameCount
            }

            val srcBytesPerFrame = meta.channels * (meta.bitDepth / 8)
            val maxSourceBytes = maxSourceFrames * srcBytesPerFrame
            val inByteBuf = ByteArray(BLOCK_FRAMES * srcBytesPerFrame)
            val srcFloatBuf = FloatArray(BLOCK_FRAMES * meta.channels)
            val chFloatBuf = FloatArray(BLOCK_FRAMES * outChannels)

            val needResample = outSampleRate != meta.sampleRate
            val resamplerRatio = meta.sampleRate.toDouble() / outSampleRate.toDouble()
            var floatOutByteBuf = ByteArray(BLOCK_FRAMES * outChannels * 4)

            onProgress(0.15f, ExportStage.PROCESSING)

            // Pass 1: Decode -> Channel convert -> Optional explicit Resample -> Gain -> EQ -> Glue Comp -> Float32 scratch + measure RMS/Peak
            RandomAccessFile(sourceWavFile, "r").use { raf ->
                raf.seek(meta.dataOffsetBytes)
                BufferedOutputStream(FileOutputStream(tempFloatFile), 64 * 1024).use { f32Out ->
                    var remainingBytes = min(meta.dataSizeBytes, maxSourceBytes)
                    val totalToRead = remainingBytes.coerceAtLeast(1L)
                    var readSoFar = 0L

                    // For simple linear resampling across chunk boundaries, carry last source frame
                    val prevFrame = FloatArray(outChannels)
                    var hasPrevFrame = false

                    while (remainingBytes > 0L && !cancelFlag.get()) {
                        val toRead = min(inByteBuf.size.toLong(), remainingBytes).toInt()
                        val read = raf.read(inByteBuf, 0, toRead)
                        if (read <= 0) break
                        remainingBytes -= read
                        readSoFar += read

                        val srcSamples = PcmAudioUtils.pcmBytesToFloats(inByteBuf, read, srcFloatBuf, meta.bitDepth)
                        val srcFrames = srcSamples / meta.channels
                        if (srcFrames <= 0) continue

                        sanitizedCount += PcmAudioUtils.sanitizeWithCount(srcFloatBuf, srcFrames * meta.channels)
                        convertChannels(srcFloatBuf, srcFrames, meta.channels, chFloatBuf, outChannels)

                        val processBuf: FloatArray
                        val processFrames: Int
                        if (!needResample) {
                            processBuf = chFloatBuf
                            processFrames = srcFrames
                        } else {
                            val resampled = resampleLinearBlock(
                                src = chFloatBuf,
                                srcFrames = srcFrames,
                                channels = outChannels,
                                ratioSrcOverDst = resamplerRatio,
                                prevFrame = if (hasPrevFrame) prevFrame else null
                            )
                            for (c in 0 until outChannels) {
                                prevFrame[c] = chFloatBuf[(srcFrames - 1) * outChannels + c]
                            }
                            hasPrevFrame = true
                            processBuf = resampled.first
                            processFrames = resampled.second
                        }

                        if (processFrames <= 0) continue

                        if (!config.bypassMastering) {
                            val totalSmp = processFrames * outChannels
                            if (abs(masterGainLin - 1.0f) > 1e-4f) {
                                for (i in 0 until totalSmp) {
                                    processBuf[i] = PcmAudioUtils.sanitize(processBuf[i] * masterGainLin)
                                }
                            }
                            eqProcessor.processFrameBlock(processBuf, processFrames, outChannels)
                            compressor.processFrameBlock(processBuf, processFrames, outChannels)
                        }

                        val totalOutSamples = processFrames * outChannels
                        sanitizedCount += PcmAudioUtils.sanitizeWithCount(processBuf, totalOutSamples)

                        for (i in 0 until totalOutSamples) {
                            val s = processBuf[i]
                            val absS = abs(s)
                            if (absS > peakAbsLin) peakAbsLin = absS
                            sumSquares += (s * s).toDouble()
                            totalSamplesProcessed++
                        }

                        val neededBytes = totalOutSamples * 4
                        if (floatOutByteBuf.size < neededBytes) {
                            floatOutByteBuf = ByteArray(neededBytes)
                        }
                        val bb = ByteBuffer.wrap(floatOutByteBuf, 0, neededBytes).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until totalOutSamples) {
                            bb.putFloat(processBuf[i])
                        }
                        f32Out.write(floatOutByteBuf, 0, neededBytes)

                        onProgress(0.15f + (readSoFar.toFloat() / totalToRead.toFloat()) * 0.45f, ExportStage.PROCESSING)
                    }
                    f32Out.flush()
                }
            }

            if (cancelFlag.get() || totalSamplesProcessed <= 0L) {
                tempFloatFile.delete()
                outputWavFile.delete()
                return null
            }

            // Compute exact Pass 2 Normalization + Lookahead Sample-Peak Limiter
            val rmsLin = sqrt(sumSquares / totalSamplesProcessed).toFloat()
            val rmsDb = PcmAudioUtils.linearToDb(rmsLin)
            val peakDb = PcmAudioUtils.linearToDb(peakAbsLin)

            val normGainDb = if (!config.bypassMastering && config.normalizeEnabled) {
                LoudnessAnalyzer.computeSafeGainDb(
                    currentRmsDb = rmsDb,
                    currentPeakDb = peakDb,
                    targetRmsDb = config.targetRmsDb,
                    peakCeilingDb = config.limiterCeilingDb
                )
            } else 0.0f
            val normGainLin = PcmAudioUtils.dbToLinear(normGainDb)

            val limiter = LimiterProcessor(
                LimiterConfig(
                    enabled = !config.bypassMastering && config.limiterEnabled,
                    ceilingDb = config.limiterCeilingDb,
                    attackMs = 1.0f,
                    releaseMs = 60.0f,
                    lookaheadMs = 2.0f
                )
            )
            limiter.prepare(outSampleRate, outChannels)

            val outBytesPerSample = outBitDepth / 8
            val totalOutFrames = totalSamplesProcessed / outChannels
            val outPcmDataBytes = totalSamplesProcessed * outBytesPerSample
            val wavHeader = PcmAudioUtils.buildWavHeader(
                pcmDataSizeBytes = outPcmDataBytes,
                sampleRate = outSampleRate,
                channels = outChannels,
                bitDepth = outBitDepth
            )

            val f32ReadBytes = ByteArray(BLOCK_FRAMES * outChannels * 4)
            val f32WorkBuf = FloatArray(BLOCK_FRAMES * outChannels)
            val pcmOutBytes = ByteArray(BLOCK_FRAMES * outChannels * outBytesPerSample)

            onProgress(0.65f, ExportStage.FINALIZING)
            val totalF32Bytes = tempFloatFile.length().coerceAtLeast(1L)
            var f32ReadTotal = 0L

            BufferedInputStream(FileInputStream(tempFloatFile), 64 * 1024).use { f32In ->
                BufferedOutputStream(FileOutputStream(outputWavFile), 64 * 1024).use { wavOut ->
                    wavOut.write(wavHeader)

                    while (!cancelFlag.get()) {
                        val read = f32In.read(f32ReadBytes)
                        if (read <= 0) break
                        f32ReadTotal += read

                        val sampleCount = read / 4
                        val frameCount = sampleCount / outChannels
                        if (frameCount <= 0) continue

                        val bb = ByteBuffer.wrap(f32ReadBytes, 0, frameCount * outChannels * 4).order(ByteOrder.LITTLE_ENDIAN)
                        val activeSamples = frameCount * outChannels
                        for (i in 0 until activeSamples) {
                            f32WorkBuf[i] = PcmAudioUtils.sanitize(bb.getFloat()) * normGainLin
                        }

                        if (!config.bypassMastering && config.limiterEnabled) {
                            limiter.processFrameBlock(f32WorkBuf, frameCount, outChannels)
                        }

                        sanitizedCount += PcmAudioUtils.sanitizeWithCount(f32WorkBuf, activeSamples)

                        val (writtenBytes, clippedCount) = if (outBitDepth == 24) {
                            PcmAudioUtils.floatsToPcm24Bytes(f32WorkBuf, activeSamples, pcmOutBytes)
                        } else {
                            PcmAudioUtils.floatsToPcm16Bytes(f32WorkBuf, activeSamples, pcmOutBytes)
                        }
                        sanitizedCount += clippedCount
                        wavOut.write(pcmOutBytes, 0, writtenBytes)

                        onProgress(0.65f + (f32ReadTotal.toFloat() / totalF32Bytes.toFloat()) * 0.30f, ExportStage.FINALIZING)
                    }
                    wavOut.flush()
                }
            }

            tempFloatFile.delete()

            if (cancelFlag.get() || !outputWavFile.exists() || outputWavFile.length() <= 44L) {
                outputWavFile.delete()
                return null
            }

            val masteredAnalysis = LoudnessAnalyzer.analyzeWavFile(
                wavFile = outputWavFile,
                targetRmsDb = config.targetRmsDb,
                peakCeilingDb = config.limiterCeilingDb
            ) ?: LoudnessAnalysisResult(
                sampleRate = outSampleRate,
                channels = outChannels,
                totalFrames = totalOutFrames,
                durationMs = (totalOutFrames * 1000L) / outSampleRate
            )

            val summary = MasteringAnalysisSummary(
                sourceAnalysis = sourceAnalysis,
                masteredAnalysis = masteredAnalysis,
                appliedNormalizationGainDb = normGainDb,
                limiterMaxReductionDb = limiter.maxReductionDb,
                sanitizedNonFiniteCount = sanitizedCount,
                upscaled24BitFrom16BitSource = (meta.bitDepth == 16 && outBitDepth == 24)
            )

            MasteringResult(
                masterWavFile = outputWavFile,
                summary = summary,
                sampleRate = outSampleRate,
                channels = outChannels,
                bitDepth = outBitDepth
            )
        } catch (e: Throwable) {
            tempFloatFile.delete()
            outputWavFile.delete()
            null
        }
    }

    /**
     * Pure in-memory Float32 buffer mastering helper for deterministic verification & tests.
     */
    fun masterFloatBuffer(
        samples: FloatArray,
        sampleRate: Int,
        channels: Int,
        configuration: MasteringConfiguration
    ): Pair<FloatArray, MasteringAnalysisSummary> {
        val config = configuration.clamped()
        val ch = channels.coerceIn(1, 2)
        val out = samples.copyOf()
        var sanitized = PcmAudioUtils.sanitizeWithCount(out, out.size)

        val before = LoudnessAnalyzer.analyzeFloatBuffer(out, sampleRate, ch, config.targetRmsDb, config.limiterCeilingDb)
        if (config.bypassMastering || out.isEmpty()) {
            val after = LoudnessAnalyzer.analyzeFloatBuffer(out, sampleRate, ch, config.targetRmsDb, config.limiterCeilingDb)
            return out to MasteringAnalysisSummary(before, after, 0f, 0f, sanitized)
        }

        val gainLin = PcmAudioUtils.dbToLinear(config.masterGainDb)
        if (abs(gainLin - 1.0f) > 1e-4f) {
            for (i in out.indices) {
                out[i] = PcmAudioUtils.sanitize(out[i] * gainLin)
            }
        }

        val eq = ParametricEqualizerProcessor(buildMasteringEqConfig(config))
        eq.prepare(sampleRate, ch)
        eq.processFrameBlock(out, out.size / ch, ch)

        val comp = CompressorProcessor(
            CompressorConfig(
                enabled = config.gentleGlueCompressorEnabled,
                thresholdDb = config.compressorThresholdDb,
                ratio = config.compressorRatio,
                attackMs = 15.0f,
                releaseMs = 140.0f,
                kneeDb = 6.0f,
                makeupGainDb = 0.0f
            )
        )
        comp.prepare(sampleRate, ch)
        comp.processFrameBlock(out, out.size / ch, ch)

        val mid = LoudnessAnalyzer.analyzeFloatBuffer(out, sampleRate, ch, config.targetRmsDb, config.limiterCeilingDb)
        val normDb = if (config.normalizeEnabled) {
            LoudnessAnalyzer.computeSafeGainDb(mid.rmsDb, mid.samplePeakDb, config.targetRmsDb, config.limiterCeilingDb)
        } else 0.0f
        val normLin = PcmAudioUtils.dbToLinear(normDb)
        for (i in out.indices) {
            out[i] = PcmAudioUtils.sanitize(out[i] * normLin)
        }

        val limiter = LimiterProcessor(
            LimiterConfig(
                enabled = config.limiterEnabled,
                ceilingDb = config.limiterCeilingDb,
                attackMs = 1.0f,
                releaseMs = 60.0f,
                lookaheadMs = 2.0f
            )
        )
        limiter.prepare(sampleRate, ch)
        limiter.processFrameBlock(out, out.size / ch, ch)

        sanitized += PcmAudioUtils.sanitizeWithCount(out, out.size)
        val after = LoudnessAnalyzer.analyzeFloatBuffer(out, sampleRate, ch, config.targetRmsDb, config.limiterCeilingDb)
        return out to MasteringAnalysisSummary(
            sourceAnalysis = before,
            masteredAnalysis = after,
            appliedNormalizationGainDb = normDb,
            limiterMaxReductionDb = limiter.maxReductionDb,
            sanitizedNonFiniteCount = sanitized
        )
    }

    internal fun buildMasteringEqConfig(config: MasteringConfiguration): ParametricEqConfig {
        val active = !config.bypassMastering && (abs(config.warmthEqDb) > 0.05f || abs(config.clarityEqDb) > 0.05f)
        return ParametricEqConfig(
            enabled = active,
            bands = listOf(
                EqBandConfig("master_hpf", "Sub-Rumble Cut", BiquadFilterType.HIGH_PASS, 55f, 0f, 0.707f, enabled = true),
                EqBandConfig("master_warmth", "Warmth", BiquadFilterType.LOW_SHELF, 140f, config.warmthEqDb, 0.707f, enabled = abs(config.warmthEqDb) > 0.05f),
                EqBandConfig("master_clarity", "Clarity", BiquadFilterType.PEAKING, 3400f, config.clarityEqDb, 1.1f, enabled = abs(config.clarityEqDb) > 0.05f)
            )
        )
    }

    internal fun convertChannels(
        src: FloatArray,
        frames: Int,
        srcChannels: Int,
        dst: FloatArray,
        dstChannels: Int
    ) {
        if (srcChannels == dstChannels) {
            System.arraycopy(src, 0, dst, 0, frames * srcChannels)
            return
        }
        if (srcChannels == 2 && dstChannels == 1) {
            for (f in 0 until frames) {
                dst[f] = 0.5f * (src[f * 2] + src[f * 2 + 1])
            }
        } else if (srcChannels == 1 && dstChannels == 2) {
            for (f in 0 until frames) {
                val s = src[f]
                dst[f * 2] = s
                dst[f * 2 + 1] = s
            }
        }
    }

    internal fun resampleLinearBlock(
        src: FloatArray,
        srcFrames: Int,
        channels: Int,
        ratioSrcOverDst: Double,
        prevFrame: FloatArray?
    ): Pair<FloatArray, Int> {
        if (srcFrames <= 0) return FloatArray(0) to 0
        val outFrames = max(1, (srcFrames / ratioSrcOverDst).toInt())
        val out = FloatArray(outFrames * channels)
        for (i in 0 until outFrames) {
            val pos = i * ratioSrcOverDst
            val idx0 = pos.toInt()
            val frac = (pos - idx0).toFloat()
            val idx1 = min(idx0 + 1, srcFrames - 1)
            for (c in 0 until channels) {
                val s0 = if (idx0 == 0 && prevFrame != null && pos < 0.0) prevFrame[c] else src[idx0.coerceAtMost(srcFrames - 1) * channels + c]
                val s1 = src[idx1 * channels + c]
                out[i * channels + c] = s0 + (s1 - s0) * frac
            }
        }
        return out to outFrames
    }
}
