package com.alaminitbd.onecreatorsoft.audio.hardware

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Controller for real-time microphone testing, live VU telemetry, and pre-session soundcheck recording.
 * Zero fabricated or simulated data. All telemetry is derived from actual AudioRecord PCM samples.
 */
class MicrophoneTestController(
    private val context: Context,
    private val hardwareRepository: AudioHardwareRepository = AudioHardwareRepository.getInstance(context)
) {
    private val TAG = "MicrophoneTestController"
    private val deviceManager: MicrophoneDeviceManager = hardwareRepository.deviceManager

    // Telemetry state
    private val _telemetry = MutableStateFlow(
        MicrophoneSignalTelemetry(
            activeDeviceName = deviceManager.selectedDevice.value?.name ?: "",
            activeDeviceType = deviceManager.selectedDevice.value?.type ?: MicrophoneDeviceType.BUILTIN_MIC,
            routeStatus = deviceManager.routeStatus.value
        )
    )
    val telemetry: StateFlow<MicrophoneSignalTelemetry> = _telemetry.asStateFlow()

    private val _isTesting = MutableStateFlow(false)
    val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

    // Recording test state
    private val _testRecordingDurationSeconds = MutableStateFlow(0)
    val testRecordingDurationSeconds: StateFlow<Int> = _testRecordingDurationSeconds.asStateFlow()

    private val _isRecordingTest = MutableStateFlow(false)
    val isRecordingTest: StateFlow<Boolean> = _isRecordingTest.asStateFlow()

    private val _testFile = MutableStateFlow<File?>(null)
    val testFile: StateFlow<File?> = _testFile.asStateFlow()

    private val _isPlayingTest = MutableStateFlow(false)
    val isPlayingTest: StateFlow<Boolean> = _isPlayingTest.asStateFlow()

    private val _isTestConfirmed = MutableStateFlow(false)
    val isTestConfirmed: StateFlow<Boolean> = _isTestConfirmed.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var testJob: Job? = null
    private var recordingTestJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private val isRunning = AtomicBoolean(false)
    private val monitor = MicrophoneMonitor(hardwareRepository.monitoringConfig.value)

    /**
     * Starts live microphone soundcheck monitoring.
     */
    @SuppressLint("MissingPermission")
    fun startSoundcheck(
        targetDevice: MicrophoneDeviceInfo? = deviceManager.selectedDevice.value,
        preferredChannels: Int = 1
    ) {
        if (!isRunning.compareAndSet(false, true)) return

        val resolved = AudioInputRouter.resolveRecordingFormat(
            device = targetDevice,
            preferredChannels = preferredChannels,
            prefer48kHz = true
        )
        val channelMask = if (resolved.channelCount == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val minBufferSize = try {
            AudioRecord.getMinBufferSize(resolved.sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
        } catch (e: Exception) {
            -1
        }

        if (minBufferSize <= 0) {
            isRunning.set(false)
            _telemetry.update {
                it.copy(
                    initStatus = AudioRecordInitStatus.FAILED,
                    routeStatus = InputRouteStatus.INIT_FAILED,
                    isRouteVerified = false,
                    activeDeviceName = targetDevice?.name ?: ""
                )
            }
            return
        }

        val bufferSize = (minBufferSize * 2).coerceAtLeast(4096)

        _telemetry.update {
            it.copy(
                initStatus = AudioRecordInitStatus.IDLE,
                routeStatus = InputRouteStatus.INITIALIZING,
                signalStatus = SignalHealthStatus.IDLE,
                sampleRate = resolved.sampleRate,
                channelCount = resolved.channelCount,
                audioFormat = resolved.encodingName,
                bufferSizeBytes = bufferSize,
                isRouteVerified = false,
                activeDeviceName = targetDevice?.name ?: "",
                activeDeviceType = targetDevice?.type ?: MicrophoneDeviceType.BUILTIN_MIC
            )
        }

        try {
            val rec = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                resolved.sampleRate,
                channelMask,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                isRunning.set(false)
                _telemetry.update {
                    it.copy(
                        initStatus = AudioRecordInitStatus.FAILED,
                        routeStatus = InputRouteStatus.INIT_FAILED,
                        isRouteVerified = false
                    )
                }
                return
            }

            audioRecord = rec
            val routeResult = deviceManager.applyRouting(rec, targetDevice)

            rec.startRecording()

            // Verify actual routed device immediately after startRecording()
            val postStartRoute = deviceManager.checkActualRoutedDevice(rec, targetDevice)
            val effectiveRoute = if (postStartRoute.routedDeviceId != null) postStartRoute else routeResult

            _isTesting.value = true
            monitor.reset(System.currentTimeMillis())

            _telemetry.update {
                it.copy(
                    sampleRate = resolved.sampleRate,
                    channelCount = resolved.channelCount,
                    audioFormat = resolved.encodingName,
                    bufferSizeBytes = bufferSize,
                    initStatus = AudioRecordInitStatus.INITIALIZED,
                    routeStatus = effectiveRoute.routeStatus,
                    signalStatus = SignalHealthStatus.IDLE,
                    isRouteVerified = effectiveRoute.routeStatus == InputRouteStatus.ROUTE_VERIFIED,
                    activeDeviceName = targetDevice?.name ?: effectiveRoute.routedDeviceName ?: "",
                    activeDeviceType = effectiveRoute.routedDeviceType ?: targetDevice?.type ?: MicrophoneDeviceType.BUILTIN_MIC,
                    routedDeviceName = effectiveRoute.routedDeviceName,
                    hasReceivedSignal = false,
                    disconnectWarning = null
                )
            }

            testJob = CoroutineScope(Dispatchers.IO).launch {
                val byteBuffer = ByteArray(bufferSize)
                val shortBuffer = ShortArray(bufferSize / 2)

                try {
                    while (isRunning.get() && isActive) {
                        val bytesRead = audioRecord?.read(byteBuffer, 0, byteBuffer.size) ?: -1
                        if (bytesRead > 0) {
                            val shortsCount = MicrophoneSignalCalculator.bytesToShorts(byteBuffer, bytesRead, shortBuffer)
                            val analysis = monitor.analyzeWindow(shortBuffer, shortsCount, System.currentTimeMillis())

                            _telemetry.update {
                                it.copy(
                                    rmsNormalized = analysis.rmsNormalized,
                                    rmsDb = analysis.rmsDb,
                                    peakNormalized = analysis.peakNormalized,
                                    peakDb = analysis.peakDb,
                                    isClipping = analysis.isStickyClipping,
                                    isSilent = analysis.isProlongedSilence,
                                    hasReceivedSignal = analysis.hasReceivedSignal,
                                    signalStatus = analysis.signalStatus
                                )
                            }
                        } else if (bytesRead < 0) {
                            Log.w(TAG, "AudioRecord read returned error/disconnect code: $bytesRead")
                            val lostName = targetDevice?.name ?: _telemetry.value.activeDeviceName
                            withContext(Dispatchers.Main) {
                                deviceManager.notifyDisconnectDuringCapture(lostName)
                                _telemetry.update {
                                    it.copy(
                                        routeStatus = InputRouteStatus.DISCONNECTED,
                                        signalStatus = SignalHealthStatus.DISCONNECTED,
                                        isRouteVerified = false,
                                        disconnectWarning = lostName
                                    )
                                }
                                stopSoundcheck(preserveStatus = true)
                            }
                            break
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Soundcheck monitoring error", e)
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing RECORD_AUDIO permission for soundcheck", e)
            isRunning.set(false)
            _telemetry.update {
                it.copy(
                    initStatus = AudioRecordInitStatus.FAILED,
                    routeStatus = InputRouteStatus.INIT_FAILED,
                    isRouteVerified = false
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch soundcheck", e)
            stopSoundcheck()
        }
    }

    /**
     * Stops live soundcheck monitoring and releases hardware cleanly.
     */
    fun stopSoundcheck(preserveStatus: Boolean = false) {
        isRunning.set(false)
        _isTesting.value = false

        try {
            audioRecord?.stop()
        } catch (ignored: Exception) {}
        try {
            audioRecord?.release()
        } catch (ignored: Exception) {}
        audioRecord = null

        testJob?.cancel()
        testJob = null

        _telemetry.update {
            it.copy(
                rmsNormalized = 0f,
                rmsDb = MicrophoneSignalCalculator.MIN_DB,
                peakNormalized = 0f,
                peakDb = MicrophoneSignalCalculator.MIN_DB,
                isClipping = false,
                isSilent = false,
                signalStatus = if (preserveStatus) it.signalStatus else SignalHealthStatus.IDLE
            )
        }
    }

    /**
     * Executes a pre-session 5-second test recording take for acoustic soundcheck audit.
     */
    @SuppressLint("MissingPermission")
    fun startPreSessionTestRecording(
        targetDevice: MicrophoneDeviceInfo? = deviceManager.selectedDevice.value,
        durationSeconds: Int = 5,
        onFinished: (File?) -> Unit
    ) {
        if (_isRecordingTest.value) return
        stopSoundcheck()
        stopTestPlayback()
        discardTestRecording()
        _isTestConfirmed.value = false

        _isRecordingTest.value = true
        _testRecordingDurationSeconds.value = durationSeconds

        recordingTestJob = CoroutineScope(Dispatchers.IO).launch {
            val resolved = AudioInputRouter.resolveRecordingFormat(
                device = targetDevice,
                preferredChannels = 1,
                prefer48kHz = true
            )
            val channelMask = if (resolved.channelCount == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
            val bufferSize = resolved.bufferSizeBytes

            val testDir = File(context.cacheDir, "soundcheck").apply { mkdirs() }
            val stamp = System.currentTimeMillis()
            val pcmFile = File(testDir, "test_take_$stamp.pcm")
            val wavFile = File(testDir, "test_take_$stamp.wav")

            var rec: AudioRecord? = null
            try {
                rec = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    resolved.sampleRate,
                    channelMask,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
                if (rec.state != AudioRecord.STATE_INITIALIZED) {
                    rec.release()
                    _telemetry.update {
                        it.copy(
                            initStatus = AudioRecordInitStatus.FAILED,
                            routeStatus = InputRouteStatus.INIT_FAILED,
                            isRouteVerified = false
                        )
                    }
                    withContext(Dispatchers.Main) {
                        _isRecordingTest.value = false
                        onFinished(null)
                    }
                    return@launch
                }

                val routeResult = deviceManager.applyRouting(rec, targetDevice)
                rec.startRecording()
                val postStartRoute = deviceManager.checkActualRoutedDevice(rec, targetDevice)
                val effectiveRoute = if (postStartRoute.routedDeviceId != null) postStartRoute else routeResult

                monitor.reset(System.currentTimeMillis())
                _telemetry.update {
                    it.copy(
                        sampleRate = resolved.sampleRate,
                        channelCount = resolved.channelCount,
                        bufferSizeBytes = bufferSize,
                        initStatus = AudioRecordInitStatus.INITIALIZED,
                        routeStatus = effectiveRoute.routeStatus,
                        isRouteVerified = effectiveRoute.routeStatus == InputRouteStatus.ROUTE_VERIFIED,
                        routedDeviceName = effectiveRoute.routedDeviceName,
                        activeDeviceName = targetDevice?.name ?: effectiveRoute.routedDeviceName ?: ""
                    )
                }

                val buffer = ByteArray(bufferSize)
                val shortBuffer = ShortArray(bufferSize / 2)
                val startTime = System.currentTimeMillis()
                val totalDurationMs = durationSeconds * 1000L
                var disconnected = false

                FileOutputStream(pcmFile).use { fos ->
                    while (System.currentTimeMillis() - startTime < totalDurationMs && isActive) {
                        val read = rec.read(buffer, 0, buffer.size)
                        if (read > 0) {
                            fos.write(buffer, 0, read)
                            val shorts = MicrophoneSignalCalculator.bytesToShorts(buffer, read, shortBuffer)
                            val analysis = monitor.analyzeWindow(shortBuffer, shorts, System.currentTimeMillis())
                            _telemetry.update {
                                it.copy(
                                    rmsNormalized = analysis.rmsNormalized,
                                    rmsDb = analysis.rmsDb,
                                    peakNormalized = analysis.peakNormalized,
                                    peakDb = analysis.peakDb,
                                    isClipping = analysis.isStickyClipping,
                                    isSilent = analysis.isProlongedSilence,
                                    hasReceivedSignal = analysis.hasReceivedSignal,
                                    signalStatus = analysis.signalStatus
                                )
                            }
                        } else if (read < 0) {
                            disconnected = true
                            break
                        }
                        val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000L).toInt()
                        _testRecordingDurationSeconds.value = (durationSeconds - elapsedSec).coerceAtLeast(0)
                    }
                    fos.flush()
                }

                try { rec.stop() } catch (ignored: Exception) {}
                try { rec.release() } catch (ignored: Exception) {}

                if (disconnected) {
                    val lostName = targetDevice?.name ?: _telemetry.value.activeDeviceName
                    withContext(Dispatchers.Main) {
                        deviceManager.notifyDisconnectDuringCapture(lostName)
                        _telemetry.update {
                            it.copy(
                                routeStatus = InputRouteStatus.DISCONNECTED,
                                signalStatus = SignalHealthStatus.DISCONNECTED,
                                isRouteVerified = false,
                                disconnectWarning = lostName
                            )
                        }
                    }
                }

                if (pcmFile.exists() && pcmFile.length() > 0L) {
                    writeWavHeader(pcmFile, wavFile, resolved.sampleRate, resolved.channelCount, 16)
                    pcmFile.delete()
                    _testFile.value = wavFile
                    withContext(Dispatchers.Main) {
                        _isRecordingTest.value = false
                        _testRecordingDurationSeconds.value = 0
                        onFinished(wavFile)
                    }
                } else {
                    pcmFile.delete()
                    wavFile.delete()
                    withContext(Dispatchers.Main) {
                        _isRecordingTest.value = false
                        _testRecordingDurationSeconds.value = 0
                        onFinished(null)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Test recording failed", e)
                try { rec?.release() } catch (ignored: Exception) {}
                pcmFile.delete()
                wavFile.delete()
                withContext(Dispatchers.Main) {
                    _isRecordingTest.value = false
                    _testRecordingDurationSeconds.value = 0
                    onFinished(null)
                }
            }
        }
    }

    fun playTestRecording() {
        val file = _testFile.value ?: return
        if (!file.exists() || _isPlayingTest.value) return

        try {
            stopTestPlayback()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    _isPlayingTest.value = false
                }
                prepare()
                start()
            }
            _isPlayingTest.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play test take", e)
            _isPlayingTest.value = false
        }
    }

    fun stopTestPlayback() {
        try {
            mediaPlayer?.stop()
        } catch (ignored: Exception) {}
        try {
            mediaPlayer?.release()
        } catch (ignored: Exception) {}
        mediaPlayer = null
        _isPlayingTest.value = false
    }

    fun confirmTestRecording() {
        hardwareRepository.markDeviceConfirmed(deviceManager.selectedDevice.value)
        _isTestConfirmed.value = true
        _telemetry.update { it.copy(lastTestConfirmed = true) }
        discardTestRecording()
    }

    fun cancelTestRecording() {
        recordingTestJob?.cancel()
        recordingTestJob = null
        _isRecordingTest.value = false
        _testRecordingDurationSeconds.value = 0
        _isTestConfirmed.value = false
        discardTestRecording()
    }

    fun discardTestRecording() {
        stopTestPlayback()
        _testFile.value?.let { file ->
            if (file.exists()) {
                file.delete()
            }
        }
        _testFile.value = null
    }

    fun release() {
        recordingTestJob?.cancel()
        stopSoundcheck()
        stopTestPlayback()
        discardTestRecording()
        // Note: Do NOT call deviceManager.stopMonitoring() because AudioHardwareRepository shares it app-wide.
    }

    companion object {
        fun writeWavHeader(pcmFile: File, wavFile: File, sampleRate: Int, channels: Int, bitDepth: Int) {
            val pcmSize = pcmFile.length()
            val totalDataLen = pcmSize + 36
            val byteRate = sampleRate * channels * (bitDepth / 8)

            val header = ByteArray(44)
            header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
            header[4] = (totalDataLen and 0xffL).toByte()
            header[5] = ((totalDataLen shr 8) and 0xffL).toByte()
            header[6] = ((totalDataLen shr 16) and 0xffL).toByte()
            header[7] = ((totalDataLen shr 24) and 0xffL).toByte()
            header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
            header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
            header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
            header[20] = 1; header[21] = 0 // PCM
            header[22] = channels.toByte(); header[23] = 0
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
            header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
            header[40] = (pcmSize and 0xffL).toByte()
            header[41] = ((pcmSize shr 8) and 0xffL).toByte()
            header[42] = ((pcmSize shr 16) and 0xffL).toByte()
            header[43] = ((pcmSize shr 24) and 0xffL).toByte()

            FileOutputStream(wavFile).use { fos ->
                fos.write(header)
                pcmFile.inputStream().use { fis ->
                    val buf = ByteArray(16 * 1024)
                    var read: Int
                    while (fis.read(buf).also { read = it } != -1) {
                        fos.write(buf, 0, read)
                    }
                }
            }
        }
    }
}
