package com.alaminitbd.onecreatorsoft.screenrecord

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.alaminitbd.onecreatorsoft.MainActivity
import com.alaminitbd.onecreatorsoft.R
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class ScreenRecorderService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var projectionCallback: MediaProjection.Callback? = null

    private var muxerEngine: MediaCodecScreenMuxerEngine? = null
    private var currentAudioMode: ScreenRecordAudioMode = ScreenRecordAudioMode.VIDEO_ONLY
    private var currentInternalGainPercent: Int = 100
    private var currentMicGainPercent: Int = 100

    private var currentOutputFile: File? = null
    private var currentProjectId: String? = null
    private var currentSessionId: String? = null
    private var currentWidth: Int = 1080
    private var currentHeight: Int = 1920
    private var currentFps: Int = 30
    private var currentBitrateBps: Int = 10_000_000
    private var currentHadMic: Boolean = false

    private val timerTracker = RecordingTimerTracker()

    private var isRecordingActive: Boolean = false
    private var isPaused: Boolean = false
    private var isStopping: Boolean = false
    private var lastNotifiedSecond: Long = -1L

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val incomingSessionId = intent?.getStringExtra(EXTRA_SESSION_ID)
        val activeSession = currentSessionId
        if ((action == ACTION_PAUSE || action == ACTION_RESUME || action == ACTION_STOP) &&
            !incomingSessionId.isNullOrBlank() &&
            !activeSession.isNullOrBlank() &&
            incomingSessionId != activeSession
        ) {
            Log.w(TAG, "Ignoring stale notification action $action for expired session $incomingSessionId")
            return START_NOT_STICKY
        }

        when (action) {
            ACTION_STOP -> stopCaptureSession(triggeredByProjectionStop = false)
            ACTION_PAUSE -> pauseCaptureSession()
            ACTION_RESUME -> resumeCaptureSession()
            ACTION_UPDATE_GAINS -> {
                val intGain = intent.getIntExtra(EXTRA_INTERNAL_GAIN, currentInternalGainPercent).coerceIn(0, 100)
                val micGain = intent.getIntExtra(EXTRA_MIC_GAIN, currentMicGainPercent).coerceIn(0, 100)
                currentInternalGainPercent = intGain
                currentMicGainPercent = micGain
                muxerEngine?.updateGains(intGain, micGain)
            }
            ACTION_START -> handleStartCommand(intent)
            else -> {
                if (!isRecordingActive && !isPaused) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStartCommand(intent: Intent) {
        if (isRecordingActive || isPaused) {
            Log.w(TAG, "Duplicate screen recording start ignored while active session exists")
            return
        }

        val projectId = intent.getStringExtra(EXTRA_PROJECT_ID)
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val projectionData = IntentCompat.getParcelableExtra(intent, EXTRA_DATA, Intent::class.java)
        val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
            ?: ScreenRecorderStateHolder.activeSessionId.value
            ?: UUID.randomUUID().toString()

        val audioModeName = intent.getStringExtra(EXTRA_AUDIO_MODE) ?: ScreenRecordAudioMode.VIDEO_ONLY.name
        val requestedAudioMode = ScreenRecordAudioMode.fromName(audioModeName)

        // Resolve settings (new fine-grained extras take priority, falling back to legacy EXTRA_QUALITY)
        val hasGranularResolution = intent.hasExtra(EXTRA_RESOLUTION)
        val legacyQualityId = intent.getStringExtra(EXTRA_QUALITY) ?: ScreenRecordQuality.FHD_1080P.id
        val legacyQuality = ScreenRecordQuality.entries.firstOrNull { it.id == legacyQualityId }
            ?: ScreenRecordQuality.FHD_1080P

        val requestedSettings = if (hasGranularResolution) {
            ScreenRecordSettings(
                resolution = ScreenRecordResolution.fromId(intent.getStringExtra(EXTRA_RESOLUTION)),
                fps = ScreenRecordFps.fromId(intent.getStringExtra(EXTRA_FPS)),
                bitrate = ScreenRecordBitrate.fromId(intent.getStringExtra(EXTRA_BITRATE)),
                audioMode = requestedAudioMode,
                orientation = ScreenRecordOrientation.fromId(intent.getStringExtra(EXTRA_ORIENTATION))
            )
        } else {
            ScreenRecordSettings.fromQualityPreset(
                quality = legacyQuality,
                audioMode = requestedAudioMode
            )
        }

        val requestedInternalGain = intent.getIntExtra(EXTRA_INTERNAL_GAIN, 100).coerceIn(0, 100)
        val requestedMicGain = intent.getIntExtra(EXTRA_MIC_GAIN, 100).coerceIn(0, 100)

        val rawWidth = intent.getIntExtra(EXTRA_WIDTH, 1080)
        val rawHeight = intent.getIntExtra(EXTRA_HEIGHT, 1920)
        val densityDpi = intent.getIntExtra(EXTRA_DENSITY_DPI, 320).coerceAtLeast(120)

        if (projectId.isNullOrBlank() || resultCode != Activity.RESULT_OK || projectionData == null) {
            ScreenRecorderStateHolder.markError("Screen capture consent was missing or denied.")
            stopSelf()
            return
        }

        val availableBytes = ProjectStorageManager.getAvailableStorageBytes(this)
        if (!ScreenRecorderDimensionHelper.hasSufficientStorage(availableBytes)) {
            ScreenRecorderStateHolder.markError("Insufficient storage space (<50MB) for screen recording.")
            stopSelf()
            return
        }

        val hasRecordAudioPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val capabilities = ScreenRecorderCapabilityHelper.probeDeviceAvcCapabilities(rawWidth, rawHeight)

        // Truthfully validate API, permission, and AAC availability for internal audio modes
        if (requestedAudioMode.usesCustomMuxerPipeline) {
            val availability = ScreenRecorderCapabilityHelper.evaluateAudioModeAvailability(
                mode = requestedAudioMode,
                sdkInt = Build.VERSION.SDK_INT,
                hasRecordAudioPermission = hasRecordAudioPerm,
                hasAacEncoder = capabilities.hasAacEncoder
            )
            if (!availability.isSupportedOnDevice || !availability.hasAacEncoder || !availability.hasRequiredPermission) {
                val msg = when {
                    !availability.isSupportedOnDevice -> "Internal audio capture requires Android 10 (API 29) or higher."
                    !availability.hasAacEncoder -> "AAC audio encoder unavailable on this device."
                    else -> "Microphone/Audio recording permission is required for internal audio capture."
                }
                ScreenRecorderStateHolder.markError(msg)
                stopSelf()
                return
            }
        }

        val effectiveAudioMode = if (requestedAudioMode == ScreenRecordAudioMode.MICROPHONE && !hasRecordAudioPerm) {
            ScreenRecordAudioMode.VIDEO_ONLY
        } else {
            requestedAudioMode
        }
        val useMicFgs = effectiveAudioMode.usesMicrophoneInput && hasRecordAudioPerm

        val fgsType = resolveForegroundServiceType(
            sdkInt = Build.VERSION.SDK_INT,
            wantsMicrophone = useMicFgs,
            hasRecordAudioPermission = hasRecordAudioPerm
        )

        val resolvedConfig = ScreenRecorderCapabilityHelper.resolveAndValidate(
            settings = requestedSettings.copy(audioMode = effectiveAudioMode),
            displayWidth = rawWidth,
            displayHeight = rawHeight,
            capabilities = capabilities
        )

        ensureNotificationChannel()
        currentSessionId = sessionId
        val initialNotification = buildRecordingNotification(
            isPaused = false,
            elapsedMs = 0L,
            sessionId = sessionId
        )

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, initialNotification, fgsType)
        } catch (se: SecurityException) {
            Log.e(TAG, "Failed to enter foreground service for screen projection", se)
            ScreenRecorderStateHolder.markError("Permission missing to start screen recording foreground service.")
            currentSessionId = null
            stopSelf()
            return
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected startForeground failure", e)
            ScreenRecorderStateHolder.markError(e.localizedMessage ?: "Failed to start screen recording service.")
            currentSessionId = null
            stopSelf()
            return
        }

        val outputDir = ProjectStorageManager.getProjectFolderDir(
            this,
            projectId,
            ProjectStorageManager.FOLDER_RECORDED_MEDIA
        )
        val outFile = File(outputDir, "screen_${System.currentTimeMillis()}.mp4")

        currentProjectId = projectId
        currentOutputFile = outFile
        currentWidth = resolvedConfig.width
        currentHeight = resolvedConfig.height
        currentFps = resolvedConfig.fps
        currentBitrateBps = resolvedConfig.bitrateBps
        currentAudioMode = effectiveAudioMode
        currentInternalGainPercent = requestedInternalGain
        currentMicGainPercent = requestedMicGain
        currentHadMic = useMicFgs

        try {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                ?: throw IllegalStateException("MediaProjectionManager unavailable on device")

            val projection = projectionManager.getMediaProjection(resultCode, projectionData)
                ?: throw IllegalStateException("MediaProjection token could not be obtained")
            mediaProjection = projection

            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    Log.i(TAG, "System stopped MediaProjection session")
                    stopCaptureSession(triggeredByProjectionStop = true)
                }
            }
            projectionCallback = callback
            projection.registerCallback(callback, Handler(Looper.getMainLooper()))

            if (effectiveAudioMode.usesCustomMuxerPipeline) {
                // Batch 2 Custom Pipeline: AudioPlaybackCaptureEngine + AudioPlaybackCaptureMixer + MediaCodecScreenMuxerEngine
                val engine = MediaCodecScreenMuxerEngine(this, capabilities)
                muxerEngine = engine
                val startRes = engine.start(
                    mediaProjection = projection,
                    config = MuxerEngineConfig(
                        outputFile = outFile,
                        width = resolvedConfig.width,
                        height = resolvedConfig.height,
                        densityDpi = densityDpi,
                        fps = resolvedConfig.fps,
                        videoBitrateBps = resolvedConfig.bitrateBps,
                        audioMode = effectiveAudioMode,
                        internalGainPercent = requestedInternalGain,
                        micGainPercent = requestedMicGain
                    ),
                    onTelemetry = { snapshot ->
                        ScreenRecorderStateHolder.updateAudioTelemetry(snapshot)
                    },
                    onRuntimeNotice = { notice ->
                        ScreenRecorderStateHolder.updateRuntimeAudioNotice(notice)
                    },
                    onAsyncFatalError = { reason ->
                        serviceScope.launch {
                            ScreenRecorderStateHolder.updateRuntimeAudioNotice(reason)
                            stopCaptureSession(triggeredByProjectionStop = false)
                        }
                    }
                )
                if (startRes is MuxerStartResult.Failure) {
                    throw IllegalStateException(startRes.message)
                }
            } else {
                // Preserved Batch 1 Pipeline: Standard MediaRecorder for VIDEO_ONLY & MICROPHONE
                val recorder = createConfiguredMediaRecorder(
                    outputFile = outFile,
                    width = resolvedConfig.width,
                    height = resolvedConfig.height,
                    fps = resolvedConfig.fps,
                    bitrateBps = resolvedConfig.bitrateBps,
                    useMic = useMicFgs
                )
                mediaRecorder = recorder
                recorder.prepare()

                virtualDisplay = projection.createVirtualDisplay(
                    "ARCreatorScreenCapture",
                    resolvedConfig.width,
                    resolvedConfig.height,
                    densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    recorder.surface,
                    null,
                    null
                )

                recorder.start()
            }

            timerTracker.start()
            isRecordingActive = true
            isPaused = false
            isStopping = false
            lastNotifiedSecond = 0L

            ScreenRecorderStateHolder.markRecording(configSummary = resolvedConfig.summaryLabel)
            startTimerLoop()
            pushNotificationUpdate(isPaused = false, elapsedMs = 0L)
        } catch (e: Exception) {
            Log.e(TAG, "Screen recording initialization failed", e)
            cleanupResources(stopProjection = true)
            if (outFile.exists()) {
                outFile.delete()
            }
            currentSessionId = null
            ScreenRecorderStateHolder.markError(e.localizedMessage ?: "Failed to initialize screen recorder.")
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun pauseCaptureSession() {
        if (!isRecordingActive || isPaused || isStopping) {
            Log.d(TAG, "Ignoring pause request in current state (active=$isRecordingActive, paused=$isPaused, stopping=$isStopping)")
            return
        }

        val engine = muxerEngine
        if (engine != null) {
            val frozenByEngine = engine.pause() ?: return
            val frozenElapsed = timerTracker.pause() ?: frozenByEngine
            isPaused = true
            timerJob?.cancel()
            timerJob = null
            ScreenRecorderStateHolder.markPaused(frozenElapsed)
            pushNotificationUpdate(isPaused = true, elapsedMs = frozenElapsed)
            return
        }

        val recorder = mediaRecorder ?: return
        try {
            // Actual MediaRecorder pause (API 24+, minSdk is 24)
            recorder.pause()
        } catch (ise: IllegalStateException) {
            Log.e(TAG, "MediaRecorder.pause failed with IllegalStateException", ise)
            return
        } catch (re: RuntimeException) {
            Log.e(TAG, "MediaRecorder.pause failed", re)
            return
        }

        val frozenElapsed = timerTracker.pause() ?: timerTracker.currentElapsedMs()
        isPaused = true
        timerJob?.cancel()
        timerJob = null
        ScreenRecorderStateHolder.markPaused(frozenElapsed)
        pushNotificationUpdate(isPaused = true, elapsedMs = frozenElapsed)
    }

    private fun resumeCaptureSession() {
        if (!isRecordingActive || !isPaused || isStopping) {
            Log.d(TAG, "Ignoring resume request in current state (active=$isRecordingActive, paused=$isPaused, stopping=$isStopping)")
            return
        }

        val engine = muxerEngine
        if (engine != null) {
            if (!engine.resume()) return
            if (timerTracker.resume()) {
                isPaused = false
                ScreenRecorderStateHolder.markResumed()
                val currentElapsed = timerTracker.currentElapsedMs()
                lastNotifiedSecond = currentElapsed / 1000L
                startTimerLoop()
                pushNotificationUpdate(isPaused = false, elapsedMs = currentElapsed)
            }
            return
        }

        val recorder = mediaRecorder ?: return
        try {
            // Actual MediaRecorder resume (API 24+, minSdk is 24)
            recorder.resume()
        } catch (ise: IllegalStateException) {
            Log.e(TAG, "MediaRecorder.resume failed with IllegalStateException", ise)
            return
        } catch (re: RuntimeException) {
            Log.e(TAG, "MediaRecorder.resume failed", re)
            return
        }

        if (timerTracker.resume()) {
            isPaused = false
            ScreenRecorderStateHolder.markResumed()
            val currentElapsed = timerTracker.currentElapsedMs()
            lastNotifiedSecond = currentElapsed / 1000L
            startTimerLoop()
            pushNotificationUpdate(isPaused = false, elapsedMs = currentElapsed)
        }
    }

    @Suppress("DEPRECATION")
    private fun createConfiguredMediaRecorder(
        outputFile: File,
        width: Int,
        height: Int,
        fps: Int,
        bitrateBps: Int,
        useMic: Boolean
    ): MediaRecorder {
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            MediaRecorder()
        }

        if (useMic) {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        }
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setOutputFile(outputFile.absolutePath)
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
        recorder.setVideoEncodingBitRate(bitrateBps)
        recorder.setVideoFrameRate(fps)
        recorder.setVideoSize(width, height)
        if (useMic) {
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(128_000)
            recorder.setAudioSamplingRate(44_100)
        }
        return recorder
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive && isRecordingActive && !isPaused) {
                val elapsed = timerTracker.currentElapsedMs()
                ScreenRecorderStateHolder.updateElapsed(elapsed)
                val sec = elapsed / 1000L
                if (sec != lastNotifiedSecond) {
                    lastNotifiedSecond = sec
                    pushNotificationUpdate(isPaused = false, elapsedMs = elapsed)
                }
                delay(250L)
            }
        }
    }

    private fun stopCaptureSession(triggeredByProjectionStop: Boolean) {
        if (isStopping) return
        if (!isRecordingActive && !isPaused && mediaProjection == null && mediaRecorder == null && muxerEngine == null) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val elapsedFallback = timerTracker.currentElapsedMs().coerceAtLeast(0L)
        isStopping = true
        isRecordingActive = false
        isPaused = false
        timerJob?.cancel()
        timerJob = null
        ScreenRecorderStateHolder.markFinalizing()

        val activeMuxerEngine = muxerEngine
        if (activeMuxerEngine != null) {
            val projId = currentProjectId
            val modeUsed = currentAudioMode
            serviceScope.launch {
                val summary = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    activeMuxerEngine.stopAndFinalize()
                }
                muxerEngine = null
                cleanupProjectionOnly(stopProjection = !triggeredByProjectionStop)
                timerTracker.reset()

                if (summary.success && projId != null && summary.file.exists() && summary.file.length() > 0L) {
                    val (actualDurationMs, actualW, actualH) = readMediaDimensions(
                        file = summary.file,
                        fallbackWidth = summary.width,
                        fallbackHeight = summary.height
                    )
                    val noAudioCaptured = !summary.hadInternalAudioSignal && !summary.hadMicAudioSignal
                    if (noAudioCaptured) {
                        ScreenRecorderStateHolder.updateRuntimeAudioNotice(
                            "No audio captured — source app may disallow playback capture (DRM / ALLOW_CAPTURE_BY_NONE) or playback was silent."
                        )
                    }
                    ScreenRecorderStateHolder.markCompleted(
                        CompletedScreenRecording(
                            file = summary.file,
                            projectId = projId,
                            durationMs = if (actualDurationMs > 0L) actualDurationMs else maxOf(summary.durationMs, elapsedFallback),
                            width = actualW,
                            height = actualH,
                            fileSizeBytes = summary.file.length(),
                            hadMicrophoneAudio = summary.hadMicAudioSignal,
                            fps = currentFps,
                            bitrateBps = currentBitrateBps,
                            hadInternalAudio = summary.hadInternalAudioSignal,
                            audioModeUsed = modeUsed,
                            noAudioCapturedWarning = noAudioCaptured
                        )
                    )
                } else {
                    if (summary.file.exists()) summary.file.delete()
                    ScreenRecorderStateHolder.markError(
                        summary.failureReason ?: "Screen recording stopped before valid audio/video frames were saved."
                    )
                }

                currentOutputFile = null
                currentProjectId = null
                currentSessionId = null
                ServiceCompat.stopForeground(this@ScreenRecorderService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            return
        }

        var recorderStoppedCleanly = false

        try {
            mediaRecorder?.let { rec ->
                try {
                    rec.stop()
                    recorderStoppedCleanly = true
                } catch (re: RuntimeException) {
                    Log.w(TAG, "MediaRecorder.stop failed (short or incomplete capture)", re)
                }
            }
        } finally {
            cleanupResources(stopProjection = !triggeredByProjectionStop)
            timerTracker.reset()
        }

        val outFile = currentOutputFile
        val projId = currentProjectId

        if (recorderStoppedCleanly && outFile != null && projId != null && outFile.exists() && outFile.length() > 0L) {
            val (actualDurationMs, actualW, actualH) = readMediaDimensions(
                file = outFile,
                fallbackWidth = currentWidth,
                fallbackHeight = currentHeight
            )
            ScreenRecorderStateHolder.markCompleted(
                CompletedScreenRecording(
                    file = outFile,
                    projectId = projId,
                    durationMs = if (actualDurationMs > 0L) actualDurationMs else elapsedFallback,
                    width = actualW,
                    height = actualH,
                    fileSizeBytes = outFile.length(),
                    hadMicrophoneAudio = currentHadMic,
                    fps = currentFps,
                    bitrateBps = currentBitrateBps,
                    hadInternalAudio = false,
                    audioModeUsed = if (currentHadMic) ScreenRecordAudioMode.MICROPHONE else ScreenRecordAudioMode.VIDEO_ONLY,
                    noAudioCapturedWarning = false
                )
            )
        } else {
            if (outFile != null && outFile.exists()) {
                outFile.delete()
            }
            ScreenRecorderStateHolder.markError("Screen recording stopped before valid video frames were saved.")
        }

        currentOutputFile = null
        currentProjectId = null
        currentSessionId = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupProjectionOnly(stopProjection: Boolean) {
        val callback = projectionCallback
        val projection = mediaProjection
        if (projection != null) {
            if (callback != null) {
                runCatching { projection.unregisterCallback(callback) }
            }
            if (stopProjection) {
                runCatching { projection.stop() }
            }
        }
        projectionCallback = null
        mediaProjection = null
    }

    private fun cleanupResources(stopProjection: Boolean) {
        try {
            muxerEngine?.releaseAll()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing muxerEngine", e)
        } finally {
            muxerEngine = null
        }

        try {
            virtualDisplay?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing VirtualDisplay", e)
        } finally {
            virtualDisplay = null
        }

        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing MediaRecorder", e)
        } finally {
            mediaRecorder = null
        }

        cleanupProjectionOnly(stopProjection)
    }

    private fun readMediaDimensions(
        file: File,
        fallbackWidth: Int,
        fallbackHeight: Int
    ): Triple<Long, Int, Int> {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: fallbackWidth
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: fallbackHeight
            Triple(dur, w, h)
        } catch (e: Exception) {
            Triple(0L, fallbackWidth, fallbackHeight)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "Screen Recorder",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Active screen capture notification"
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun pushNotificationUpdate(isPaused: Boolean, elapsedMs: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        try {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val notification = buildRecordingNotification(
                isPaused = isPaused,
                elapsedMs = elapsedMs,
                sessionId = currentSessionId
            )
            manager.notify(NOTIFICATION_ID, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "Notification update skipped due to permission restriction", se)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update notification", e)
        }
    }

    @VisibleForTesting
    internal fun buildRecordingNotification(
        isPaused: Boolean,
        elapsedMs: Long,
        sessionId: String? = currentSessionId
    ): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val totalSeconds = (elapsedMs / 1000L).coerceAtLeast(0L)
        val formattedTime = "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
        val statusText = if (isPaused) {
            "Recording paused • $formattedTime"
        } else {
            "Recording screen • $formattedTime"
        }

        val toggleIntent = if (isPaused) {
            createResumeIntent(this, sessionId)
        } else {
            createPauseIntent(this, sessionId)
        }
        val toggleRequestCode = if (isPaused) REQUEST_RESUME else REQUEST_PAUSE
        val togglePendingIntent = PendingIntent.getService(
            this,
            toggleRequestCode,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = createStopIntent(this, sessionId)
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQUEST_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ar_creator_studio)
            .setContentTitle("AR Creator Studio")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPendingIntent)
            .addAction(
                if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (isPaused) "Resume" else "Pause",
                togglePendingIntent
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                stopPendingIntent
            )
            .build()
    }

    override fun onDestroy() {
        timerJob?.cancel()
        serviceScope.cancel()
        cleanupResources(stopProjection = true)
        timerTracker.reset()
        isRecordingActive = false
        isPaused = false
        currentSessionId = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ScreenRecorderService"

        const val ACTION_START = "com.alaminitbd.onecreatorsoft.action.SCREEN_REC_START"
        const val ACTION_PAUSE = "com.alaminitbd.onecreatorsoft.action.SCREEN_REC_PAUSE"
        const val ACTION_RESUME = "com.alaminitbd.onecreatorsoft.action.SCREEN_REC_RESUME"
        const val ACTION_STOP = "com.alaminitbd.onecreatorsoft.action.SCREEN_REC_STOP"
        const val ACTION_UPDATE_GAINS = "com.alaminitbd.onecreatorsoft.action.SCREEN_REC_UPDATE_GAINS"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA = "extra_data"
        const val EXTRA_PROJECT_ID = "extra_project_id"
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_QUALITY = "extra_quality"
        const val EXTRA_RESOLUTION = "extra_resolution"
        const val EXTRA_FPS = "extra_fps"
        const val EXTRA_BITRATE = "extra_bitrate"
        const val EXTRA_ORIENTATION = "extra_orientation"
        const val EXTRA_AUDIO_MODE = "extra_audio_mode"
        const val EXTRA_INTERNAL_GAIN = "extra_internal_gain"
        const val EXTRA_MIC_GAIN = "extra_mic_gain"
        const val EXTRA_WIDTH = "extra_width"
        const val EXTRA_HEIGHT = "extra_height"
        const val EXTRA_DENSITY_DPI = "extra_density_dpi"

        const val NOTIFICATION_CHANNEL_ID = "ar_screen_recorder_channel"
        const val NOTIFICATION_ID = 4102

        private const val REQUEST_OPEN_APP = 101
        private const val REQUEST_STOP = 102
        private const val REQUEST_PAUSE = 103
        private const val REQUEST_RESUME = 104

        fun resolveForegroundServiceType(
            sdkInt: Int,
            wantsMicrophone: Boolean,
            hasRecordAudioPermission: Boolean
        ): Int {
            if (sdkInt < Build.VERSION_CODES.Q) return 0
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (sdkInt >= Build.VERSION_CODES.R && wantsMicrophone && hasRecordAudioPermission) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            return type
        }

        fun createStartIntent(
            context: Context,
            resultCode: Int,
            projectionData: Intent,
            projectId: String,
            quality: ScreenRecordQuality,
            audioMode: ScreenRecordAudioMode,
            width: Int,
            height: Int,
            densityDpi: Int,
            settings: ScreenRecordSettings? = null,
            sessionId: String? = ScreenRecorderStateHolder.activeSessionId.value
        ): Intent {
            val resolvedSettings = settings ?: ScreenRecordSettings.fromQualityPreset(
                quality = quality,
                audioMode = audioMode
            )
            return Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA, projectionData)
                putExtra(EXTRA_PROJECT_ID, projectId)
                putExtra(EXTRA_QUALITY, quality.id)
                putExtra(EXTRA_RESOLUTION, resolvedSettings.resolution.id)
                putExtra(EXTRA_FPS, resolvedSettings.fps.id)
                putExtra(EXTRA_BITRATE, resolvedSettings.bitrate.id)
                putExtra(EXTRA_ORIENTATION, resolvedSettings.orientation.id)
                putExtra(EXTRA_AUDIO_MODE, resolvedSettings.audioMode.name)
                putExtra(EXTRA_INTERNAL_GAIN, resolvedSettings.sanitizedInternalGainPercent)
                putExtra(EXTRA_MIC_GAIN, resolvedSettings.sanitizedMicGainPercent)
                putExtra(EXTRA_WIDTH, width)
                putExtra(EXTRA_HEIGHT, height)
                putExtra(EXTRA_DENSITY_DPI, densityDpi)
                if (!sessionId.isNullOrBlank()) {
                    putExtra(EXTRA_SESSION_ID, sessionId)
                }
            }
        }

        fun createUpdateGainsIntent(
            context: Context,
            internalGainPercent: Int,
            micGainPercent: Int,
            sessionId: String? = ScreenRecorderStateHolder.activeSessionId.value
        ): Intent {
            return Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_UPDATE_GAINS
                putExtra(EXTRA_INTERNAL_GAIN, internalGainPercent.coerceIn(0, 100))
                putExtra(EXTRA_MIC_GAIN, micGainPercent.coerceIn(0, 100))
                if (!sessionId.isNullOrBlank()) {
                    putExtra(EXTRA_SESSION_ID, sessionId)
                }
            }
        }

        fun createPauseIntent(
            context: Context,
            sessionId: String? = ScreenRecorderStateHolder.activeSessionId.value
        ): Intent {
            return Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_PAUSE
                if (!sessionId.isNullOrBlank()) {
                    putExtra(EXTRA_SESSION_ID, sessionId)
                }
            }
        }

        fun createResumeIntent(
            context: Context,
            sessionId: String? = ScreenRecorderStateHolder.activeSessionId.value
        ): Intent {
            return Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_RESUME
                if (!sessionId.isNullOrBlank()) {
                    putExtra(EXTRA_SESSION_ID, sessionId)
                }
            }
        }

        fun createStopIntent(
            context: Context,
            sessionId: String? = ScreenRecorderStateHolder.activeSessionId.value
        ): Intent {
            return Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_STOP
                if (!sessionId.isNullOrBlank()) {
                    putExtra(EXTRA_SESSION_ID, sessionId)
                }
            }
        }
    }
}
