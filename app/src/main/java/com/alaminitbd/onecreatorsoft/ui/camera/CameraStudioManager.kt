package com.alaminitbd.onecreatorsoft.ui.camera

import android.annotation.SuppressLint
import android.content.Context
import android.util.Range
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.alaminitbd.onecreatorsoft.audio.hardware.AudioHardwareRepository
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceInfo
import com.alaminitbd.onecreatorsoft.camera.CameraPhotoEngine
import com.alaminitbd.onecreatorsoft.camera.SharedCameraVideoEngine
import com.alaminitbd.onecreatorsoft.camera.VideoAudioMeterState
import com.alaminitbd.onecreatorsoft.camera.VideoCompatibilityMatrix
import com.alaminitbd.onecreatorsoft.camera.VideoControlMode
import com.alaminitbd.onecreatorsoft.camera.VideoDynamicRangeCapabilities
import com.alaminitbd.onecreatorsoft.camera.VideoHardwareCapabilities
import com.alaminitbd.onecreatorsoft.camera.VideoProCapabilities
import com.alaminitbd.onecreatorsoft.camera.VideoProControlState
import com.alaminitbd.onecreatorsoft.camera.VideoProSettings
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetrySnapshot
import com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationState
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType
import com.alaminitbd.onecreatorsoft.camera.VideoStorageSnapshot
import com.alaminitbd.onecreatorsoft.camera.VideoThermalState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Hardware coordinator for Camera Studio supporting mode-switched VIDEO (SharedCameraVideoEngine)
 * and PHOTO (CameraPhotoEngine) pipelines. Only the active mode's use cases are bound at a time,
 * guaranteeing broad Camera2 hardware compatibility without modifying SharedCameraVideoEngine.
 */
