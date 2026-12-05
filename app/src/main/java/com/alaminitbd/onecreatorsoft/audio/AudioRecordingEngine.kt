package com.alaminitbd.onecreatorsoft.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import com.alaminitbd.onecreatorsoft.audio.hardware.AudioInputRouter
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceInfo
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneMonitor
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneSignalCalculator
import com.alaminitbd.onecreatorsoft.audio.model.AudioRecordingConfig
import com.alaminitbd.onecreatorsoft.audio.model.RecordingState
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

class AudioRecordingEngine(private val context: Context) {
    private val TAG = "AudioRecordingEngine"

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null
    private val isRecording = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)
    private val sessionLock = Any()

    private var tempPcmFile: File? = null
    private var finalOutputFile: File? = null
    private var activeConfig: AudioRecordingConfig = AudioRecordingConfig(sampleRate = 48000, channelCount = 1, bitDepth = 16)
    private var recordingStartTime = 0L
    private var pausedDurationAccumulator = 0L
    private var pauseStartTime = 0L

    val activeRoutedDevice: AudioDeviceInfo?
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) audioRecord?.routedDevice else null

    var state: RecordingState = RecordingState.IDLE
        private set

    fun getActiveConfig(): AudioRecordingConfig = activeConfig

    @SuppressLint("MissingPermission")
    fun startRecording(
        projectId: String,
        config: AudioRecordingConfig = AudioRecordingConfig(sampleRate = 48000, channelCount = 1, bitDepth = 16),
        preferredDevice: AudioDeviceInfo? = null,
        preferredDeviceInfo: MicrophoneDeviceInfo? = null,
        onTick: (durationMs: Long, peakAmplitude: Float) -> Unit,
        onTelemetryTick: ((durationMs: Long, peakAmplitude: Float, rmsAmplitude: Float, isClipping: Boolean, isSilent: Boolean) -> Unit)? = null,
        onRouteVerified: ((AudioInputRouter.RouteAttemptResult) -> Unit)? = null,
        onDisconnectDetected: ((String) -> Unit)? = null,
        onError: (String) -> Unit
    ) {
        synchronized(sessionLock) {
            if (state != RecordingState.IDLE || isRecording.get()) {
                Log.w(TAG, "Ignoring startRecording: session already in state $state")
                return
            }

            val resolvedSampleRate = config.sampleRate
            val resolvedChannels = config.channelCount.coerceIn(1, 2)
            val channelConfig = if (resolvedChannels == 1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT

            val minBufferSize = try {
                AudioRecord.getMinBufferSize(resolvedSampleRate, channelConfig, audioFormat)
            } catch (e: Exception) {
                AudioRecord.ERROR
            }
            if (minBufferSize <= 0) {
                onError("Unsupported audio recording configuration (${resolvedSampleRate}Hz / ${resolvedChannels}ch)")
                return
            }

            val bufferSize = (minBufferSize * 2).coerceAtLeast(4096)

            try {
                val rec = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    resolvedSampleRate,
                    channelConfig,
                    audioFormat,
                    bufferSize
                )

                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    onError("Failed to initialize microphone hardware")
                    return
                }

                audioRecord = rec
                activeConfig = config.copy(
                    sampleRate = resolvedSampleRate,
                    channelCount = resolvedChannels,
                    bitDepth = 16
                )

                val targetRaw = preferredDeviceInfo?.rawAudioDeviceInfo ?: preferredDevice
                var preferredApplied = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && targetRaw != null) {
                    try {
                        preferredApplied = rec.setPreferredDevice(targetRaw)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to set preferredDevice on AudioRecord", e)
                    }
                }

                val audioDir = ProjectStorageManager.getProjectFolderDir(context, projectId, ProjectStorageManager.FOLDER_AUDIO)
                val stamp = System.currentTimeMillis()
                tempPcmFile = File(audioDir, "temp_rec_$stamp.pcm")
                finalOutputFile = File(audioDir, "REC_AUDIO_$stamp.wav")

                rec.startRecording()

                val routeResult = AudioInputRouter.verifyCurrentRoute(
                    audioRecord = rec,
                    preferredDevice = preferredDeviceInfo,
                    preferredAccepted = preferredApplied
                )
                onRouteVerified?.invoke(routeResult)

                isRecording.set(true)
                isPaused.set(false)
                state = RecordingState.RECORDING
                recordingStartTime = System.currentTimeMillis()
                pausedDurationAccumulator = 0L

                val monitor = MicrophoneMonitor().apply { reset(recordingStartTime) }

                recordingJob = CoroutineScope(Dispatchers.IO).launch {
                    val outputStream = FileOutputStream(tempPcmFile)
                    val buffer = ByteArray(bufferSize)
                    val shortBuffer = ShortArray(bufferSize / 2)

                    try {
                        while (isRecording.get() && isActive) {
                            if (isPaused.get()) {
                                delay(50L)
                                continue
                            }

                            val bytesRead = audioRecord?.read(buffer, 0, buffer.size) ?: -1
                            if (bytesRead > 0) {
                                outputStream.write(buffer, 0, bytesRead)

                                val shortsCount = MicrophoneSignalCalculator.bytesToShorts(buffer, bytesRead, shortBuffer)
                                val analysis = monitor.analyzeWindow(shortBuffer, shortsCount, System.currentTimeMillis())

                                val now = System.currentTimeMillis()
                                val duration = now - recordingStartTime - pausedDurationAccumulator

                                withContext(Dispatchers.Main) {
                                    onTick(duration, analysis.peakNormalized)
                                    onTelemetryTick?.invoke(
                                        duration,
                                        analysis.peakNormalized,
                                        analysis.rmsNormalized,
                                        analysis.isStickyClipping,
                                        analysis.isProlongedSilence
                                    )
                                }
                            } else if (bytesRead < 0) {
                                Log.w(TAG, "AudioRecord.read returned error code $bytesRead (possible hardware disconnect)")
                                val lostName = preferredDeviceInfo?.name ?: routeResult.routedDeviceName ?: "Microphone"
                                withContext(Dispatchers.Main) {
                                    onDisconnectDetected?.invoke(lostName)
                                }
                                break
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Audio recording loop error", e)
                        withContext(Dispatchers.Main) {
                            onError("Recording error: ${e.message}")
                        }
                    } finally {
                        try {
                            outputStream.flush()
                            outputStream.close()
                        } catch (ignored: Exception) {}
                    }
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "Microphone permission missing", e)
                onError("Microphone permission not granted")
                reset()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start recording", e)
                onError("Failed to start recording: ${e.message}")
                reset()
            }
        }
    }

    fun pauseRecording() {
        if (state == RecordingState.RECORDING) {
            isPaused.set(true)
            pauseStartTime = System.currentTimeMillis()
            state = RecordingState.PAUSED
        }
    }

    fun resumeRecording() {
        if (state == RecordingState.PAUSED) {
            val pausedDuration = System.currentTimeMillis() - pauseStartTime
            pausedDurationAccumulator += pausedDuration
            isPaused.set(false)
            state = RecordingState.RECORDING
        }
    }

    suspend fun stopRecording(config: AudioRecordingConfig? = null): File? = withContext(Dispatchers.IO) {
        if (!isRecording.get() && state == RecordingState.IDLE) return@withContext null

        val effectiveConfig = config ?: activeConfig
        state = RecordingState.FINALIZING
        isRecording.set(false)
        isPaused.set(false)

        try {
            audioRecord?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping audioRecord", e)
        }
        try {
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing audioRecord", e)
        }
        audioRecord = null

        recordingJob?.cancelAndJoin()
        recordingJob = null

        val pcm = tempPcmFile
        val wav = finalOutputFile
        tempPcmFile = null
        finalOutputFile = null

        if (pcm == null || !pcm.exists() || pcm.length() == 0L || wav == null) {
            pcm?.delete()
            state = RecordingState.IDLE
            return@withContext null
        }

        try {
            writeWavFile(pcm, wav, effectiveConfig.sampleRate, effectiveConfig.channelCount, 16)
            pcm.delete()

            state = RecordingState.IDLE
            if (wav.exists() && wav.length() > 44) {
                wav
            } else {
                wav.delete()
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write WAV header", e)
            pcm.delete()
            wav.delete()
            state = RecordingState.IDLE
            null
        }
    }

    fun cancelRecording() {
        isRecording.set(false)
        isPaused.set(false)
        try {
            audioRecord?.stop()
        } catch (ignored: Exception) {}
        try {
            audioRecord?.release()
        } catch (ignored: Exception) {}
        audioRecord = null
        recordingJob?.cancel()
        recordingJob = null
        tempPcmFile?.delete()
        finalOutputFile?.delete()
        tempPcmFile = null
        finalOutputFile = null
        state = RecordingState.IDLE
    }

    private fun reset() {
        try {
            audioRecord?.release()
        } catch (ignored: Exception) {}
        audioRecord = null
        recordingJob = null
        isRecording.set(false)
        isPaused.set(false)
        state = RecordingState.IDLE
    }

    private fun writeWavFile(pcmFile: File, wavFile: File, sampleRate: Int, channels: Int, bitDepth: Int) {
        val pcmSize = pcmFile.length()
        val header = buildWavHeader(pcmSize, sampleRate, channels, bitDepth)

        FileOutputStream(wavFile).use { fos ->
            fos.write(header)
            pcmFile.inputStream().use { fis ->
                val buf = ByteArray(64 * 1024)
                var read: Int
                while (fis.read(buf).also { read = it } != -1) {
                    fos.write(buf, 0, read)
                }
            }
            fos.flush()
        }
    }

    companion object {
        fun buildWavHeader(pcmSize: Long, sampleRate: Int, channels: Int, bitDepth: Int = 16): ByteArray {
            val totalDataLen = pcmSize + 36
            val byteRate = sampleRate * channels * (bitDepth / 8)

            val header = ByteArray(44)
            header[0] = 'R'.code.toByte()
            header[1] = 'I'.code.toByte()
            header[2] = 'F'.code.toByte()
            header[3] = 'F'.code.toByte()
            header[4] = (totalDataLen and 0xffL).toByte()
            header[5] = ((totalDataLen shr 8) and 0xffL).toByte()
            header[6] = ((totalDataLen shr 16) and 0xffL).toByte()
            header[7] = ((totalDataLen shr 24) and 0xffL).toByte()
            header[8] = 'W'.code.toByte()
            header[9] = 'A'.code.toByte()
            header[10] = 'V'.code.toByte()
            header[11] = 'E'.code.toByte()
            header[12] = 'f'.code.toByte()
            header[13] = 'm'.code.toByte()
            header[14] = 't'.code.toByte()
            header[15] = ' '.code.toByte()
            header[16] = 16
            header[17] = 0
            header[18] = 0
            header[19] = 0
            header[20] = 1
            header[21] = 0
            header[22] = channels.toByte()
            header[23] = 0
            header[24] = (sampleRate and 0xff).toByte()
            header[25] = ((sampleRate shr 8) and 0xff).toByte()
            header[26] = ((sampleRate shr 16) and 0xff).toByte()
            header[27] = ((sampleRate shr 24) and 0xff).toByte()
            header[28] = (byteRate and 0xff).toByte()
            header[29] = ((byteRate shr 8) and 0xff).toByte()
            header[30] = ((byteRate shr 16) and 0xff).toByte()
            header[31] = ((byteRate shr 24) and 0xff).toByte()
            header[32] = (channels * (bitDepth / 8)).toByte()
            header[33] = 0
            header[34] = bitDepth.toByte()
            header[35] = 0
            header[36] = 'd'.code.toByte()
            header[37] = 'a'.code.toByte()
            header[38] = 't'.code.toByte()
            header[39] = 'a'.code.toByte()
            header[40] = (pcmSize and 0xffL).toByte()
            header[41] = ((pcmSize shr 8) and 0xffL).toByte()
            header[42] = ((pcmSize shr 16) and 0xffL).toByte()
            header[43] = ((pcmSize shr 24) and 0xffL).toByte()
            return header
        }
    }
}
