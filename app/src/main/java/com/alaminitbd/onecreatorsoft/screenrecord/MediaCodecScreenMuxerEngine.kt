package com.alaminitbd.onecreatorsoft.screenrecord

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class MuxerEngineConfig(
    val outputFile: File,
    val width: Int,
    val height: Int,
    val densityDpi: Int,
    val fps: Int,
    val videoBitrateBps: Int,
    val audioMode: ScreenRecordAudioMode,
    val internalGainPercent: Int = 100,
    val micGainPercent: Int = 100,
    val audioBitrateBps: Int = 128_000
)

sealed class MuxerStartResult {
    data class Started(
        val sampleRate: Int,
        val channelCount: Int
    ) : MuxerStartResult()

    data class Failure(
        val errorKey: String,
        val message: String,
        val canFallbackToMic: Boolean = true
    ) : MuxerStartResult()
}

data class MuxerStopSummary(
    val success: Boolean,
    val file: File,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val hadInternalAudioSignal: Boolean,
    val hadMicAudioSignal: Boolean,
    val wroteAudioSamples: Boolean,
    val wroteVideoSamples: Boolean,
    val failureReason: String? = null
)

/**
 * Custom AVC Surface + AAC LC + MediaMuxer capture engine used exclusively for modes requiring
 * Android 10+ internal playback audio (INTERNAL_AUDIO_ONLY and INTERNAL_AUDIO_AND_MICROPHONE).
 * Standard VIDEO_ONLY and MICROPHONE modes continue using the lighter Batch 1 MediaRecorder path.
 */