class CameraStudioManager(
    context: Context,
    lifecycleOwner: LifecycleOwner
) {
    private val videoEngine = SharedCameraVideoEngine(
        context = context,
        lifecycleOwner = lifecycleOwner,
        initialLensFacing = CameraLensFacing.BACK,
        enableContinuousMonitors = true
    )

    private val photoEngine = CameraPhotoEngine(
        context = context,
        lifecycleOwner = lifecycleOwner,
        initialLensFacing = CameraLensFacing.BACK
    )

    private val _activeMode = MutableStateFlow(CameraStudioMode.VIDEO)
    val activeMode: StateFlow<CameraStudioMode> = _activeMode.asStateFlow()

    // Video StateFlows (preserved)
    val recordingState: StateFlow<RecordingState> = videoEngine.recordingState
    val recordedDurationMs: StateFlow<Long> = videoEngine.recordedDurationMs
    val currentLensFacing: StateFlow<CameraLensFacing> = videoEngine.currentLensFacing
    val selectedQuality: StateFlow<CameraQuality> = videoEngine.selectedQuality
    val supportedQualities: StateFlow<List<CameraQuality>> = videoEngine.supportedQualities
    val selectedFrameRate: StateFlow<FrameRate> = videoEngine.selectedFrameRate
    val supportedFrameRates: StateFlow<List<FrameRate>> = videoEngine.supportedFrameRates
    val appliedFpsRange: StateFlow<Range<Int>?> = videoEngine.appliedFpsRange
    val rebindCount: StateFlow<Int> = videoEngine.rebindCount
    val selectedWhiteBalance: StateFlow<WhiteBalanceMode> = videoEngine.selectedWhiteBalance
    val supportedWhiteBalanceModes: StateFlow<List<WhiteBalanceMode>> = videoEngine.supportedWhiteBalanceModes
    val qualityNotice: StateFlow<String?> = videoEngine.qualityNotice
    val isTorchOn: StateFlow<Boolean> = videoEngine.isTorchOn
    val hasFlashUnit: StateFlow<Boolean> = videoEngine.hasFlashUnit
    val zoomRatio: StateFlow<Float> = videoEngine.zoomRatio
    val maxZoomRatio: StateFlow<Float> = videoEngine.maxZoomRatio
    val minZoomRatio: StateFlow<Float> = videoEngine.minZoomRatio
    val exposureCompensationIndex: StateFlow<Int> = videoEngine.exposureCompensationIndex
    val exposureRange: StateFlow<IntRange> = videoEngine.exposureRange
    val isAudioEnabled: StateFlow<Boolean> = videoEngine.isAudioEnabled
    val isSessionAudioMuted: StateFlow<Boolean> = videoEngine.isSessionAudioMuted
    val mirrorFrontCamera: StateFlow<Boolean> = videoEngine.mirrorFrontCamera
    val availableStorageBytes: StateFlow<Long> = videoEngine.availableStorageBytes
    val storageWarning: StateFlow<String?> = videoEngine.storageWarning
    val storageSnapshot: StateFlow<VideoStorageSnapshot> = videoEngine.storageSnapshot
    val thermalState: StateFlow<VideoThermalState> = videoEngine.thermalState
    val audioMeterState: StateFlow<VideoAudioMeterState> = videoEngine.audioMeterState
    val videoHardwareCapabilities: StateFlow<VideoHardwareCapabilities> = videoEngine.hardwareCapabilities
    val videoStabilizationState: StateFlow<VideoStabilizationState> = videoEngine.stabilizationState
    val videoDynamicRangeCapabilities: StateFlow<VideoDynamicRangeCapabilities> = videoEngine.dynamicRangeCapabilities
    val videoCompatibilityMatrix: StateFlow<VideoCompatibilityMatrix> = videoEngine.compatibilityMatrix
    val videoProCapabilities: StateFlow<VideoProCapabilities> = videoEngine.videoProCapabilities
    val videoProState: StateFlow<VideoProControlState> = videoEngine.videoProState
    val videoProTelemetry: StateFlow<VideoProTelemetrySnapshot> = videoEngine.videoProTelemetry

    // Photo StateFlows (independent)
    val photoCaptureState: StateFlow<PhotoCaptureState> = photoEngine.captureState
    val photoLensFacing: StateFlow<CameraLensFacing> = photoEngine.currentLensFacing
    val supportedPhotoResolutions: StateFlow<List<PhotoResolutionOption>> = photoEngine.supportedResolutions
    val selectedPhotoResolution: StateFlow<PhotoResolutionOption?> = photoEngine.selectedResolution
    val supportedPhotoAspectRatios: StateFlow<List<PhotoAspectRatio>> = photoEngine.supportedAspectRatios
    val selectedPhotoAspectRatio: StateFlow<PhotoAspectRatio> = photoEngine.selectedAspectRatio
    val selectedPhotoFlashMode: StateFlow<PhotoFlashMode> = photoEngine.selectedFlashMode
    val photoCaptureQuality: StateFlow<PhotoCaptureQuality> = photoEngine.captureQuality
    val photoHasFlashUnit: StateFlow<Boolean> = photoEngine.hasFlashUnit
    val photoIsRawSupported: StateFlow<Boolean> = photoEngine.isRawSupported
    val photoZoomRatio: StateFlow<Float> = photoEngine.zoomRatio
    val photoMinZoomRatio: StateFlow<Float> = photoEngine.minZoomRatio
    val photoMaxZoomRatio: StateFlow<Float> = photoEngine.maxZoomRatio
    val photoExposureIndex: StateFlow<Int> = photoEngine.exposureCompensationIndex
    val photoExposureRange: StateFlow<IntRange> = photoEngine.exposureRange
    val photoNotice: StateFlow<String?> = photoEngine.photoNotice
    val photoStorageWarning: StateFlow<String?> = photoEngine.storageWarning
    val photoProCapabilities: StateFlow<PhotoProCapabilities> = photoEngine.proCapabilities
    val photoProSettings: StateFlow<PhotoProSettings> = photoEngine.proSettings
    val photoSensorTelemetry: StateFlow<PhotoSensorTelemetry> = photoEngine.sensorTelemetry

    private val audioHardwareRepo: AudioHardwareRepository by lazy {
        AudioHardwareRepository.getInstance(context.applicationContext)
    }
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _hasAudioPermission = MutableStateFlow(false)

    private val _cameraAudioRoutingState = MutableStateFlow(
        CameraAudioRoutingState(
            isAudioEnabled = true,
            hasAudioPermission = false
        )
    )
    val cameraAudioRoutingState: StateFlow<CameraAudioRoutingState> = _cameraAudioRoutingState.asStateFlow()

    init {
        observeAudioHardwareState()
    }

    private fun recomputeAudioRoutingState() {
        val dm = audioHardwareRepo.deviceManager
        _cameraAudioRoutingState.value = CameraAudioRoutingResolver.resolve(
            isAudioEnabled = videoEngine.isAudioEnabled.value,
            hasAudioPermission = _hasAudioPermission.value,
            availableDevices = dm.availableInputDevices.value,
            selectedDevice = dm.selectedDevice.value,
            disconnectWarning = dm.disconnectWarning.value
        )
    }

    private fun observeAudioHardwareState() {
        val dm = audioHardwareRepo.deviceManager
        dm.startMonitoring()
        dm.refreshAvailableDevices()
        recomputeAudioRoutingState()
        managerScope.launch {
            combine(
                videoEngine.isAudioEnabled,
                _hasAudioPermission,
                dm.availableInputDevices,
                dm.selectedDevice,
                dm.disconnectWarning
            ) { audioEnabled, audioPerm, devices, selected, warning ->
                CameraAudioRoutingResolver.resolve(
                    isAudioEnabled = audioEnabled,
                    hasAudioPermission = audioPerm,
                    availableDevices = devices,
                    selectedDevice = selected,
                    disconnectWarning = warning
                )
            }.collect { resolved ->
                _cameraAudioRoutingState.value = resolved
            }
        }
    }

    fun applyPersistedDefaults(settings: CameraVideoSettings) {
        videoEngine.applyInitialPreferences(
            lensFacing = settings.lensFacing,
            quality = settings.quality,
            frameRate = settings.frameRate,
            whiteBalance = settings.whiteBalance,
            isAudioEnabled = settings.isAudioEnabled,
            mirrorFrontCamera = settings.mirrorFrontCamera,
            stabilizationType = settings.stabilizationType
        )
        recomputeAudioRoutingState()
    }

    fun applyPersistedPhotoDefaults(settings: CameraPhotoSettings) {
        photoEngine.applyInitialPreferences(settings)
    }

    fun applyPersistedPhotoProDefaults(settings: PhotoProSettings) {
        photoEngine.applyInitialProPreferences(settings)
    }

    fun applyPersistedVideoProDefaults(settings: VideoProSettings) {
        videoEngine.applyInitialVideoProPreferences(settings)
    }

    fun switchMode(
        targetMode: CameraStudioMode,
        previewView: PreviewView?,
        onComplete: () -> Unit = {}
    ) {
        if (recordingState.value != RecordingState.IDLE) return
        if (photoCaptureState.value != PhotoCaptureState.IDLE) return
        if (_activeMode.value == targetMode) return

        // Release outgoing mode's use cases cleanly before binding incoming mode
        if (_activeMode.value == CameraStudioMode.VIDEO) {
            videoEngine.unbindPreviewOnly()
        } else {
            photoEngine.unbindPreviewOnly()
        }

        _activeMode.value = targetMode
        if (previewView != null) {
            if (targetMode == CameraStudioMode.VIDEO) {
                videoEngine.initializeCamera(previewView, onComplete)
            } else {
                photoEngine.initializeCamera(previewView, onComplete)
            }
        } else {
            onComplete()
        }
    }

    fun initializeActiveMode(previewView: PreviewView, onComplete: () -> Unit = {}) {
        if (_activeMode.value == CameraStudioMode.PHOTO) {
            videoEngine.unbindPreviewOnly()
            photoEngine.initializeCamera(previewView, onComplete)
        } else {
            photoEngine.unbindPreviewOnly()
            videoEngine.initializeCamera(previewView, onComplete)
        }
    }

    fun updateAudioPermissionState(granted: Boolean) {
        _hasAudioPermission.value = granted
        videoEngine.updateAudioPermissionState(granted)
        audioHardwareRepo.deviceManager.refreshAvailableDevices()
        recomputeAudioRoutingState()
    }

    fun refreshAudioInputDevices() {
        audioHardwareRepo.deviceManager.refreshAvailableDevices()
        recomputeAudioRoutingState()
    }

    fun selectCameraMicrophone(device: MicrophoneDeviceInfo?) {
        audioHardwareRepo.deviceManager.selectDevice(device)
        recomputeAudioRoutingState()
    }

    fun dismissMicDisconnectAlert() {
        audioHardwareRepo.deviceManager.dismissDisconnectWarning()
        recomputeAudioRoutingState()
    }

    fun updateStorageStatus() {
        videoEngine.updateStorageStatus()
        photoEngine.updateStorageStatus()
    }

    // Preserved Video methods
    fun initializeCamera(previewView: PreviewView, onComplete: () -> Unit = {}) {
        initializeActiveMode(previewView, onComplete)
    }

    fun bindCameraUseCases(previewView: PreviewView) {
        if (_activeMode.value == CameraStudioMode.PHOTO) {
            photoEngine.bindPhotoUseCases(previewView)
        } else {
            videoEngine.bindCameraUseCases(previewView)
        }
    }

    fun flipCamera(previewView: PreviewView, onVideoFlipComplete: () -> Unit = {}) {
        if (_activeMode.value == CameraStudioMode.PHOTO) {
            photoEngine.flipCamera(previewView)
        } else {
            videoEngine.flipCamera(previewView, onVideoFlipComplete)
        }
    }

    fun toggleTorch() = videoEngine.toggleTorch()

    fun setZoom(ratio: Float) {
        if (_activeMode.value == CameraStudioMode.PHOTO) {
            photoEngine.setZoom(ratio)
        } else {
            videoEngine.setZoom(ratio)
        }
    }

    fun setExposureIndex(index: Int) {
        if (_activeMode.value == CameraStudioMode.PHOTO) {
            photoEngine.setExposureIndex(index)
        } else {
            videoEngine.setExposureIndex(index)
        }
    }

    fun setQuality(quality: CameraQuality, previewView: PreviewView) {
        videoEngine.setQuality(quality, previewView)
    }

    fun setFrameRate(fps: FrameRate, previewView: PreviewView? = null) {
        videoEngine.setFrameRate(fps, previewView)
    }

    fun setWhiteBalance(mode: WhiteBalanceMode) {
        videoEngine.setWhiteBalance(mode)
    }

    fun resetWhiteBalance() = videoEngine.resetWhiteBalance()

    fun toggleAudio() {
        videoEngine.toggleAudio()
        recomputeAudioRoutingState()
    }

    fun setRecordingMuted(muted: Boolean) {
        videoEngine.setRecordingMuted(muted)
    }

    fun setMirrorFrontCamera(enabled: Boolean, previewView: PreviewView? = null) {
        videoEngine.setMirrorFrontCamera(enabled, previewView)
    }

    fun setVideoStabilizationType(type: VideoStabilizationType, previewView: PreviewView? = null) {
        videoEngine.setVideoStabilizationType(type, previewView)
    }

    // Video Pro Mode manual controls (routed cleanly through SharedCameraVideoEngine)
    fun setVideoControlMode(mode: VideoControlMode) = videoEngine.setVideoControlMode(mode)

    fun setVideoProManualIso(iso: Int?) = videoEngine.setVideoProManualIso(iso)

    fun setVideoProManualShutterNs(shutterNs: Long?) = videoEngine.setVideoProManualShutterNs(shutterNs)

    fun setVideoProManualFocusDiopters(diopters: Float?) = videoEngine.setVideoProManualFocusDiopters(diopters)

    fun setVideoProWhiteBalance(mode: VideoProWhiteBalanceMode) = videoEngine.setVideoProWhiteBalance(mode)

    fun setVideoProAeLocked(locked: Boolean) = videoEngine.setVideoProAeLocked(locked)

    fun setVideoProAfLocked(locked: Boolean) = videoEngine.setVideoProAfLocked(locked)

    fun resetVideoProToAuto() = videoEngine.resetVideoProToAuto()

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float) {
        if (_activeMode.value == CameraStudioMode.PHOTO) {
            photoEngine.tapToFocus(previewView, x, y)
        } else {
            videoEngine.tapToFocus(previewView, x, y)
        }
    }

    // Photo Mode hardware actions
    fun setPhotoFlashMode(mode: PhotoFlashMode) = photoEngine.setFlashMode(mode)

    fun setPhotoAspectRatio(aspectRatio: PhotoAspectRatio, previewView: PreviewView) =
        photoEngine.setAspectRatio(aspectRatio, previewView)

    fun setPhotoResolution(option: PhotoResolutionOption, previewView: PreviewView) =
        photoEngine.setResolution(option, previewView)

    fun setPhotoCaptureQuality(quality: PhotoCaptureQuality, previewView: PreviewView) =
        photoEngine.setCaptureQuality(quality, previewView)

    fun updatePhotoTargetRotation(rotation: Int) = photoEngine.updateTargetRotation(rotation)

    // Photo Pro Mode manual controls
    fun setPhotoControlMode(mode: PhotoControlMode, previewView: PreviewView? = null) =
        photoEngine.setProControlMode(mode, previewView)

    fun setProIso(iso: Int?) = photoEngine.setProIso(iso)

    fun setProShutterNs(shutterNs: Long?) = photoEngine.setProShutterNs(shutterNs)

    fun setProFocusDiopters(diopters: Float?) = photoEngine.setProFocusDiopters(diopters)

    fun setProWhiteBalance(mode: PhotoWhiteBalanceMode) = photoEngine.setProWhiteBalance(mode)

    fun setProAeLocked(locked: Boolean) = photoEngine.setProAeLocked(locked)

    fun setProAfLocked(locked: Boolean, previewView: PreviewView? = null) =
        photoEngine.setProAfLocked(locked, previewView)

    fun resetProToAuto(keepProModeActive: Boolean = false) =
        photoEngine.resetProToAuto(keepProModeActive)

    fun capturePhoto(
        previewView: PreviewView?,
        onPhotoCaptured: (CapturedPhotoResult) -> Unit,
        onCaptureError: (String) -> Unit
    ) {
        photoEngine.capturePhoto(
            previewView = previewView,
            onPhotoCaptured = onPhotoCaptured,
            onCaptureError = onCaptureError
        )
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        projectId: String,
        hasAudioPermission: Boolean,
        onRecordingStarted: () -> Unit = {},
        onRecordingCompleted: (RecordedVideoResult) -> Unit,
        onRecordingError: (String) -> Unit
    ) {
        videoEngine.startRecording(
            projectId = projectId,
            hasAudioPermission = hasAudioPermission,
            filePrefix = "rec",
            onRecordingStarted = onRecordingStarted,
            onRecordingCompleted = onRecordingCompleted,
            onRecordingError = onRecordingError
        )
    }

    fun pauseRecording() = videoEngine.pauseRecording()

    fun resumeRecording() = videoEngine.resumeRecording()

    fun stopRecording() = videoEngine.stopRecording()

    fun release() {
        try {
            videoEngine.release()
            photoEngine.release()
        } finally {
            managerScope.cancel()
        }
    }
}
