package com.alaminitbd.onecreatorsoft.audio.dsp

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlin.math.min

/**
 * Modular Offline-First Audio DSP Pipeline.
 * Chains sample-level processors in mastering order:
 * Noise Reduction -> Noise Gate -> Parametric EQ -> De-Esser -> Compressor -> Reverb -> Echo -> Limiter
 * plus optional Peak-Safe Normalization pass.
 *
 * Non-destructive: Refuses to overwrite source input files.
 * Reuses pre-allocated chunk buffers (Zero loop allocations).
 */
class AudioProcessingPipeline(
    private var settings: AudioDspSettings = AudioDspSettings()
) {
    private val noiseReduction = NoiseReductionProcessor(settings.noiseReduction)
    private val noiseGate = NoiseGateProcessor(settings.noiseGate)
    private val parametricEq = ParametricEqualizerProcessor(settings.parametricEq)
    private val deEsser = DeEsserProcessor(settings.deEsser)
    private val compressor = CompressorProcessor(settings.compressor)
    private val reverb = ReverbProcessor(settings.reverb)
    private val echo = EchoProcessor(settings.echo)
    private val limiter = LimiterProcessor(settings.limiter)

    private var chain: List<DspProcessor> = listOf(
        noiseReduction,
        noiseGate,
        parametricEq,
        deEsser,
        compressor,
        reverb,
        echo,
        limiter
    )

    fun updateSettings(newSettings: AudioDspSettings) {
        this.settings = newSettings
        noiseReduction.updateConfig(newSettings.noiseReduction)
        noiseGate.updateConfig(newSettings.noiseGate)
        parametricEq.updateConfig(newSettings.parametricEq)
        deEsser.updateConfig(newSettings.deEsser)
        compressor.updateConfig(newSettings.compressor)
        reverb.updateConfig(newSettings.reverb)
        echo.updateConfig(newSettings.echo)
        limiter.updateConfig(newSettings.limiter)
    }

    fun prepare(sampleRate: Int, channels: Int) {
        for (proc in chain) {
            proc.prepare(sampleRate, channels)
        }
    }

    fun reset() {
        for (proc in chain) {
            proc.reset()
        }
    }

    /**
     * Processes an in-memory interleaved Float32 buffer in fixed blocks and returns processing metrics.
     */
    fun processFloatSamples(
        samples: FloatArray,
        sampleRate: Int,
        channels: Int
    ): DspProcessingMetrics {
        val ch = channels.coerceIn(1, 2)
        val totalFrames = samples.size / ch
        val before = LoudnessAnalyzer.analyzeFloatBuffer(samples, sampleRate, ch, settings.normalization.targetRmsDb, settings.normalization.peakCeilingDb)

        if (settings.globalBypass || totalFrames <= 0) {
            val sanitizedCount = PcmAudioUtils.sanitizeWithCount(samples, samples.size)
            val after = LoudnessAnalyzer.analyzeFloatBuffer(samples, sampleRate, ch)
            return DspProcessingMetrics(
                nanOrInfSanitizedCount = sanitizedCount,
                beforeAnalysis = before,
                afterAnalysis = after
            )
        }

        prepare(sampleRate, ch)
        var sanitizedCount = PcmAudioUtils.sanitizeWithCount(samples, samples.size)

        val blockFrames = 2048
        val blockSamples = blockFrames * ch
        val blockBuf = FloatArray(blockSamples)

        var frameOffset = 0
        while (frameOffset < totalFrames) {
            val framesThisBlock = min(blockFrames, totalFrames - frameOffset)
            val samplesThisBlock = framesThisBlock * ch
            val startIdx = frameOffset * ch
            System.arraycopy(samples, startIdx, blockBuf, 0, samplesThisBlock)

            for (proc in chain) {
                if (proc.isEnabled) {
                    proc.processFrameBlock(blockBuf, framesThisBlock, ch)
                }
            }
            sanitizedCount += PcmAudioUtils.sanitizeWithCount(blockBuf, samplesThisBlock)
            System.arraycopy(blockBuf, 0, samples, startIdx, samplesThisBlock)
            frameOffset += framesThisBlock
        }

        var appliedNormGain = 0f
        if (settings.normalization.enabled) {
            val normRes = LoudnessNormalizer.normalizeFloatBuffer(samples, sampleRate, ch, settings.normalization)
            appliedNormGain = normRes.appliedGainDb
            if (limiter.isEnabled) {
                limiter.reset()
                frameOffset = 0
                while (frameOffset < totalFrames) {
                    val framesThisBlock = min(blockFrames, totalFrames - frameOffset)
                    val samplesThisBlock = framesThisBlock * ch
                    val startIdx = frameOffset * ch
                    System.arraycopy(samples, startIdx, blockBuf, 0, samplesThisBlock)
                    limiter.processFrameBlock(blockBuf, framesThisBlock, ch)
                    System.arraycopy(blockBuf, 0, samples, startIdx, samplesThisBlock)
                    frameOffset += framesThisBlock
                }
            }
        }

        val after = LoudnessAnalyzer.analyzeFloatBuffer(samples, sampleRate, ch)
        return collectMetrics(
            before = before,
            after = after,
            appliedNormGainDb = appliedNormGain,
            clippedClamped = 0L,
            nanSanitized = sanitizedCount
        )
    }

    /**
     * Streams a raw 16-bit PCM file (no WAV header) into another raw 16-bit PCM file.
     * Reused by AudioRenderEngine during timeline export so there is zero duplicate DSP logic.
     */
    fun processRawPcmFile(
        inputPcm: File,
        outputPcm: File,
        sampleRate: Int,
        channels: Int,
        cancelFlag: AtomicBoolean? = null,
        onProgress: ((Float) -> Unit)? = null
    ): Boolean {
        if (!inputPcm.exists() || inputPcm.length() <= 0L) return false
        val ch = channels.coerceIn(1, 2)
        val totalBytes = inputPcm.length()
        val blockFrames = 2048
        val blockBytes = blockFrames * ch * 2

        val inByteBuf = ByteArray(blockBytes)
        val outByteBuf = ByteArray(blockBytes)
        val floatBuf = FloatArray(blockFrames * ch)

        prepare(sampleRate, ch)

        FileInputStream(inputPcm).use { fis ->
            FileOutputStream(outputPcm).use { fos ->
                var processedBytes = 0L
                var read: Int
                while (fis.read(inByteBuf).also { read = it } > 0) {
                    if (cancelFlag?.get() == true) {
                        return false
                    }
                    val sampleCount = PcmAudioUtils.pcm16BytesToFloats(inByteBuf, read, floatBuf)
                    val frames = sampleCount / ch
                    if (!settings.globalBypass && frames > 0) {
                        for (proc in chain) {
                            if (proc.isEnabled) {
                                proc.processFrameBlock(floatBuf, frames, ch)
                            }
                        }
                    }
                    val (writtenBytes, _) = PcmAudioUtils.floatsToPcm16Bytes(floatBuf, frames * ch, outByteBuf)
                    fos.write(outByteBuf, 0, writtenBytes)
                    processedBytes += writtenBytes
                    onProgress?.invoke((processedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                }
                fos.flush()
            }
        }
        return cancelFlag?.get() != true
    }

    /**
     * Non-destructive offline WAV processing pipeline.
     * Preserves sourceWavFile completely untouched, outputs processed WAV to outputWavFile,
     * emits genuine work-based progress [0f..1f], and cleans up temporary files on cancellation/error.
     */
    suspend fun processWavFileNonDestructively(
        sourceWavFile: File,
        outputWavFile: File,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): DspProcessingMetrics? = withContext(Dispatchers.IO) {
        if (!sourceWavFile.exists()) return@withContext null
        if (sourceWavFile.absolutePath == outputWavFile.absolutePath) {
            throw IllegalArgumentException("Non-destructive rule violation: output file cannot overwrite original file.")
        }

        val meta = PcmAudioUtils.parseWavMetadata(sourceWavFile) ?: return@withContext null
        onProgress(0.03f, "Analyzing original WAV audio...")
        val beforeAnalysis = LoudnessAnalyzer.analyzeWavFile(
            sourceWavFile,
            targetRmsDb = settings.normalization.targetRmsDb,
            peakCeilingDb = settings.normalization.peakCeilingDb
        ) ?: return@withContext null

        val parentDir = outputWavFile.parentFile ?: sourceWavFile.parentFile
        val stamp = System.currentTimeMillis()
        val tempProcessedPcm = File(parentDir, "temp_dsp_stage1_$stamp.pcm")
        val tempNormPcm = File(parentDir, "temp_dsp_stage2_$stamp.pcm")

        try {
            coroutineContext.ensureActive()
            if (cancelFlag.get()) return@withContext null

            val ch = meta.channels.coerceIn(1, 2)
            prepare(meta.sampleRate, ch)

            val blockFrames = 2048
            val blockBytes = blockFrames * ch * 2
            val inByteBuf = ByteArray(blockBytes)
            val outByteBuf = ByteArray(blockBytes)
            val floatBuf = FloatArray(blockFrames * ch)

            var clippedClamped = 0L
            var nanSanitized = 0L

            val hasNormalization = !settings.globalBypass && settings.normalization.enabled
            val stage1Weight = if (hasNormalization) 0.72f else 0.90f

            RandomAccessFile(sourceWavFile, "r").use { raf ->
                raf.seek(meta.dataOffsetBytes)
                FileOutputStream(tempProcessedPcm).use { fos ->
                    var remainingBytes = meta.dataSizeBytes
                    var processedBytes = 0L
                    while (remainingBytes > 0L) {
                        coroutineContext.ensureActive()
                        if (cancelFlag.get()) {
                            return@withContext null
                        }
                        val toRead = min(inByteBuf.size.toLong(), remainingBytes).toInt()
                        val read = raf.read(inByteBuf, 0, toRead)
                        if (read <= 0) break
                        remainingBytes -= read

                        val sampleCount = PcmAudioUtils.pcm16BytesToFloats(inByteBuf, read, floatBuf)
                        val frames = sampleCount / ch
                        nanSanitized += PcmAudioUtils.sanitizeWithCount(floatBuf, frames * ch)

                        if (!settings.globalBypass && frames > 0) {
                            for (proc in chain) {
                                if (proc.isEnabled) {
                                    proc.processFrameBlock(floatBuf, frames, ch)
                                }
                            }
                        }

                        val (writtenBytes, clampedOrBad) = PcmAudioUtils.floatsToPcm16Bytes(floatBuf, frames * ch, outByteBuf)
                        clippedClamped += clampedOrBad
                        fos.write(outByteBuf, 0, writtenBytes)
                        processedBytes += read

                        val ratio = processedBytes.toFloat() / meta.dataSizeBytes.toFloat().coerceAtLeast(1f)
                        onProgress(0.05f + ratio * stage1Weight, "Processing DSP pipeline...")
                    }
                    fos.flush()
                }
            }

            if (cancelFlag.get()) return@withContext null

            var appliedNormGainDb = 0f
            val finalPcmForWav: File
            if (hasNormalization) {
                onProgress(0.78f, "Normalizing loudness safely...")
                appliedNormGainDb = LoudnessNormalizer.normalizeRawPcmFile(
                    inputPcm = tempProcessedPcm,
                    outputPcm = tempNormPcm,
                    sampleRate = meta.sampleRate,
                    channels = ch,
                    config = settings.normalization
                ) { normProgress ->
                    onProgress(0.78f + normProgress * 0.14f, "Normalizing loudness safely...")
                }
                finalPcmForWav = tempNormPcm
            } else {
                finalPcmForWav = tempProcessedPcm
            }

            if (cancelFlag.get()) return@withContext null
            coroutineContext.ensureActive()

            onProgress(0.94f, "Writing verified WAV container...")
            PcmAudioUtils.writeRawPcmToWav(
                pcmFile = finalPcmForWav,
                wavFile = outputWavFile,
                sampleRate = meta.sampleRate,
                channels = ch,
                bitDepth = 16
            )

            val afterAnalysis = LoudnessAnalyzer.analyzeWavFile(outputWavFile) ?: beforeAnalysis
            onProgress(1.0f, "DSP processing complete")

            collectMetrics(
                before = beforeAnalysis,
                after = afterAnalysis,
                appliedNormGainDb = appliedNormGainDb,
                clippedClamped = clippedClamped,
                nanSanitized = nanSanitized
            )
        } catch (t: Throwable) {
            if (outputWavFile.exists()) outputWavFile.delete()
            if (t is kotlinx.coroutines.CancellationException) throw t
            null
        } finally {
            if (tempProcessedPcm.exists()) tempProcessedPcm.delete()
            if (tempNormPcm.exists()) tempNormPcm.delete()
        }
    }

    private fun collectMetrics(
        before: LoudnessAnalysisResult,
        after: LoudnessAnalysisResult,
        appliedNormGainDb: Float,
        clippedClamped: Long,
        nanSanitized: Long
    ): DspProcessingMetrics {
        return DspProcessingMetrics(
            compressorMaxGainReductionDb = if (compressor.isEnabled) compressor.maxGainReductionDb else 0f,
            deEsserMaxReductionDb = if (deEsser.isEnabled) deEsser.maxReductionDb else 0f,
            limiterMaxReductionDb = if (limiter.isEnabled) limiter.maxReductionDb else 0f,
            noiseReductionAvgAttenuationDb = if (noiseReduction.isEnabled) noiseReduction.lastAverageAttenuationDb else 0f,
            gateClosedPercent = if (noiseGate.isEnabled) noiseGate.getClosedPercentage() else 0f,
            normalizationAppliedGainDb = appliedNormGainDb,
            outputClippedSamplesClamped = clippedClamped,
            nanOrInfSanitizedCount = nanSanitized,
            beforeAnalysis = before,
            afterAnalysis = after
        )
    }

    companion object {
        /**
         * Extracts an average STFT Noise Profile from a specific time range [startMs, startMs + durationMs] of a WAV file.
         */
        fun captureNoiseProfileFromWav(
            wavFile: File,
            startMs: Long = 0L,
            durationMs: Long = 1000L
        ): NoiseReductionConfig? {
            val meta = PcmAudioUtils.parseWavMetadata(wavFile) ?: return null
            val ch = meta.channels.coerceIn(1, 2)
            val bytesPerFrame = ch * 2
            val safeStartMs = startMs.coerceIn(0L, (meta.durationMs - 200L).coerceAtLeast(0L))
            val safeDurMs = durationMs.coerceIn(200L, 5000L)

            val startFrame = (safeStartMs * meta.sampleRate) / 1000L
            val targetFrames = ((safeDurMs * meta.sampleRate) / 1000L).toInt().coerceIn(512, meta.sampleRate * 5)
            val maxReadableBytes = min(
                (targetFrames.toLong() * bytesPerFrame),
                (meta.dataSizeBytes - startFrame * bytesPerFrame).coerceAtLeast(0L)
            ).toInt()
            if (maxReadableBytes < 512) return null

            val byteBuf = ByteArray(maxReadableBytes)
            RandomAccessFile(wavFile, "r").use { raf ->
                raf.seek(meta.dataOffsetBytes + startFrame * bytesPerFrame)
                raf.readFully(byteBuf)
            }

            val allFloats = FloatArray(byteBuf.size / 2)
            val sampleCount = PcmAudioUtils.pcm16BytesToFloats(byteBuf, byteBuf.size, allFloats)
            val monoFloats = if (ch == 1) {
                allFloats
            } else {
                val frameCount = sampleCount / 2
                FloatArray(frameCount) { f ->
                    0.5f * (allFloats[f * 2] + allFloats[f * 2 + 1])
                }
            }

            val (profileMags, rmsDb) = NoiseReductionProcessor.captureNoiseProfile(monoFloats, meta.sampleRate)
            if (profileMags.isEmpty()) return null

            return NoiseReductionConfig(
                enabled = true,
                mode = NoiseReductionMode.NOISE_PROFILE,
                amount = 0.40f,
                profilePreset = "conservative",
                noiseProfileMagnitude = profileMags,
                profileFftSize = 1024,
                profileSampleRate = meta.sampleRate,
                profileDurationMs = safeDurMs,
                profileStartMs = safeStartMs,
                profileRmsDb = rmsDb
            )
        }
    }
}
