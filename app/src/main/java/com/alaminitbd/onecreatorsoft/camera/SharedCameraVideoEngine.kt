package com.alaminitbd.onecreatorsoft.camera

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.StatFs
import android.os.SystemClock
import android.util.Log
import android.util.Range
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.alaminitbd.onecreatorsoft.ui.camera.CameraCapabilityResolver
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.CameraQuality
import com.alaminitbd.onecreatorsoft.ui.camera.FrameRate
import com.alaminitbd.onecreatorsoft.ui.camera.RecordedVideoResult
import com.alaminitbd.onecreatorsoft.ui.camera.RecordingState
import com.alaminitbd.onecreatorsoft.ui.camera.WhiteBalanceMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Low-level, tool-agnostic CameraX video capture engine.
 * Can be owned independently by separate studios (e.g., Camera Studio and Teleprompter Studio)
 * without sharing UI state, ViewModels, settings, or lifecycle ownership across tools.
 */
class SharedCameraVideoEngine(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    initialLensFacing: CameraLensFacing = CameraLensFacing.BACK,
    private val enableContinuousMonitors: Boolean = false
) {
    private val TAG = "SharedCameraVideoEngine"

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val storageMonitor = VideoStorageMonitor(engineScope)
    private val thermalMonitor = VideoThermalMonitor(context)

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var currentRecording: Recording? = null
    private var currentOutputFile: File? = null
    private var finalizationJob: Job? = null
    private var capabilityProbeJob: Job? = null
    private val probeGeneration = AtomicInteger(0)
    private val capabilityCache = mutableMapOf<CameraLensFacing, VideoHardwareCapabilities>()
    private val proCapabilityCache = mutableMapOf<CameraLensFacing, VideoProCapabilities>()
    private var availableHardwareFpsRanges: List<Range<Int>> = emptyList()
    private val videoProController: VideoProController? =
        if (enableContinuousMonitors) VideoProController(TAG) else null

    @Volatile
    private var lastProProbeLens: CameraLensFacing? = null

    @Volatile
    private var confirmedLensInfo: String? = null

    @Volatile
    private var confirmedFrontMirroredBound: Boolean? = null

    @Volatile
    private var requestedStabilizationType: VideoStabilizationType = VideoStabilizationType.OFF

    @Volatile
    private var observedCaptureResultVideoMode: Int? = null

    @Volatile
    private var observedCaptureResultOisMode: Int? = null

    @Volatile
    private var lastMeterUpdateElapsedMs: Long = 0L

    @Volatile
    private var activeStopReason: VideoStopReason = VideoStopReason.USER

    @Volatile
    private var latestObservedAudioState: VideoAudioCaptureState = VideoAudioCaptureState.UNKNOWN

    @Volatile
    private var hasCachedAudioPermission: Boolean = false

    private val _recordingState = MutableStateFlow(RecordingState.IDLE)
    val recordingState: StateFlow<RecordingState> = _recordingState.asStateFlow()

    private val _recordedDurationMs = MutableStateFlow(0L)
    val recordedDurationMs: StateFlow<Long> = _recordedDurationMs.asStateFlow()

    private val _currentLensFacing = MutableStateFlow(initialLensFacing)
    val currentLensFacing: StateFlow<CameraLensFacing> = _currentLensFacing.asStateFlow()

    private val _selectedQuality = MutableStateFlow(CameraQuality.FHD_1080P)
    val selectedQuality: StateFlow<CameraQuality> = _selectedQuality.asStateFlow()

    private val _supportedQualities = MutableStateFlow<List<CameraQuality>>(emptyList())
    val supportedQualities: StateFlow<List<CameraQuality>> = _supportedQualities.asStateFlow()

    private val _selectedFrameRate = MutableStateFlow(FrameRate.FPS_30)
    val selectedFrameRate: StateFlow<FrameRate> = _selectedFrameRate.asStateFlow()

    private val _supportedFrameRates = MutableStateFlow<List<FrameRate>>(listOf(FrameRate.FPS_30))
    val supportedFrameRates: StateFlow<List<FrameRate>> = _supportedFrameRates.asStateFlow()

    private val _appliedFpsRange = MutableStateFlow<Range<Int>?>(null)
    val appliedFpsRange: StateFlow<Range<Int>?> = _appliedFpsRange.asStateFlow()

    private val _rebindCount = MutableStateFlow(0)
    val rebindCount: StateFlow<Int> = _rebindCount.asStateFlow()

    private val _selectedWhiteBalance = MutableStateFlow(WhiteBalanceMode.AUTO)
    val selectedWhiteBalance: StateFlow<WhiteBalanceMode> = _selectedWhiteBalance.asStateFlow()

    private val _supportedWhiteBalanceModes = MutableStateFlow<List<WhiteBalanceMode>>(listOf(WhiteBalanceMode.AUTO))
    val supportedWhiteBalanceModes: StateFlow<List<WhiteBalanceMode>> = _supportedWhiteBalanceModes.asStateFlow()

    private val _qualityNotice = MutableStateFlow<String?>(null)
    val qualityNotice: StateFlow<String?> = _qualityNotice.asStateFlow()

    private val _isTorchOn = MutableStateFlow(false)
    val isTorchOn: StateFlow<Boolean> = _isTorchOn.asStateFlow()

    private val _hasFlashUnit = MutableStateFlow(false)
    val hasFlashUnit: StateFlow<Boolean> = _hasFlashUnit.asStateFlow()

    private val _zoomRatio = MutableStateFlow(1.0f)
    val zoomRatio: StateFlow<Float> = _zoomRatio.asStateFlow()

    private val _maxZoomRatio = MutableStateFlow(1.0f)
    val maxZoomRatio: StateFlow<Float> = _maxZoomRatio.asStateFlow()

    private val _minZoomRatio = MutableStateFlow(1.0f)
    val minZoomRatio: StateFlow<Float> = _minZoomRatio.asStateFlow()

    private val _exposureCompensationIndex = MutableStateFlow(0)
    val exposureCompensationIndex: StateFlow<Int> = _exposureCompensationIndex.asStateFlow()

    private val _exposureRange = MutableStateFlow(-2..2)
    val exposureRange: StateFlow<IntRange> = _exposureRange.asStateFlow()

    private val _isAudioEnabled = MutableStateFlow(true)
    val isAudioEnabled: StateFlow<Boolean> = _isAudioEnabled.asStateFlow()

    private val _isSessionAudioMuted = MutableStateFlow(false)
    val isSessionAudioMuted: StateFlow<Boolean> = _isSessionAudioMuted.asStateFlow()

    private val _mirrorFrontCamera = MutableStateFlow(false)
    val mirrorFrontCamera: StateFlow<Boolean> = _mirrorFrontCamera.asStateFlow()

    private val _availableStorageBytes = MutableStateFlow(0L)
    val availableStorageBytes: StateFlow<Long> = _availableStorageBytes.asStateFlow()

    private val _storageWarning = MutableStateFlow<String?>(null)
    val storageWarning: StateFlow<String?> = _storageWarning.asStateFlow()

    val storageSnapshot: StateFlow<VideoStorageSnapshot> = storageMonitor.snapshot
    val thermalState: StateFlow<VideoThermalState> = thermalMonitor.thermalState

    private val _audioMeterState = MutableStateFlow(
        VideoAudioMeterCalculator.idleState(isAudioEnabled = true, hasAudioPermission = false)
    )
    val audioMeterState: StateFlow<VideoAudioMeterState> = _audioMeterState.asStateFlow()

    private val _hardwareCapabilities = MutableStateFlow(
        VideoHardwareCapabilities(lensFacing = initialLensFacing)
    )
    val hardwareCapabilities: StateFlow<VideoHardwareCapabilities> = _hardwareCapabilities.asStateFlow()

    private val _stabilizationState = MutableStateFlow(VideoStabilizationState())
    val stabilizationState: StateFlow<VideoStabilizationState> = _stabilizationState.asStateFlow()

    private val _dynamicRangeCapabilities = MutableStateFlow(VideoDynamicRangeCapabilities())
    val dynamicRangeCapabilities: StateFlow<VideoDynamicRangeCapabilities> = _dynamicRangeCapabilities.asStateFlow()

    private val _compatibilityMatrix = MutableStateFlow(VideoCompatibilityMatrix())
    val compatibilityMatrix: StateFlow<VideoCompatibilityMatrix> = _compatibilityMatrix.asStateFlow()

    val videoProCapabilities: StateFlow<VideoProCapabilities> =
        videoProController?.capabilities ?: MutableStateFlow(VideoProCapabilities()).asStateFlow()

    val videoProState: StateFlow<VideoProControlState> =
        videoProController?.controlState ?: MutableStateFlow(VideoProControlState()).asStateFlow()

    val videoProTelemetry: StateFlow<VideoProTelemetrySnapshot> =
        videoProController?.telemetry ?: MutableStateFlow(VideoProTelemetrySnapshot()).asStateFlow()

    private data class ExtractedMediaTrackInfo(
        val durationMs: Long,
        val extractedWidth: Int?,
        val extractedHeight: Int?,
        val frameRate: Float?,
        val codecMimeType: String?
    )

    init {
        updateStorageStatus()
    }

    fun applyInitialPreferences(
        lensFacing: CameraLensFacing,
        quality: CameraQuality,
        frameRate: FrameRate,
        whiteBalance: WhiteBalanceMode,
        isAudioEnabled: Boolean,
        mirrorFrontCamera: Boolean = false,
        stabilizationType: VideoStabilizationType = VideoStabilizationType.OFF
    ) {
        if (_recordingState.value != RecordingState.IDLE) return
        _currentLensFacing.value = lensFacing
        _selectedQuality.value = quality
        _selectedFrameRate.value = frameRate
        _selectedWhiteBalance.value = whiteBalance
        _isAudioEnabled.value = isAudioEnabled
        _mirrorFrontCamera.value = mirrorFrontCamera
        requestedStabilizationType = if (enableContinuousMonitors) {
            stabilizationType
        } else {
            VideoStabilizationType.OFF
        }
        if (enableContinuousMonitors) {
            videoProController?.setWhiteBalance(
                VideoProWhiteBalanceMode.fromWhiteBalanceMode(whiteBalance)
            )
        }
        _audioMeterState.value = VideoAudioMeterCalculator.idleState(
            isAudioEnabled = isAudioEnabled,
            hasAudioPermission = hasCachedAudioPermission
        )
        updateStorageStatus()
    }

    fun applyInitialVideoProPreferences(settings: VideoProSettings) {
        if (!enableContinuousMonitors || videoProController == null) return
        val resolvedSettings = if (
            settings.controlMode == VideoControlMode.AUTO &&
            settings.whiteBalance == VideoProWhiteBalanceMode.AUTO
        ) {
            settings.copy(
                whiteBalance = VideoProWhiteBalanceMode.fromWhiteBalanceMode(_selectedWhiteBalance.value)
            )
        } else {
            settings
        }
        videoProController.applySettings(resolvedSettings)
        if (resolvedSettings.controlMode == VideoControlMode.PRO) {
            _selectedWhiteBalance.value = VideoProWhiteBalanceMode.toWhiteBalanceMode(
                resolvedSettings.whiteBalance
            )
        }
    }

    fun updateAudioPermissionState(granted: Boolean) {
        hasCachedAudioPermission = granted
        if (_recordingState.value == RecordingState.IDLE) {
            _audioMeterState.value = VideoAudioMeterCalculator.idleState(
                isAudioEnabled = _isAudioEnabled.value,
                hasAudioPermission = granted
            )
        }
    }

    fun updateStorageStatus() {
        try {
            val probeDir = context.filesDir
            val snap = storageMonitor.refreshOnce(probeDir, _selectedQuality.value)
            val available = if (snap.availableBytes >= 0L) {
                snap.availableBytes
            } else {
                val stat = StatFs(probeDir.absolutePath)
                stat.availableBlocksLong * stat.blockSizeLong
            }
            _availableStorageBytes.value = available

            _storageWarning.value = when (snap.severity) {
                VideoStorageSeverity.CRITICAL -> {
                    val mbLeft = available / (1024 * 1024)
                    "Critical storage: only ${mbLeft}MB free! Recording may stop to protect video."
                }
                VideoStorageSeverity.LOW -> {
                    val mbLeft = available / (1024 * 1024)
                    "Low storage: only ${mbLeft}MB free! Recordings may be truncated."
                }
                else -> null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read storage metrics", e)
        }
    }

    fun initializeCamera(previewView: PreviewView, onComplete: () -> Unit = {}) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                cameraProvider = cameraProviderFuture.get()
                detectCapabilitiesAndBindAsync(
                    previewView = previewView,
                    forceRefresh = false,
                    onComplete = onComplete
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize CameraProvider", e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun detectCapabilitiesAndBindAsync(
        previewView: PreviewView,
        forceRefresh: Boolean,
        onComplete: () -> Unit = {}
    ) {
        val provider = cameraProvider ?: return
        val targetLens = _currentLensFacing.value
        val selector = if (targetLens == CameraLensFacing.BACK) {
            CameraSelector.DEFAULT_BACK_CAMERA
        } else {
            CameraSelector.DEFAULT_FRONT_CAMERA
        }

        val generation = probeGeneration.incrementAndGet()
        capabilityProbeJob?.cancel()

        if (forceRefresh) {
            capabilityCache.remove(targetLens)
            proCapabilityCache.remove(targetLens)
        }

        capabilityProbeJob = engineScope.launch {
            try {
                val cached = capabilityCache[targetLens]
                val probedCaps = cached ?: withContext(Dispatchers.IO) {
                    if (!provider.hasCamera(selector)) {
                        null
                    } else {
                        val cameraInfo = provider.getCameraInfo(selector)
                        VideoHardwareCapabilityResolver.probeCameraCapabilities(
                            cameraInfo = cameraInfo,
                            lensFacing = targetLens
                        )
                    }
                }

                if (probedCaps == null) {
                    Log.w(TAG, "Selected camera facing not available on device")
                    return@launch
                }

                // Read AWB modes once with Camera2CameraInfo if needed (cached separately or read safely on IO)
                val awbModes = withContext(Dispatchers.IO) {
                    runCatching {
                        val cameraInfo = provider.getCameraInfo(selector)
                        Camera2CameraInfo.from(cameraInfo)
                            .getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
                    }.getOrNull()
                }

                val probedProCaps = if (enableContinuousMonitors) {
                    proCapabilityCache[targetLens] ?: withContext(Dispatchers.IO) {
                        runCatching {
                            val cameraInfo = provider.getCameraInfo(selector)
                            VideoProCapabilityResolver.probeCameraProCapabilities(
                                cameraInfo = cameraInfo,
                                lensFacing = targetLens,
                                activeFrameRateFps = _selectedFrameRate.value.fps
                            )
                        }.getOrNull()
                    }
                } else {
                    null
                }

                if (generation != probeGeneration.get()) return@launch

                if (probedCaps.capabilityProbeSucceeded) {
                    capabilityCache[targetLens] = probedCaps
                }
                if (probedProCaps != null && probedProCaps.probeSucceeded) {
                    proCapabilityCache[targetLens] = probedProCaps
                }

                withContext(Dispatchers.Main) {
                    if (generation != probeGeneration.get()) return@withContext
                    applyResolvedCapabilitiesOnMain(probedCaps, awbModes, probedProCaps)
                    bindCameraUseCases(previewView)
                    onComplete()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "Async capability detection failed", e)
                withContext(Dispatchers.Main) {
                    if (generation == probeGeneration.get()) {
                        bindCameraUseCases(previewView)
                        onComplete()
                    }
                }
            }
        }
    }

    private fun applyResolvedCapabilitiesOnMain(
        caps: VideoHardwareCapabilities,
        awbModes: IntArray?,
        proCaps: VideoProCapabilities? = null
    ) {
        _hardwareCapabilities.value = caps
        _dynamicRangeCapabilities.value = caps.dynamicRangeCapabilities

        val detected = caps.supportedQualities
        _supportedQualities.value = detected

        var notice: String? = null
        if (detected.isNotEmpty() && !detected.contains(_selectedQuality.value)) {
            val fallback = detected.firstOrNull { it == CameraQuality.FHD_1080P } ?: detected.first()
            if (_selectedQuality.value == CameraQuality.UHD_4K) {
                notice = "4K UHD is not supported on this camera. Selected ${fallback.label}."
            }
            _selectedQuality.value = fallback
        }

        confirmedLensInfo = buildString {
            caps.cameraId?.let { append("id=").append(it) }
            caps.focalLengthsMm.firstOrNull()?.let { focalMm ->
                if (isNotEmpty()) append(",")
                append("focal=").append(String.format(Locale.US, "%.2fmm", focalMm))
            }
        }.ifBlank { null }

        availableHardwareFpsRanges = caps.supportedFpsRanges.map { Range(it.lower, it.upper) }
        val detectedFps = CameraCapabilityResolver.detectSupportedFrameRates(availableHardwareFpsRanges)
        _supportedFrameRates.value = detectedFps

        val fpsResolution = CameraCapabilityResolver.resolveTargetFpsRange(
            desired = _selectedFrameRate.value,
            availableFpsRanges = availableHardwareFpsRanges
        )
        _selectedFrameRate.value = fpsResolution.resolvedFrameRate
        _appliedFpsRange.value = fpsResolution.appliedRange
        if (fpsResolution.didFallback && notice == null) {
            notice = fpsResolution.noticeMessage
        }

        val detectedWb = CameraCapabilityResolver.detectSupportedWhiteBalanceModes(awbModes)
        _supportedWhiteBalanceModes.value = detectedWb
        val wbResolution = CameraCapabilityResolver.resolveWhiteBalanceSelection(
            desired = _selectedWhiteBalance.value,
            supportedModes = detectedWb
        )
        _selectedWhiteBalance.value = wbResolution.resolvedMode
        if (wbResolution.didFallback && notice == null) {
            notice = wbResolution.noticeMessage
        }

        if (enableContinuousMonitors) {
            val stabState = VideoStabilizationResolver.resolveState(
                requestedType = requestedStabilizationType,
                capabilities = caps.stabilizationCapabilities,
                isVideoCaptureBound = false,
                isVideoCaptureStabilizationEnabled = null,
                observedCaptureResultVideoMode = null,
                observedCaptureResultOisMode = null
            )
            requestedStabilizationType = stabState.selectedType
            _stabilizationState.value = stabState
        } else {
            requestedStabilizationType = VideoStabilizationType.OFF
            _stabilizationState.value = VideoStabilizationResolver.resolveState(
                requestedType = VideoStabilizationType.OFF,
                capabilities = caps.stabilizationCapabilities
            )
        }

        if (enableContinuousMonitors && videoProController != null && proCaps != null) {
            val isLensChange = lastProProbeLens != null && lastProProbeLens != caps.lensFacing
            lastProProbeLens = caps.lensFacing
            val adjustedProCaps = VideoProCapabilityResolver.withActiveFrameRate(
                capabilities = proCaps,
                activeFrameRateFps = _selectedFrameRate.value.fps
            )
            videoProController.onCapabilitiesUpdated(
                newCapabilities = adjustedProCaps,
                isLensChange = isLensChange
            )
            _selectedWhiteBalance.value = VideoProWhiteBalanceMode.toWhiteBalanceMode(
                videoProController.controlState.value.effectiveSettings.whiteBalance
            )
        }

        refreshCompatibilityMatrix()
        _qualityNotice.value = notice
    }

    private fun refreshCompatibilityMatrix() {
        _compatibilityMatrix.value = VideoCaptureCompatibilityResolver.buildMatrix(
            capabilities = _hardwareCapabilities.value,
            selectedQuality = _selectedQuality.value,
            selectedFrameRate = _selectedFrameRate.value,
            selectedStabilization = if (enableContinuousMonitors) {
                _stabilizationState.value.selectedType
            } else {
                VideoStabilizationType.OFF
            }
        )
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindCameraUseCases(previewView: PreviewView) {
        val provider = cameraProvider ?: return
        val selector = if (_currentLensFacing.value == CameraLensFacing.BACK) {
            CameraSelector.DEFAULT_BACK_CAMERA
        } else {
            CameraSelector.DEFAULT_FRONT_CAMERA
        }

        val fpsResolution = CameraCapabilityResolver.resolveTargetFpsRange(
            desired = _selectedFrameRate.value,
            availableFpsRanges = availableHardwareFpsRanges
        )
        _selectedFrameRate.value = fpsResolution.resolvedFrameRate
        _appliedFpsRange.value = fpsResolution.appliedRange

        val wbResolution = CameraCapabilityResolver.resolveWhiteBalanceSelection(
            desired = _selectedWhiteBalance.value,
            supportedModes = _supportedWhiteBalanceModes.value
        )
        _selectedWhiteBalance.value = wbResolution.resolvedMode

        val wantStabilization = enableContinuousMonitors &&
            _stabilizationState.value.shouldEnableCameraXStabilization

        fun buildAndBind(
            applyFpsRange: Range<Int>?,
            applyAwbMode: WhiteBalanceMode,
            enableVideoStabilization: Boolean
        ) {
            provider.unbindAll()
            camera = null
            preview = null
            videoCapture = null
            confirmedFrontMirroredBound = null
            observedCaptureResultVideoMode = null
            observedCaptureResultOisMode = null

            val previewBuilder = Preview.Builder()
            val previewExtender = Camera2Interop.Extender(previewBuilder)
            if (applyFpsRange != null) {
                previewExtender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    applyFpsRange
                )
            }
            previewExtender.setCaptureRequestOption(
                CaptureRequest.CONTROL_AWB_MODE,
                applyAwbMode.camera2AwbMode
            )
            preview = previewBuilder.build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }

            val targetQuality = when (_selectedQuality.value) {
                CameraQuality.UHD_4K -> Quality.UHD
                CameraQuality.FHD_1080P -> Quality.FHD
                CameraQuality.HD_720P -> Quality.HD
                CameraQuality.SD_480P -> Quality.SD
            }

            val qualitySelector = QualitySelector.from(
                targetQuality,
                FallbackStrategy.higherQualityOrLowerThan(targetQuality)
            )

            val recorder = Recorder.Builder()
                .setQualitySelector(qualitySelector)
                .build()

            val shouldMirrorFront = enableContinuousMonitors &&
                _currentLensFacing.value == CameraLensFacing.FRONT &&
                _mirrorFrontCamera.value

            val appliedMirrorMode = if (shouldMirrorFront) {
                MirrorMode.MIRROR_MODE_ON_FRONT_ONLY
            } else {
                MirrorMode.MIRROR_MODE_OFF
            }

            val videoCaptureBuilder = VideoCapture.Builder(recorder)
                .setMirrorMode(appliedMirrorMode)

            if (applyFpsRange != null) {
                videoCaptureBuilder.setTargetFrameRate(applyFpsRange)
            }

            if (enableVideoStabilization) {
                videoCaptureBuilder.setVideoStabilizationEnabled(true)
            }

            if (enableContinuousMonitors) {
                Camera2Interop.Extender(videoCaptureBuilder).setSessionCaptureCallback(
                    object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(
                            session: CameraCaptureSession,
                            request: CaptureRequest,
                            result: TotalCaptureResult
                        ) {
                            val vMode = result.get(CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE)
                            val oMode = result.get(CaptureResult.LENS_OPTICAL_STABILIZATION_MODE)
                            if (vMode != observedCaptureResultVideoMode || oMode != observedCaptureResultOisMode) {
                                observedCaptureResultVideoMode = vMode
                                observedCaptureResultOisMode = oMode
                                val vcBound = videoCapture
                                val updatedStab = VideoStabilizationResolver.resolveState(
                                    requestedType = requestedStabilizationType,
                                    capabilities = _hardwareCapabilities.value.stabilizationCapabilities,
                                    isVideoCaptureBound = vcBound != null,
                                    isVideoCaptureStabilizationEnabled = vcBound?.isVideoStabilizationEnabled,
                                    observedCaptureResultVideoMode = vMode,
                                    observedCaptureResultOisMode = oMode
                                )
                                if (updatedStab != _stabilizationState.value) {
                                    _stabilizationState.value = updatedStab
                                }
                            }
                            videoProController?.onCaptureCompleted(result, SystemClock.elapsedRealtime())
                        }
                    }
                )
            }

            videoCapture = videoCaptureBuilder.build()

            camera = provider.bindToLifecycle(
                lifecycleOwner,
                selector,
                preview,
                videoCapture
            )
            confirmedFrontMirroredBound = shouldMirrorFront
        }

        try {
            try {
                buildAndBind(fpsResolution.appliedRange, wbResolution.resolvedMode, wantStabilization)
            } catch (configEx: IllegalArgumentException) {
                Log.w(TAG, "Hardware rejected FPS range ${fpsResolution.appliedRange} / stab=$wantStabilization for ${_selectedQuality.value}; falling back safely", configEx)
                try {
                    _selectedFrameRate.value = FrameRate.FPS_30
                    _appliedFpsRange.value = CameraCapabilityResolver.findBestMatchingRange(30, availableHardwareFpsRanges)
                    _qualityNotice.value = "${fpsResolution.resolvedFrameRate.label} is incompatible with ${_selectedQuality.value.label} on this device. Switched to standard frame rate."
                    buildAndBind(null, wbResolution.resolvedMode, wantStabilization)
                } catch (stabEx: IllegalArgumentException) {
                    if (wantStabilization) {
                        Log.w(TAG, "Hardware rejected stabilization with ${_selectedQuality.value}; disabling stabilization without downgrading quality", stabEx)
                        requestedStabilizationType = VideoStabilizationType.OFF
                        _qualityNotice.value = "Video stabilization could not be activated for ${_selectedQuality.value.label}. Switched stabilization off."
                        buildAndBind(null, wbResolution.resolvedMode, false)
                    } else {
                        throw stabEx
                    }
                }
            }

            _rebindCount.value += 1

            if (enableContinuousMonitors) {
                val vcStabEnabled = videoCapture?.isVideoStabilizationEnabled
                _stabilizationState.value = VideoStabilizationResolver.resolveState(
                    requestedType = requestedStabilizationType,
                    capabilities = _hardwareCapabilities.value.stabilizationCapabilities,
                    isVideoCaptureBound = videoCapture != null,
                    isVideoCaptureStabilizationEnabled = vcStabEnabled,
                    observedCaptureResultVideoMode = observedCaptureResultVideoMode,
                    observedCaptureResultOisMode = observedCaptureResultOisMode
                )
            }
            refreshCompatibilityMatrix()

            camera?.let { boundCam ->
                if (enableContinuousMonitors && videoProController != null) {
                    videoProController.bindCamera(boundCam)
                } else {
                    applyWhiteBalanceToActiveCamera(boundCam, _selectedWhiteBalance.value)
                }
                boundCam.cameraInfo.let { info ->
                    _hasFlashUnit.value = info.hasFlashUnit()
                    info.zoomState.value?.let { z ->
                        _zoomRatio.value = z.zoomRatio
                        _maxZoomRatio.value = z.maxZoomRatio
                        _minZoomRatio.value = z.minZoomRatio
                    }
                    val exp = info.exposureState
                    if (exp.isExposureCompensationSupported) {
                        val range = exp.exposureCompensationRange
                        _exposureRange.value = range.lower..range.upper
                        _exposureCompensationIndex.value = exp.exposureCompensationIndex
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Use case binding failed", e)
            camera = null
            preview = null
            videoCapture = null
            confirmedFrontMirroredBound = null
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyWhiteBalanceToActiveCamera(boundCam: Camera, mode: WhiteBalanceMode) {
        try {
            val c2Control = Camera2CameraControl.from(boundCam.cameraControl)
            val options = CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, mode.camera2AwbMode)
                .build()
            c2Control.setCaptureRequestOptions(options)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply Camera2 AWB mode ${mode.name}", e)
        }
    }

    fun flipCamera(previewView: PreviewView, onComplete: () -> Unit = {}) {
        if (_recordingState.value != RecordingState.IDLE) {
            Log.w(TAG, "Cannot flip camera while active recording or finalization in progress")
            return
        }
        val nextLens = if (_currentLensFacing.value == CameraLensFacing.BACK) {
            CameraLensFacing.FRONT
        } else {
            CameraLensFacing.BACK
        }
        _currentLensFacing.value = nextLens
        _isTorchOn.value = false
        observedCaptureResultVideoMode = null
        observedCaptureResultOisMode = null
        detectCapabilitiesAndBindAsync(
            previewView = previewView,
            forceRefresh = true,
            onComplete = onComplete
        )
    }

    fun setVideoStabilizationType(type: VideoStabilizationType, previewView: PreviewView? = null) {
        if (!enableContinuousMonitors) return
        if (_recordingState.value != RecordingState.IDLE) {
            Log.w(TAG, "Cannot change stabilization during active recording")
            return
        }
        val prevShouldEnable = _stabilizationState.value.shouldEnableCameraXStabilization
        val resolved = VideoStabilizationResolver.resolveState(
            requestedType = type,
            capabilities = _hardwareCapabilities.value.stabilizationCapabilities,
            isVideoCaptureBound = videoCapture != null,
            isVideoCaptureStabilizationEnabled = videoCapture?.isVideoStabilizationEnabled,
            observedCaptureResultVideoMode = observedCaptureResultVideoMode,
            observedCaptureResultOisMode = observedCaptureResultOisMode
        )
        requestedStabilizationType = resolved.selectedType
        _stabilizationState.value = resolved
        refreshCompatibilityMatrix()

        if (previewView != null && resolved.shouldEnableCameraXStabilization != prevShouldEnable) {
            bindCameraUseCases(previewView)
        }
    }

    fun setMirrorFrontCamera(enabled: Boolean, previewView: PreviewView? = null) {
        if (_recordingState.value != RecordingState.IDLE) {
            Log.w(TAG, "Cannot change mirror setting while recording")
            return
        }
        val changed = _mirrorFrontCamera.value != enabled
        _mirrorFrontCamera.value = enabled
        // Only rebind VideoCapture if Front lens is currently active so Rear camera avoids unnecessary rebind
        if (changed && previewView != null && _currentLensFacing.value == CameraLensFacing.FRONT) {
            bindCameraUseCases(previewView)
        }
    }

    fun toggleTorch() {
        val cam = camera ?: return
        if (!_hasFlashUnit.value) return
        val newState = !_isTorchOn.value
        cam.cameraControl.enableTorch(newState)
        _isTorchOn.value = newState
    }

    fun setZoom(ratio: Float) {
        val cam = camera ?: return
        val clamped = ratio.coerceIn(_minZoomRatio.value, _maxZoomRatio.value)
        cam.cameraControl.setZoomRatio(clamped)
        _zoomRatio.value = clamped
    }

    fun setExposureIndex(index: Int) {
        val cam = camera ?: return
        val clamped = index.coerceIn(_exposureRange.value.first, _exposureRange.value.last)
        cam.cameraControl.setExposureCompensationIndex(clamped)
        _exposureCompensationIndex.value = clamped
    }

    fun setQuality(quality: CameraQuality, previewView: PreviewView) {
        if (_recordingState.value != RecordingState.IDLE) {
            Log.w(TAG, "Cannot change quality during active recording")
            return
        }
        if (!_supportedQualities.value.contains(quality)) {
            _qualityNotice.value = "${quality.label} is unsupported on this camera hardware. Choose an available resolution."
            return
        }
        _selectedQuality.value = quality
        _qualityNotice.value = null
        refreshCompatibilityMatrix()
        updateStorageStatus()
        bindCameraUseCases(previewView)
    }

    fun setFrameRate(fps: FrameRate, previewView: PreviewView? = null) {
        if (_recordingState.value != RecordingState.IDLE) {
            Log.w(TAG, "Cannot change frame rate during active recording")
            return
        }
        if (!_supportedFrameRates.value.contains(fps)) {
            val fallback = _supportedFrameRates.value.firstOrNull { it == FrameRate.FPS_30 }
                ?: _supportedFrameRates.value.firstOrNull()
                ?: FrameRate.FPS_30
            _selectedFrameRate.value = fallback
            _qualityNotice.value = "${fps.label} is unsupported on this sensor hardware. Running at ${fallback.label}."
            if (enableContinuousMonitors) {
                videoProController?.updateActiveFrameRate(fallback.fps)
            }
            refreshCompatibilityMatrix()
            if (previewView != null) {
                bindCameraUseCases(previewView)
            }
            return
        }
        val previous = _selectedFrameRate.value
        _selectedFrameRate.value = fps
        _qualityNotice.value = null
        if (enableContinuousMonitors) {
            videoProController?.updateActiveFrameRate(fps.fps)
        }
        refreshCompatibilityMatrix()
        if (previewView != null && (previous != fps || _appliedFpsRange.value == null)) {
            bindCameraUseCases(previewView)
        }
    }

    fun setWhiteBalance(mode: WhiteBalanceMode) {
        val resolution = CameraCapabilityResolver.resolveWhiteBalanceSelection(
            desired = mode,
            supportedModes = _supportedWhiteBalanceModes.value
        )
        _selectedWhiteBalance.value = resolution.resolvedMode
        _qualityNotice.value = resolution.noticeMessage
        if (enableContinuousMonitors && videoProController != null) {
            videoProController.setWhiteBalance(
                VideoProWhiteBalanceMode.fromWhiteBalanceMode(resolution.resolvedMode)
            )
        } else {
            camera?.let { applyWhiteBalanceToActiveCamera(it, resolution.resolvedMode) }
        }
    }

    fun resetWhiteBalance() {
        setWhiteBalance(WhiteBalanceMode.AUTO)
    }

    fun setVideoControlMode(mode: VideoControlMode) {
        if (!enableContinuousMonitors) return
        videoProController?.setControlMode(mode)
    }

    fun setVideoProManualIso(iso: Int?) {
        if (!enableContinuousMonitors) return
        videoProController?.setManualIso(iso)
    }

    fun setVideoProManualShutterNs(shutterNs: Long?) {
        if (!enableContinuousMonitors) return
        videoProController?.setManualShutterNs(shutterNs)
    }

    fun setVideoProManualFocusDiopters(diopters: Float?) {
        if (!enableContinuousMonitors) return
        videoProController?.setManualFocusDiopters(diopters)
    }

    fun setVideoProWhiteBalance(mode: VideoProWhiteBalanceMode) {
        if (!enableContinuousMonitors || videoProController == null) return
        videoProController.setWhiteBalance(mode)
        _selectedWhiteBalance.value = VideoProWhiteBalanceMode.toWhiteBalanceMode(
            videoProController.controlState.value.effectiveSettings.whiteBalance
        )
    }

    fun setVideoProAeLocked(locked: Boolean) {
        if (!enableContinuousMonitors) return
        videoProController?.setAeLocked(locked)
    }

    fun setVideoProAfLocked(locked: Boolean) {
        if (!enableContinuousMonitors) return
        videoProController?.setAfLocked(locked)
    }

    fun resetVideoProToAuto() {
        if (!enableContinuousMonitors || videoProController == null) return
        videoProController.resetToAuto()
        _selectedWhiteBalance.value = WhiteBalanceMode.AUTO
    }

    fun toggleAudio() {
        if (_recordingState.value != RecordingState.IDLE) {
            return
        }
        val next = !_isAudioEnabled.value
        _isAudioEnabled.value = next
        _audioMeterState.value = VideoAudioMeterCalculator.idleState(
            isAudioEnabled = next,
            hasAudioPermission = hasCachedAudioPermission
        )
    }

    fun setAudioEnabled(enabled: Boolean) {
        if (_recordingState.value != RecordingState.IDLE) {
            return
        }
        _isAudioEnabled.value = enabled
        _audioMeterState.value = VideoAudioMeterCalculator.idleState(
            isAudioEnabled = enabled,
            hasAudioPermission = hasCachedAudioPermission
        )
    }

    fun setRecordingMuted(muted: Boolean) {
        val activeRec = currentRecording ?: return
        if (_recordingState.value != RecordingState.RECORDING && _recordingState.value != RecordingState.PAUSED) {
            return
        }
        if (!_isAudioEnabled.value || !hasCachedAudioPermission) return
        try {
            activeRec.mute(muted)
            _isSessionAudioMuted.value = muted
            val captureState = if (muted) VideoAudioCaptureState.MUTED else VideoAudioCaptureState.ACTIVE
            latestObservedAudioState = captureState
            _audioMeterState.value = VideoAudioMeterCalculator.evaluate(
                rawAmplitude = 0.0,
                captureState = captureState,
                isRecordingActive = _recordingState.value == RecordingState.RECORDING
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed toggling recording mute state", e)
        }
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        var meteringFlags = FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        if (enableContinuousMonitors && videoProController != null) {
            var computed = 0
            if (videoProController.shouldTriggerAutoFocusOnTap()) {
                computed = computed or FocusMeteringAction.FLAG_AF
            }
            if (videoProController.shouldTriggerAutoExposureOnTap()) {
                computed = computed or FocusMeteringAction.FLAG_AE
            }
            if (computed == 0) {
                return
            }
            meteringFlags = computed
        }
        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, meteringFlags)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        projectId: String,
        hasAudioPermission: Boolean,
        filePrefix: String = "rec",
        onRecordingStarted: () -> Unit = {},
        onRecordingPaused: () -> Unit = {},
        onRecordingResumed: () -> Unit = {},
        onRecordingCompleted: (RecordedVideoResult) -> Unit,
        onRecordingError: (String) -> Unit
    ) {
        hasCachedAudioPermission = hasAudioPermission
        val vc = videoCapture ?: run {
            onRecordingError("Camera video capture is not initialized")
            return
        }

        if (_recordingState.value != RecordingState.IDLE) {
            Log.w(TAG, "Recording or finalization already in progress")
            return
        }

        val targetDir = ProjectStorageManager.getProjectFolderDir(context, projectId, ProjectStorageManager.FOLDER_RECORDED_MEDIA)
        val preCheckSnap = storageMonitor.refreshOnce(targetDir, _selectedQuality.value)
        _availableStorageBytes.value = preCheckSnap.availableBytes.coerceAtLeast(0L)
        val (_, criticalBytes) = VideoStorageCalculator.resolveByteThresholds(_selectedQuality.value)
        if (preCheckSnap.availableBytes in 0 until criticalBytes) {
            val minMb = criticalBytes / (1024L * 1024L)
            onRecordingError("Insufficient storage space (<${minMb}MB). Free up storage before recording.")
            return
        }

        val safeFileName = "${filePrefix}_${System.currentTimeMillis()}.mp4"
        val outputFile = File(targetDir, safeFileName)
        currentOutputFile = outputFile

        val outputOptions = FileOutputOptions.Builder(outputFile).build()
        var pending = vc.output.prepareRecording(context, outputOptions)

        val shouldRecordAudio = _isAudioEnabled.value && hasAudioPermission
        if (shouldRecordAudio) {
            try {
                pending = pending.withAudioEnabled()
            } catch (e: SecurityException) {
                Log.w(TAG, "Audio recording permission denied at runtime", e)
            }
        }

        // Snapshot requested vs hardware capabilities vs confirmed config for truthful metadata
        val requestedQualitySnap = _selectedQuality.value.name
        val requestedFpsSnap = _selectedFrameRate.value.fps
        val requestedWbSnap = _selectedWhiteBalance.value.name
        val requestedMirrorFrontSnap = enableContinuousMonitors && _mirrorFrontCamera.value
        val requestedAudioSnap = _isAudioEnabled.value
        val hwCapsSnap = _hardwareCapabilities.value
        val stabSnap = _stabilizationState.value
        val compatSnap = _compatibilityMatrix.value
        val requestedStabSnap = if (enableContinuousMonitors) stabSnap.selectedType.name else VideoStabilizationType.OFF.name
        val configuredStabSnap = when {
            !enableContinuousMonitors -> VideoStabilizationType.OFF.name
            vc.isVideoStabilizationEnabled -> "CONFIGURED"
            stabSnap.effectiveStatus == VideoStabilizationStatus.UNSUPPORTED -> "UNSUPPORTED"
            else -> "OFF"
        }
        val confirmedStabSnap = if (enableContinuousMonitors) {
            stabSnap.metadataStabilizationSummary
        } else {
            VideoCaptureMetadata.VALUE_UNKNOWN
        }
        val confirmedStabDetailSnap = if (enableContinuousMonitors) {
            buildString {
                append("vcEnabled=").append(vc.isVideoStabilizationEnabled)
                stabSnap.observedCaptureResultVideoMode?.let { append(",crVideoMode=").append(it) }
                stabSnap.observedCaptureResultOisMode?.let { append(",crOisMode=").append(it) }
            }
        } else null
        val confirmedFpsRangeSnap = _appliedFpsRange.value?.toString()
        val confirmedFacingSnap = _currentLensFacing.value.name
        val confirmedLensSnap = confirmedLensInfo
        val confirmedMirroredSnap = confirmedFrontMirroredBound
        val captureTimestampSnap = System.currentTimeMillis()
        val sourceLabel = if (filePrefix.startsWith("prompter")) "teleprompter_video" else "camera_studio_video"

        val sessionFinalized = AtomicBoolean(false)
        activeStopReason = VideoStopReason.USER
        latestObservedAudioState = if (shouldRecordAudio) VideoAudioCaptureState.ACTIVE else VideoAudioCaptureState.DISABLED
        _isSessionAudioMuted.value = false
        storageMonitor.resetSessionMetrics()
        lastMeterUpdateElapsedMs = 0L

        _recordingState.value = RecordingState.RECORDING
        _recordedDurationMs.value = 0L
        _audioMeterState.value = VideoAudioMeterCalculator.evaluate(
            rawAmplitude = 0.0,
            captureState = latestObservedAudioState,
            isRecordingActive = true
        )

        val mainExecutor = ContextCompat.getMainExecutor(context)

        fun startActiveMonitors() {
            if (!enableContinuousMonitors) return
            storageMonitor.startMonitoring(
                targetDirectory = targetDir,
                qualityProvider = { _selectedQuality.value },
                onCriticalStorageReached = {
                    mainExecutor.execute {
                        if (_recordingState.value == RecordingState.RECORDING) {
                            stopRecording(VideoStopReason.CRITICAL_STORAGE)
                        }
                    }
                }
            )
            thermalMonitor.startMonitoring(
                onCriticalThermalStop = {
                    mainExecutor.execute {
                        if (_recordingState.value == RecordingState.RECORDING || _recordingState.value == RecordingState.PAUSED) {
                            stopRecording(VideoStopReason.CRITICAL_THERMAL)
                        }
                    }
                }
            )
        }

        currentRecording = pending.start(mainExecutor) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    _recordingState.value = RecordingState.RECORDING
                    startActiveMonitors()
                    onRecordingStarted()
                }
                is VideoRecordEvent.Pause -> {
                    _recordingState.value = RecordingState.PAUSED
                    storageMonitor.stopMonitoring()
                    _audioMeterState.value = _audioMeterState.value.copy(visualLevel = 0f, isRecordingActive = false)
                    onRecordingPaused()
                }
                is VideoRecordEvent.Resume -> {
                    _recordingState.value = RecordingState.RECORDING
                    startActiveMonitors()
                    onRecordingResumed()
                }
                is VideoRecordEvent.Status -> {
                    val durationMs = event.recordingStats.recordedDurationNanos / 1_000_000L
                    _recordedDurationMs.value = durationMs
                    if (enableContinuousMonitors) {
                        storageMonitor.updateRecordingProgress(
                            bytesRecorded = event.recordingStats.numBytesRecorded,
                            durationMs = durationMs
                        )
                        val statsAudio = event.recordingStats.audioStats
                        val mappedAudioState = VideoAudioMeterCalculator.mapCameraXAudioState(
                            audioStatsState = statsAudio.audioState,
                            isAudioEnabledByApp = _isAudioEnabled.value,
                            hasAudioPermission = hasAudioPermission
                        )
                        val nowElapsed = SystemClock.elapsedRealtime()
                        val stateChanged = mappedAudioState != latestObservedAudioState
                        latestObservedAudioState = mappedAudioState
                        if (stateChanged || (nowElapsed - lastMeterUpdateElapsedMs) >= 75L) {
                            lastMeterUpdateElapsedMs = nowElapsed
                            _audioMeterState.value = VideoAudioMeterCalculator.evaluate(
                                rawAmplitude = statsAudio.audioAmplitude,
                                captureState = mappedAudioState,
                                isRecordingActive = _recordingState.value == RecordingState.RECORDING
                            )
                        }
                    }
                }
                is VideoRecordEvent.Finalize -> {
                    if (!sessionFinalized.compareAndSet(false, true)) {
                        Log.w(TAG, "Duplicate VideoRecordEvent.Finalize ignored")
                        return@start
                    }

                    storageMonitor.stopMonitoring()
                    thermalMonitor.stopMonitoring()
                    currentRecording = null
                    currentOutputFile = null
                    _isSessionAudioMuted.value = false

                    val fallbackDurationMs = _recordedDurationMs.value
                    val finalStopReason = if (event.hasError() && activeStopReason == VideoStopReason.USER) {
                        VideoStopReason.ERROR
                    } else {
                        activeStopReason
                    }
                    val finalAudioState = latestObservedAudioState

                    // Keep state as FINALIZING until background IO completes to prevent double-record race
                    _recordingState.value = RecordingState.FINALIZING

                    val finalizeStartElapsed = SystemClock.elapsedRealtime()
                    val hasEventError = event.hasError()
                    val eventErrorCode = if (hasEventError) event.error else 0
                    val eventCauseMsg = event.cause?.localizedMessage
                    if (hasEventError) {
                        Log.e(TAG, "CameraX finalize reported error code=$eventErrorCode", event.cause)
                    }

                    finalizationJob = engineScope.launch {
                        try {
                            if (!hasEventError && outputFile.exists() && outputFile.length() > 0L) {
                                val trackInfo = extractMediaInfoOnIo(outputFile)
                                val thumbUri = try {
                                    ProjectStorageManager.generateVideoThumbnail(context, projectId, outputFile)
                                } catch (e: Exception) {
                                    Log.w(TAG, "Thumbnail generation failed during video finalization; preserving video", e)
                                    null
                                }

                                val effectiveDurationMs = if (trackInfo.durationMs > 0L) trackInfo.durationMs else fallbackDurationMs
                                val resultWidth = trackInfo.extractedWidth ?: 1920
                                val resultHeight = trackInfo.extractedHeight ?: 1080
                                val metadataModel = VideoCaptureMetadata(
                                    schemaVersion = VideoCaptureMetadata.CURRENT_SCHEMA_VERSION,
                                    source = sourceLabel,
                                    captureTimestampMs = captureTimestampSnap,
                                    width = trackInfo.extractedWidth,
                                    height = trackInfo.extractedHeight,
                                    durationMs = effectiveDurationMs.takeIf { it >= 0L },
                                    fileSizeBytes = outputFile.length(),
                                    extractedFrameRate = trackInfo.frameRate,
                                    codecMimeType = trackInfo.codecMimeType,
                                    requestedQuality = requestedQualitySnap,
                                    requestedFrameRate = requestedFpsSnap,
                                    requestedWhiteBalance = requestedWbSnap,
                                    requestedMirrorFront = requestedMirrorFrontSnap,
                                    requestedAudioEnabled = requestedAudioSnap,
                                    requestedStabilization = requestedStabSnap,
                                    hardwareLevel = hwCapsSnap.hardwareLevel.label,
                                    oisCapability = hwCapsSnap.stabilizationCapabilities.oisHardwareStatus.name,
                                    eisCapability = hwCapsSnap.stabilizationCapabilities.eisHardwareStatus.name,
                                    hdrHardwareCapabilities = hwCapsSnap.dynamicRangeCapabilities.metadataCapabilitySummary,
                                    compatibilityStatus = compatSnap.activeCellStatus.name,
                                    confirmedFrameRateRange = confirmedFpsRangeSnap,
                                    confirmedCameraFacing = confirmedFacingSnap,
                                    confirmedLensInfo = confirmedLensSnap,
                                    confirmedDynamicRange = "SDR",
                                    configuredStabilization = configuredStabSnap,
                                    confirmedStabilization = confirmedStabSnap,
                                    confirmedStabilizationDetail = confirmedStabDetailSnap,
                                    confirmedFrontMirrored = confirmedMirroredSnap,
                                    confirmedAudioEnabled = shouldRecordAudio,
                                    confirmedAudioState = finalAudioState.name,
                                    stoppedReason = finalStopReason.name
                                )
                                val metadataJson = VideoMetadataSerializer.toJsonString(metadataModel)

                                val result = RecordedVideoResult(
                                    file = outputFile,
                                    uriString = Uri.fromFile(outputFile).toString(),
                                    durationMs = effectiveDurationMs,
                                    fileSize = outputFile.length(),
                                    width = resultWidth,
                                    height = resultHeight,
                                    thumbnailUriString = thumbUri?.toString(),
                                    codecMimeType = trackInfo.codecMimeType,
                                    extractedFrameRate = trackInfo.frameRate,
                                    metadataJson = metadataJson,
                                    stopReasonName = finalStopReason.name
                                )

                                val elapsedMs = SystemClock.elapsedRealtime() - finalizeStartElapsed
                                Log.i(TAG, "Video finalization completed on IO in ${elapsedMs}ms (stopReason=${finalStopReason.name})")

                                withContext(Dispatchers.Main) {
                                    _recordingState.value = RecordingState.IDLE
                                    _audioMeterState.value = VideoAudioMeterCalculator.idleState(
                                        isAudioEnabled = _isAudioEnabled.value,
                                        hasAudioPermission = hasAudioPermission
                                    )
                                    updateStorageStatus()
                                    onRecordingCompleted(result)
                                }
                            } else {
                                cleanupInvalidFileOnIo(outputFile)
                                val errorMsg = if (hasEventError) {
                                    "Recording failed (Code: $eventErrorCode): ${eventCauseMsg ?: "Unknown CameraX error"}"
                                } else {
                                    "Recording file was empty or missing"
                                }
                                val elapsedMs = SystemClock.elapsedRealtime() - finalizeStartElapsed
                                Log.w(TAG, "Video finalization aborted in ${elapsedMs}ms: $errorMsg")

                                withContext(Dispatchers.Main) {
                                    _recordingState.value = RecordingState.IDLE
                                    _audioMeterState.value = VideoAudioMeterCalculator.idleState(
                                        isAudioEnabled = _isAudioEnabled.value,
                                        hasAudioPermission = hasAudioPermission
                                    )
                                    updateStorageStatus()
                                    onRecordingError(errorMsg)
                                }
                            }
                        } catch (ce: CancellationException) {
                            Log.w(TAG, "Video finalization coroutine cancelled")
                            withContext(NonCancellable + Dispatchers.Main) {
                                _recordingState.value = RecordingState.IDLE
                            }
                            throw ce
                        } catch (t: Throwable) {
                            Log.e(TAG, "Unexpected video finalization exception", t)
                            cleanupInvalidFileOnIo(outputFile)
                            withContext(NonCancellable + Dispatchers.Main) {
                                _recordingState.value = RecordingState.IDLE
                                _audioMeterState.value = VideoAudioMeterCalculator.idleState(
                                    isAudioEnabled = _isAudioEnabled.value,
                                    hasAudioPermission = hasAudioPermission
                                )
                                onRecordingError("Video finalization error: ${t.localizedMessage ?: "Unexpected error"}")
                            }
                        }
                    }
                }
            }
        }
    }

    fun pauseRecording() {
        if (_recordingState.value == RecordingState.RECORDING) {
            currentRecording?.pause()
        }
    }

    fun resumeRecording() {
        if (_recordingState.value == RecordingState.PAUSED) {
            currentRecording?.resume()
        }
    }

    fun stopRecording() {
        stopRecording(VideoStopReason.USER)
    }

    fun stopRecording(reason: VideoStopReason) {
        if (_recordingState.value == RecordingState.RECORDING || _recordingState.value == RecordingState.PAUSED) {
            activeStopReason = reason
            _recordingState.value = RecordingState.FINALIZING
            storageMonitor.stopMonitoring()
            thermalMonitor.stopMonitoring()
            currentRecording?.stop()
        }
    }

    fun unbindPreviewOnly() {
        try {
            storageMonitor.stopMonitoring()
            thermalMonitor.stopMonitoring()
            if (_recordingState.value == RecordingState.RECORDING || _recordingState.value == RecordingState.PAUSED) {
                activeStopReason = VideoStopReason.UNBIND
                currentRecording?.stop()
            }
            videoProController?.unbindCamera()
            cameraProvider?.unbindAll()
            camera = null
            preview = null
            videoCapture = null
            confirmedFrontMirroredBound = null
        } catch (e: Exception) {
            Log.e(TAG, "Error unbinding camera use cases", e)
        }
    }

    private fun extractMediaInfoOnIo(file: File): ExtractedMediaTrackInfo {
        var durationMs = 0L
        var extractedWidth: Int? = null
        var extractedHeight: Int? = null
        var frameRate: Float? = null
        var codecMime: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            extractedWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.takeIf { it > 0 }
            extractedHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.takeIf { it > 0 }
        } catch (e: Exception) {
            Log.w(TAG, "MediaMetadataRetriever extraction failed", e)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/")) {
                    codecMime = mime
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        val fps = runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                            .getOrElse { runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrNull() }
                        if (fps != null && fps > 0f) {
                            frameRate = fps
                        }
                    }
                    break
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "MediaExtractor track inspection failed", e)
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }

        return ExtractedMediaTrackInfo(
            durationMs = durationMs,
            extractedWidth = extractedWidth,
            extractedHeight = extractedHeight,
            frameRate = frameRate,
            codecMimeType = codecMime
        )
    }

    private fun cleanupInvalidFileOnIo(file: File) {
        try {
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Cleanup could not delete invalid recording output")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cleanup failure on invalid recording output", e)
        }
    }

    fun release() {
        try {
            capabilityProbeJob?.cancel()
            capabilityProbeJob = null
            capabilityCache.clear()
            proCapabilityCache.clear()
            videoProController?.release()
            unbindPreviewOnly()
            thermalMonitor.release()
            finalizationJob?.cancel()
            finalizationJob = null
        } finally {
            engineScope.cancel()
        }
    }
}