class MediaCodecScreenMuxerEngine(
    private val context: Context,
    private val capabilities: DeviceEncoderCapabilities
) {
    private val TAG = "MediaCodecMuxerEngine"

    private val timebase = RecordingTimebase()
    private val internalEngine = AudioPlaybackCaptureEngine(context)
    private var mixer: AudioPlaybackCaptureMixer? = null

    private var videoCodec: MediaCodec? = null
    private var audioCodec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var micAudioRecord: AudioRecord? = null
    private var mediaMuxer: MediaMuxer? = null
    private var muxerSink: MuxerSink? = null
    private var coordinator: MuxerTrackCoordinator? = null

    private val isRunning = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)
    private val isStopping = AtomicBoolean(false)

    private var internalCaptureThread: Thread? = null
    private var micCaptureThread: Thread? = null
    private var audioEncodeThread: Thread? = null
    private var videoDrainThread: Thread? = null

    private var activeConfig: MuxerEngineConfig? = null
    private var effectiveUseMic: Boolean = false
    private var effectiveAudioSampleRate: Int = 48000
    private var effectiveAudioChannels: Int = 2
    private var onTelemetryCallback: ((AudioTelemetrySnapshot) -> Unit)? = null
    private var onRuntimeNoticeCallback: ((String) -> Unit)? = null
    private var onAsyncFatalErrorCallback: ((String) -> Unit)? = null

    @Volatile
    private var lastTelemetryDispatchMs: Long = 0L

    @SuppressLint("MissingPermission")
    fun start(
        mediaProjection: MediaProjection?,
        config: MuxerEngineConfig,
        onTelemetry: (AudioTelemetrySnapshot) -> Unit,
        onRuntimeNotice: (String) -> Unit,
        onAsyncFatalError: (String) -> Unit
    ): MuxerStartResult {
        val prereqError = validateStartPrerequisites(
            config = config,
            capabilities = capabilities,
            sdkInt = Build.VERSION.SDK_INT,
            hasRecordAudioPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
        if (prereqError != null) return prereqError

        if (mediaProjection == null) {
            return MuxerStartResult.Failure(
                errorKey = "screen_rec_consent_denied",
                message = "Active MediaProjection consent is missing."
            )
        }

        activeConfig = config
        onTelemetryCallback = onTelemetry
        onRuntimeNoticeCallback = onRuntimeNotice
        onAsyncFatalErrorCallback = onAsyncFatalError

        // 1. Prepare Internal Audio Capture (API 29+)
        val internalPrep = internalEngine.prepare(
            mediaProjection = mediaProjection,
            config = InternalAudioCaptureConfig(preferredSampleRates = listOf(48000, 44100), preferredChannelCount = 2)
        )
        if (internalPrep is InternalAudioCaptureResult.Failure) {
            releaseAll()
            return MuxerStartResult.Failure(
                errorKey = internalPrep.errorKey,
                message = internalPrep.detailMessage,
                canFallbackToMic = internalPrep.canFallbackToMic
            )
        }
        val intReady = internalPrep as InternalAudioCaptureResult.Ready
        effectiveAudioSampleRate = intReady.sampleRate
        effectiveAudioChannels = intReady.channelCount

        // 2. Optionally prepare Microphone AudioRecord if dual-audio requested
        var micSampleRate = intReady.sampleRate
        var micChannelCount = 1
        var micBufferBytes = 4096
        if (config.audioMode.usesMicrophoneInput) {
            val micSetup = tryPrepareMicAudioRecord(preferredRate = intReady.sampleRate)
            if (micSetup != null) {
                micAudioRecord = micSetup.record
                micSampleRate = micSetup.sampleRate
                micChannelCount = micSetup.channels
                micBufferBytes = micSetup.bufferBytes
                effectiveUseMic = true
            } else {
                effectiveUseMic = false
                onRuntimeNotice("Microphone input could not initialize; recording Internal Audio only.")
            }
        } else {
            effectiveUseMic = false
        }

        val activeMixer = AudioPlaybackCaptureMixer(
            outputSampleRate = effectiveAudioSampleRate,
            outputChannelCount = effectiveAudioChannels
        ).apply {
            updateGains(config.internalGainPercent, config.micGainPercent)
        }
        mixer = activeMixer

        // 3. Configure AVC Video Encoder, AAC Audio Encoder, and MediaMuxer
        try {
            val avcFormat = createAvcFormat(
                width = config.width,
                height = config.height,
                fps = config.fps,
                bitrateBps = config.videoBitrateBps
            )
            val vCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(avcFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            val surface = vCodec.createInputSurface()

            val aacFormat = createAacFormat(
                sampleRate = effectiveAudioSampleRate,
                channelCount = effectiveAudioChannels,
                bitrateBps = config.audioBitrateBps.coerceAtMost(capabilities.aacMaxBitrateBps)
            )
            val aCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }

            config.outputFile.parentFile?.mkdirs()
            val muxer = MediaMuxer(config.outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val sink = AndroidMediaMuxerSink(muxer)

            videoCodec = vCodec
            inputSurface = surface
            audioCodec = aCodec
            mediaMuxer = muxer
            muxerSink = sink
            coordinator = MuxerTrackCoordinator(expectAudioTrack = true)

            virtualDisplay = mediaProjection.createVirtualDisplay(
                "ARCreatorScreenMuxer",
                config.width,
                config.height,
                config.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                surface,
                null,
                null
            )

            // Start hardware sources cleanly before worker loops
            timebase.start()
            isPaused.set(false)
            isStopping.set(false)
            isRunning.set(true)

            vCodec.start()
            aCodec.start()

            if (!internalEngine.startRecording()) {
                throw IllegalStateException("Internal AudioPlaybackCapture AudioRecord failed to start.")
            }
            micAudioRecord?.let { rec ->
                runCatching { rec.startRecording() }.onFailure {
                    Log.w(TAG, "Mic AudioRecord.startRecording failed; continuing internal-only", it)
                    runCatching { rec.release() }
                    micAudioRecord = null
                    effectiveUseMic = false
                    onRuntimeNotice("Microphone input failed to start; continuing Internal Audio only.")
                }
            }

            startWorkerThreads(
                vCodec = vCodec,
                aCodec = aCodec,
                sink = sink,
                coord = coordinator!!,
                mixer = activeMixer,
                internalBufBytes = intReady.bufferSizeBytes,
                micRate = micSampleRate,
                micChannels = micChannelCount,
                micBufBytes = micBufferBytes
            )

            return MuxerStartResult.Started(
                sampleRate = effectiveAudioSampleRate,
                channelCount = effectiveAudioChannels
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Failed starting MediaCodecScreenMuxerEngine", t)
            releaseAll()
            if (config.outputFile.exists()) config.outputFile.delete()
            return MuxerStartResult.Failure(
                errorKey = "screen_rec_muxer_init_failed",
                message = t.localizedMessage ?: "Failed initializing MediaCodec/MediaMuxer pipeline.",
                canFallbackToMic = true
            )
        }
    }

    fun updateGains(internalPercent: Int, micPercent: Int) {
        mixer?.updateGains(internalPercent, micPercent)
    }

    fun pause(): Long? {
        if (!isRunning.get() || isPaused.get() || isStopping.get()) return null
        val frozenMs = timebase.pause() ?: return null
        isPaused.set(true)
        internalEngine.markPaused()
        applyVideoSuspend(suspend = true)
        mixer?.clearQueues()
        return frozenMs
    }

    fun resume(): Boolean {
        if (!isRunning.get() || !isPaused.get() || isStopping.get()) return false
        mixer?.clearQueues()
        if (!timebase.resume()) return false
        isPaused.set(false)
        internalEngine.markResumed()
        applyVideoSuspend(suspend = false)
        requestSyncKeyframe()
        return true
    }

    fun currentElapsedMs(): Long = timebase.currentActiveElapsedMs()

    fun stopAndFinalize(): MuxerStopSummary {
        val cfg = activeConfig
        if (isStopping.getAndSet(true)) {
            return MuxerStopSummary(
                success = false,
                file = cfg?.outputFile ?: File(""),
                durationMs = 0L,
                width = cfg?.width ?: 0,
                height = cfg?.height ?: 0,
                fileSizeBytes = 0L,
                hadInternalAudioSignal = false,
                hadMicAudioSignal = false,
                wroteAudioSamples = false,
                wroteVideoSamples = false,
                failureReason = "Duplicate stop"
            )
        }

        val finalDurationMs = timebase.finalizeStop()
        val wasPaused = isPaused.getAndSet(false)
        isRunning.set(false)

        if (wasPaused) {
            // Wake AVC encoder cleanly so signalEndOfInputStream() drains EOS reliably
            applyVideoSuspend(suspend = false)
        }

        // Stop audio readers first so queues stop receiving new samples
        internalEngine.release()
        micAudioRecord?.let { rec ->
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
            }
            runCatching { rec.release() }
        }
        micAudioRecord = null

        runCatching { internalCaptureThread?.join(1500L) }
        runCatching { micCaptureThread?.join(1500L) }

        // Signal end of video surface stream
        runCatching { videoCodec?.signalEndOfInputStream() }

        // Wait for audio encode/drain and video drain threads to observe EOS
        runCatching { audioEncodeThread?.join(3500L) }
        runCatching { videoDrainThread?.join(3500L) }

        val coord = coordinator
        val wroteAudio = (coord?.audioSamplesWritten ?: 0L) > 0L
        val wroteVideo = (coord?.videoSamplesWritten ?: 0L) > 0L
        val hadIntSignal = (mixer?.totalNonZeroInternalSamples ?: 0L) > 0L
        val hadMicSignal = (mixer?.totalNonZeroMicSamples ?: 0L) > 0L

        var muxerStoppedCleanly = false
        try {
            if (coord != null && coord.isStarted) {
                mediaMuxer?.stop()
                muxerStoppedCleanly = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "MediaMuxer.stop threw exception", t)
        }

        releaseAll()

        val outFile = cfg?.outputFile ?: File("")
        val validMp4 = muxerStoppedCleanly && wroteVideo && outFile.exists() && outFile.length() > 0L
        if (!validMp4 && outFile.exists()) {
            outFile.delete()
        }

        return MuxerStopSummary(
            success = validMp4,
            file = outFile,
            durationMs = finalDurationMs,
            width = cfg?.width ?: 1080,
            height = cfg?.height ?: 1920,
            fileSizeBytes = if (validMp4) outFile.length() else 0L,
            hadInternalAudioSignal = hadIntSignal,
            hadMicAudioSignal = hadMicSignal,
            wroteAudioSamples = wroteAudio,
            wroteVideoSamples = wroteVideo,
            failureReason = if (!validMp4) "Incomplete or invalid MediaMuxer MP4 output." else null
        )
    }

    private fun startWorkerThreads(
        vCodec: MediaCodec,
        aCodec: MediaCodec,
        sink: MuxerSink,
        coord: MuxerTrackCoordinator,
        mixer: AudioPlaybackCaptureMixer,
        internalBufBytes: Int,
        micRate: Int,
        micChannels: Int,
        micBufBytes: Int
    ) {
        // Thread 1: Internal Playback Capture Reader
        internalCaptureThread = Thread({
            val buf = ByteArray(internalBufBytes.coerceAtLeast(2048))
            while (isRunning.get() && !isStopping.get()) {
                val read = internalEngine.readPcmBlocking(buf)
                if (read > 0) {
                    if (!isPaused.get()) {
                        mixer.pushInternalPcmBytes(
                            bytes = buf,
                            bytesRead = read,
                            sourceSampleRate = effectiveAudioSampleRate,
                            sourceChannels = effectiveAudioChannels
                        )
                    }
                } else if (read == AudioRecord.ERROR_DEAD_OBJECT || read == AudioRecord.ERROR_INVALID_OPERATION) {
                    Log.w(TAG, "Internal AudioPlaybackCapture read error $read")
                    onRuntimeNoticeCallback?.invoke("Internal audio stream interrupted by system or source policy.")
                    break
                } else {
                    SystemClock.sleep(10L)
                }
            }
        }, "AR-InternalAudioReader").apply { start() }

        // Thread 2: Optional Microphone Reader (for INTERNAL_AUDIO_AND_MICROPHONE)
        if (effectiveUseMic && micAudioRecord != null) {
            micCaptureThread = Thread({
                val buf = ByteArray(micBufBytes.coerceAtLeast(2048))
                val rec = micAudioRecord
                while (isRunning.get() && !isStopping.get() && rec != null) {
                    val read = try {
                        rec.read(buf, 0, buf.size)
                    } catch (_: Throwable) {
                        AudioRecord.ERROR_DEAD_OBJECT
                    }
                    if (read > 0) {
                        if (!isPaused.get()) {
                            mixer.pushMicPcmBytes(
                                bytes = buf,
                                bytesRead = read,
                                sourceSampleRate = micRate,
                                sourceChannels = micChannels
                            )
                        }
                    } else if (read < 0) {
                        Log.w(TAG, "Mic AudioRecord read error $read")
                        effectiveUseMic = false
                        onRuntimeNoticeCallback?.invoke("Microphone input disconnected; continuing with Internal Audio only.")
                        break
                    } else {
                        SystemClock.sleep(10L)
                    }
                }
            }, "AR-MicAudioReader").apply { start() }
        }

        // Thread 3: Audio Mixer -> AAC MediaCodec Encoder -> MediaMuxer
        audioEncodeThread = Thread({
            runAudioEncodeAndDrainLoop(aCodec, sink, coord, mixer)
        }, "AR-AacMuxerThread").apply { start() }

        // Thread 4: AVC Surface MediaCodec Output Drain -> MediaMuxer
        videoDrainThread = Thread({
            runVideoDrainLoop(vCodec, sink, coord)
        }, "AR-AvcMuxerThread").apply { start() }
    }

    private fun runAudioEncodeAndDrainLoop(
        aCodec: MediaCodec,
        sink: MuxerSink,
        coord: MuxerTrackCoordinator,
        mixer: AudioPlaybackCaptureMixer
    ) {
        val frameChunkSize = 1024
        val bufferInfo = MediaCodec.BufferInfo()
        var eosSent = false
        var outputEos = false
        var lastAudioOutPtsUs = -1L

        try {
            while (!outputEos) {
                val stopped = !isRunning.get() || isStopping.get()

                // 1. Feed mixed PCM into AAC input buffers
                if (!eosSent) {
                    if (isPaused.get() && !stopped) {
                        SystemClock.sleep(15L)
                    } else {
                        val mixedShorts = mixer.pollMixedChunk(
                            framesToRead = frameChunkSize,
                            useInternal = true,
                            useMic = effectiveUseMic
                        )

                        if (mixedShorts.isNotEmpty()) {
                            val pcmBytes = AudioPlaybackCaptureMixer.shortsToLittleEndianBytes(mixedShorts)
                            val frameCount = mixedShorts.size / mixer.outputChannelCount
                            val ptsUs = timebase.nextAudioPtsUs(frameCount, mixer.outputSampleRate)
                            queuePcmChunkToCodec(aCodec, pcmBytes, ptsUs)
                            maybeDispatchTelemetry(mixer)
                        } else if (stopped) {
                            val inIdx = aCodec.dequeueInputBuffer(10_000L)
                            if (inIdx >= 0) {
                                val eosPts = timebase.nextAudioPtsUs(0, mixer.outputSampleRate)
                                aCodec.queueInputBuffer(inIdx, 0, 0, eosPts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                eosSent = true
                            }
                        } else {
                            SystemClock.sleep(10L)
                        }
                    }
                }

                // 2. Drain encoded AAC frames into MediaMuxer
                val outIdx = aCodec.dequeueOutputBuffer(bufferInfo, 5_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        coord.onAudioFormatReady(aCodec.outputFormat, sink)
                    }
                    outIdx >= 0 -> {
                        val outBuf = aCodec.getOutputBuffer(outIdx)
                        val isCodecConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (isCodecConfig) {
                            bufferInfo.size = 0
                        }
                        if (outBuf != null && bufferInfo.size > 0 && !isCodecConfig) {
                            val muxerReady = coord.awaitMuxerStarted(timeoutMs = 1500L) { isStopping.get() }
                            if (muxerReady) {
                                val safePts = normalizeMonotonicPts(bufferInfo.presentationTimeUs, lastAudioOutPtsUs)
                                lastAudioOutPtsUs = safePts
                                bufferInfo.presentationTimeUs = safePts
                                coord.writeAudioSample(sink, outBuf, bufferInfo)
                            }
                        }
                        aCodec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputEos = true
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            if (!isStopping.get()) {
                Log.e(TAG, "Audio encode/mux loop failed", t)
                onAsyncFatalErrorCallback?.invoke(t.localizedMessage ?: "Audio encoding error.")
            }
        }
    }

    private fun queuePcmChunkToCodec(aCodec: MediaCodec, pcmBytes: ByteArray, basePtsUs: Long) {
        var offset = 0
        var chunkPts = basePtsUs
        while (offset < pcmBytes.size && !isStopping.get()) {
            val inIdx = aCodec.dequeueInputBuffer(10_000L)
            if (inIdx < 0) continue
            val inputBuf = aCodec.getInputBuffer(inIdx) ?: continue
            inputBuf.clear()
            val chunkLen = minOf(inputBuf.remaining(), pcmBytes.size - offset)
            inputBuf.put(pcmBytes, offset, chunkLen)
            aCodec.queueInputBuffer(inIdx, 0, chunkLen, chunkPts, 0)
            val framesInChunk = chunkLen / (effectiveAudioChannels * 2)
            chunkPts += (framesInChunk * 1_000_000L) / effectiveAudioSampleRate.coerceAtLeast(8000)
            offset += chunkLen
        }
    }

    private fun runVideoDrainLoop(
        vCodec: MediaCodec,
        sink: MuxerSink,
        coord: MuxerTrackCoordinator
    ) {
        val bufferInfo = MediaCodec.BufferInfo()
        var outputEos = false
        var lastVideoOutPtsUs = -1L

        try {
            while (!outputEos) {
                val outIdx = vCodec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        coord.onVideoFormatReady(vCodec.outputFormat, sink)
                    }
                    outIdx >= 0 -> {
                        val outBuf = vCodec.getOutputBuffer(outIdx)
                        val isCodecConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (isCodecConfig) {
                            bufferInfo.size = 0
                        }
                        // Discard stray surface frames emitted while paused so paused intervals stay excluded
                        if (outBuf != null && bufferInfo.size > 0 && !isCodecConfig && !isPaused.get()) {
                            val muxerReady = coord.awaitMuxerStarted(timeoutMs = 1500L) { isStopping.get() }
                            if (muxerReady) {
                                val mappedPts = timebase.nextVideoPtsUs()
                                val safePts = normalizeMonotonicPts(mappedPts, lastVideoOutPtsUs)
                                lastVideoOutPtsUs = safePts
                                bufferInfo.presentationTimeUs = safePts
                                coord.writeVideoSample(sink, outBuf, bufferInfo)
                            }
                        }
                        vCodec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputEos = true
                        }
                    }
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (isStopping.get() && !isRunning.get()) {
                            // Keep waiting briefly for encoder EOS until stopAndFinalize join timeout
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            if (!isStopping.get()) {
                Log.e(TAG, "Video drain/mux loop failed", t)
                onAsyncFatalErrorCallback?.invoke(t.localizedMessage ?: "Video encoding error.")
            }
        }
    }

    private fun maybeDispatchTelemetry(mixer: AudioPlaybackCaptureMixer) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastTelemetryDispatchMs >= 100L) {
            lastTelemetryDispatchMs = now
            val dualFallback = activeConfig?.audioMode == ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE &&
                !effectiveUseMic
            onTelemetryCallback?.invoke(mixer.currentSnapshot(isDualFallbackToSingle = dualFallback))
        }
    }

    private fun applyVideoSuspend(suspend: Boolean) {
        runCatching {
            val params = Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_SUSPEND, if (suspend) 1 else 0)
            }
            videoCodec?.setParameters(params)
        }
    }

    private fun requestSyncKeyframe() {
        runCatching {
            val params = Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
            }
            videoCodec?.setParameters(params)
        }
    }

    private data class MicSetup(
        val record: AudioRecord,
        val sampleRate: Int,
        val channels: Int,
        val bufferBytes: Int
    )

    @SuppressLint("MissingPermission")
    private fun tryPrepareMicAudioRecord(preferredRate: Int): MicSetup? {
        val rates = listOf(preferredRate, 48000, 44100).distinct()
        for (rate in rates) {
            for (ch in listOf(1, 2)) {
                val mask = if (ch == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
                val minBuf = try {
                    AudioRecord.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT)
                } catch (_: Throwable) {
                    AudioRecord.ERROR
                }
                if (minBuf <= 0) continue
                val bufSize = (minBuf * 2).coerceAtLeast(4096)
                val rec = try {
                    AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        rate,
                        mask,
                        AudioFormat.ENCODING_PCM_16BIT,
                        bufSize
                    )
                } catch (_: Throwable) {
                    null
                }
                if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                    return MicSetup(rec, rate, ch, bufSize)
                } else {
                    runCatching { rec?.release() }
                }
            }
        }
        return null
    }

    fun releaseAll() {
        isRunning.set(false)
        isPaused.set(false)
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { internalEngine.release() }
        micAudioRecord?.let { rec ->
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) rec.stop()
            }
            runCatching { rec.release() }
        }
        micAudioRecord = null
        runCatching { videoCodec?.stop() }
        runCatching { videoCodec?.release() }
        videoCodec = null
        runCatching { inputSurface?.release() }
        inputSurface = null
        runCatching { audioCodec?.stop() }
        runCatching { audioCodec?.release() }
        audioCodec = null
        runCatching { mediaMuxer?.release() }
        mediaMuxer = null
        muxerSink = null
        coordinator = null
        timebase.reset()
        mixer?.reset()
    }

    @VisibleForTesting
    internal interface MuxerSink {
        fun addTrack(format: MediaFormat): Int
        fun start()
        fun writeSampleData(trackIndex: Int, byteBuf: ByteBuffer, bufferInfo: MediaCodec.BufferInfo)
    }

    private class AndroidMediaMuxerSink(private val muxer: MediaMuxer) : MuxerSink {
        override fun addTrack(format: MediaFormat): Int = muxer.addTrack(format)
        override fun start() = muxer.start()
        override fun writeSampleData(trackIndex: Int, byteBuf: ByteBuffer, bufferInfo: MediaCodec.BufferInfo) {
            muxer.writeSampleData(trackIndex, byteBuf, bufferInfo)
        }
    }

    /**
     * Thread-safe coordinator guaranteeing MediaMuxer tracks are added and muxer.start() completes
     * BEFORE any encoded sample is written by either track thread.
     */
    @VisibleForTesting
    internal class MuxerTrackCoordinator(
        private val expectAudioTrack: Boolean
    ) {
        private val lock = Any()
        private val startedLatch = CountDownLatch(1)

        var videoTrackIndex: Int = -1
            private set
        var audioTrackIndex: Int = -1
            private set
        var isStarted: Boolean = false
            private set
        var videoSamplesWritten: Long = 0L
            private set
        var audioSamplesWritten: Long = 0L
            private set

        private var videoFormatSet = false
        private var audioFormatSet = false

        fun onVideoFormatReady(format: MediaFormat, sink: MuxerSink): Boolean {
            synchronized(lock) {
                if (videoFormatSet || isStarted) return false
                videoTrackIndex = sink.addTrack(format)
                videoFormatSet = true
                return tryStartMuxerLocked(sink)
            }
        }

        fun onAudioFormatReady(format: MediaFormat, sink: MuxerSink): Boolean {
            synchronized(lock) {
                if (!expectAudioTrack || audioFormatSet || isStarted) return false
                audioTrackIndex = sink.addTrack(format)
                audioFormatSet = true
                return tryStartMuxerLocked(sink)
            }
        }

        private fun tryStartMuxerLocked(sink: MuxerSink): Boolean {
            val allReady = videoFormatSet && (!expectAudioTrack || audioFormatSet)
            if (allReady && !isStarted) {
                sink.start()
                isStarted = true
                startedLatch.countDown()
                return true
            }
            return false
        }

        fun awaitMuxerStarted(timeoutMs: Long, isStopping: () -> Boolean): Boolean {
            if (isStarted) return true
            val deadline = SystemClock.elapsedRealtime() + timeoutMs
            while (!isStarted) {
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining <= 0L) return isStarted
                if (isStopping() && startedLatch.count > 0L) {
                    startedLatch.await(remaining.coerceAtMost(200L), TimeUnit.MILLISECONDS)
                    return isStarted
                }
                startedLatch.await(remaining.coerceAtMost(50L), TimeUnit.MILLISECONDS)
            }
            return isStarted
        }

        fun writeVideoSample(sink: MuxerSink, buffer: ByteBuffer, info: MediaCodec.BufferInfo): Boolean {
            synchronized(lock) {
                if (!isStarted || videoTrackIndex < 0) return false
                buffer.position(info.offset)
                buffer.limit(info.offset + info.size)
                sink.writeSampleData(videoTrackIndex, buffer, info)
                videoSamplesWritten++
                return true
            }
        }

        fun writeAudioSample(sink: MuxerSink, buffer: ByteBuffer, info: MediaCodec.BufferInfo): Boolean {
            synchronized(lock) {
                if (!isStarted || audioTrackIndex < 0) return false
                buffer.position(info.offset)
                buffer.limit(info.offset + info.size)
                sink.writeSampleData(audioTrackIndex, buffer, info)
                audioSamplesWritten++
                return true
            }
        }
    }

    companion object {
        @VisibleForTesting
        internal fun validateStartPrerequisites(
            config: MuxerEngineConfig,
            capabilities: DeviceEncoderCapabilities,
            sdkInt: Int,
            hasRecordAudioPerm: Boolean
        ): MuxerStartResult.Failure? {
            if (!capabilities.hasAvcEncoder) {
                return MuxerStartResult.Failure(
                    errorKey = "screen_rec_muxer_init_failed",
                    message = "Hardware AVC video encoder unavailable on this device.",
                    canFallbackToMic = false
                )
            }
            if (config.audioMode.usesInternalAudio && sdkInt < Build.VERSION_CODES.Q) {
                return MuxerStartResult.Failure(
                    errorKey = "screen_rec_internal_api29_required",
                    message = "Internal audio capture requires Android 10 (API 29) or higher.",
                    canFallbackToMic = true
                )
            }
            if (config.audioMode.usesCustomMuxerPipeline && !capabilities.hasAacEncoder) {
                return MuxerStartResult.Failure(
                    errorKey = "screen_rec_audio_encoder_unavailable",
                    message = "AAC audio encoder unavailable on this device.",
                    canFallbackToMic = false
                )
            }
            if (config.audioMode.requiresRecordAudioPermission && !hasRecordAudioPerm) {
                return MuxerStartResult.Failure(
                    errorKey = "screen_rec_mic_permission_required",
                    message = "RECORD_AUDIO permission is required for audio capture.",
                    canFallbackToMic = false
                )
            }
            if (config.width < 16 || config.height < 16 || config.fps <= 0 || config.videoBitrateBps <= 0) {
                return MuxerStartResult.Failure(
                    errorKey = "screen_rec_muxer_init_failed",
                    message = "Invalid video encoding dimensions or bitrate.",
                    canFallbackToMic = true
                )
            }
            return null
        }

        @VisibleForTesting
        internal fun createAvcFormat(
            width: Int,
            height: Int,
            fps: Int,
            bitrateBps: Int
        ): MediaFormat {
            return MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
        }

        @VisibleForTesting
        internal fun createAacFormat(
            sampleRate: Int,
            channelCount: Int,
            bitrateBps: Int
        ): MediaFormat {
            return MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
        }

        @VisibleForTesting
        internal fun normalizeMonotonicPts(candidatePtsUs: Long, lastPtsUs: Long): Long {
            val nonNegative = candidatePtsUs.coerceAtLeast(0L)
            return if (lastPtsUs >= 0L && nonNegative <= lastPtsUs) {
                lastPtsUs + 1L
            } else {
                nonNegative
            }
        }
    }
}
