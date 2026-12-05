package com.alaminitbd.onecreatorsoft.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.net.Uri
import android.os.StatFs
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.CameraPhotoSettings
import com.alaminitbd.onecreatorsoft.ui.camera.CapturedPhotoResult
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoAspectRatio
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoCapabilityResolver
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoCaptureQuality
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoCaptureState
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoControlMode
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoFlashMode
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoOutputFormat
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoProCapabilities
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoProCapabilityResolver
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoProSettings
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoResolutionOption
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoSensorTelemetry
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoWhiteBalanceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Dedicated CameraX ImageCapture hardware engine for Camera Studio Photo Mode.
 * Supports both Auto Mode and Camera2 Interop Pro Manual Controls (ISO, Shutter Speed,
 * Manual Focus, White Balance, AE/AF Lock, and CaptureResult hardware verification)
 * within a single ProcessCameraProvider owner without modifying SharedCameraVideoEngine.
 */
class CameraPhotoEngine(
    private val context: Context,
    private val lifecycleOwner: LifecycleOwner,
    initialLensFacing: CameraLensFacing = CameraLensFacing.BACK
) {
    private val TAG = "CameraPhotoEngine"

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var preview: Preview? = null
    private var imageCapture: ImageCapture? = null
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _captureState = MutableStateFlow(PhotoCaptureState.IDLE)
    val captureState: StateFlow<PhotoCaptureState> = _captureState.asStateFlow()

    private val _currentLensFacing = MutableStateFlow(initialLensFacing)
    val currentLensFacing: StateFlow<CameraLensFacing> = _currentLensFacing.asStateFlow()

    private val _supportedResolutions = MutableStateFlow<List<PhotoResolutionOption>>(emptyList())
    val supportedResolutions: StateFlow<List<PhotoResolutionOption>> = _supportedResolutions.asStateFlow()

    private val _selectedResolution = MutableStateFlow<PhotoResolutionOption?>(null)
    val selectedResolution: StateFlow<PhotoResolutionOption?> = _selectedResolution.asStateFlow()

    private val _supportedAspectRatios = MutableStateFlow<List<PhotoAspectRatio>>(listOf(PhotoAspectRatio.RATIO_4_3))
    val supportedAspectRatios: StateFlow<List<PhotoAspectRatio>> = _supportedAspectRatios.asStateFlow()

    private val _selectedAspectRatio = MutableStateFlow(PhotoAspectRatio.RATIO_4_3)
    val selectedAspectRatio: StateFlow<PhotoAspectRatio> = _selectedAspectRatio.asStateFlow()

    private val _selectedFlashMode = MutableStateFlow(PhotoFlashMode.AUTO)
    val selectedFlashMode: StateFlow<PhotoFlashMode> = _selectedFlashMode.asStateFlow()

    private val _captureQuality = MutableStateFlow(PhotoCaptureQuality.MAX_QUALITY)
    val captureQuality: StateFlow<PhotoCaptureQuality> = _captureQuality.asStateFlow()

    private val _hasFlashUnit = MutableStateFlow(false)
    val hasFlashUnit: StateFlow<Boolean> = _hasFlashUnit.asStateFlow()

    private val _isRawSupported = MutableStateFlow(false)
    val isRawSupported: StateFlow<Boolean> = _isRawSupported.asStateFlow()

    private val _zoomRatio = MutableStateFlow(1.0f)
    val zoomRatio: StateFlow<Float> = _zoomRatio.asStateFlow()

    private val _minZoomRatio = MutableStateFlow(1.0f)
    val minZoomRatio: StateFlow<Float> = _minZoomRatio.asStateFlow()

    private val _maxZoomRatio = MutableStateFlow(1.0f)
    val maxZoomRatio: StateFlow<Float> = _maxZoomRatio.asStateFlow()

    private val _exposureCompensationIndex = MutableStateFlow(0)
    val exposureCompensationIndex: StateFlow<Int> = _exposureCompensationIndex.asStateFlow()

    private val _exposureRange = MutableStateFlow(-2..2)
    val exposureRange: StateFlow<IntRange> = _exposureRange.asStateFlow()

    private val _photoNotice = MutableStateFlow<String?>(null)
    val photoNotice: StateFlow<String?> = _photoNotice.asStateFlow()

    private val _availableStorageBytes = MutableStateFlow(0L)
    val availableStorageBytes: StateFlow<Long> = _availableStorageBytes.asStateFlow()

    private val _storageWarning = MutableStateFlow<String?>(null)
    val storageWarning: StateFlow<String?> = _storageWarning.asStateFlow()

    // Pro Mode hardware capabilities, settings, and live CaptureResult telemetry
    private val _proCapabilities = MutableStateFlow(PhotoProCapabilities())
    val proCapabilities: StateFlow<PhotoProCapabilities> = _proCapabilities.asStateFlow()

    private val _proSettings = MutableStateFlow(PhotoProSettings())
    val proSettings: StateFlow<PhotoProSettings> = _proSettings.asStateFlow()

    private val _sensorTelemetry = MutableStateFlow(PhotoSensorTelemetry())
    val sensorTelemetry: StateFlow<PhotoSensorTelemetry> = _sensorTelemetry.asStateFlow()

    private var desiredResolutionKey: String = ""

    @Volatile
    private var lastMeteredIso: Int? = null

    @Volatile
    private var lastMeteredExposureNs: Long? = null

    @Volatile
    private var lastTelemetryUpdateMs: Long = 0L

    @Volatile
    private var pendingStillCaptureVerifyWindowActive: Boolean = false

    @Volatile
    private var lastConfirmedStillCaptureResult: StillCaptureObservation? = null

    private data class StillCaptureObservation(
        val aeMode: Int?,
        val iso: Int?,
        val shutterNs: Long?,
        val afMode: Int?,
        val focusDiopters: Float?,
        val awbMode: Int?
    )

    init {
        updateStorageStatus()
    }

    fun applyInitialPreferences(settings: CameraPhotoSettings) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        _currentLensFacing.value = settings.lensFacing
        desiredResolutionKey = settings.resolutionKey
        _selectedAspectRatio.value = settings.aspectRatio
        _selectedFlashMode.value = settings.flashMode
        _captureQuality.value = settings.captureQuality
    }

    fun applyInitialProPreferences(proSettings: PhotoProSettings) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        _proSettings.value = proSettings
    }

    fun updateStorageStatus() {
        try {
            val stat = StatFs(context.filesDir.absolutePath)
            val available = stat.availableBlocksLong * stat.blockSizeLong
            _availableStorageBytes.value = available
            if (available < 500L * 1024 * 1024) {
                val mbLeft = available / (1024 * 1024)
                _storageWarning.value = "Low storage: only ${mbLeft}MB free! Photos may fail to save."
            } else {
                _storageWarning.value = null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read storage status", e)
        }
    }

    fun initializeCamera(previewView: PreviewView, onComplete: () -> Unit = {}) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                cameraProvider = future.get()
                detectCapabilities()
                bindPhotoUseCases(previewView)
                onComplete()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize Photo CameraProvider", e)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun detectCapabilities() {
        val provider = cameraProvider ?: return
        val selector = if (_currentLensFacing.value == CameraLensFacing.BACK) {
            CameraSelector.DEFAULT_BACK_CAMERA
        } else {
            CameraSelector.DEFAULT_FRONT_CAMERA
        }

        try {
            if (!provider.hasCamera(selector)) return
            val cameraInfo = provider.getCameraInfo(selector)
            val hasFlash = cameraInfo.hasFlashUnit()
            _hasFlashUnit.value = hasFlash

            val flashRes = PhotoCapabilityResolver.resolveFlashMode(_selectedFlashMode.value, hasFlash)
            _selectedFlashMode.value = flashRes.resolvedMode

            val c2Info = Camera2CameraInfo.from(cameraInfo)
            val streamMap = c2Info.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val jpegSizes = streamMap?.getOutputSizes(ImageFormat.JPEG)
                ?.map { Pair(it.width, it.height) }
                ?: emptyList()

            val parsedResolutions = PhotoCapabilityResolver.parseSupportedJpegResolutions(jpegSizes)
            _supportedResolutions.value = parsedResolutions
            _supportedAspectRatios.value = PhotoCapabilityResolver.resolveSupportedAspectRatios(parsedResolutions)

            val resMatch = PhotoCapabilityResolver.resolvePhotoResolution(
                desiredKey = desiredResolutionKey,
                supportedOptions = parsedResolutions,
                targetAspect = _selectedAspectRatio.value
            )
            _selectedResolution.value = resMatch.resolvedOption

            val caps = c2Info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            _isRawSupported.value = PhotoCapabilityResolver.isCamera2RawSupported(caps)

            // Probe DSLR-style Camera2 Pro hardware capabilities strictly from CameraCharacteristics
            val sensitivityRange = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val exposureRange = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            val proCaps = PhotoProCapabilityResolver.buildCapabilities(
                lensFacing = _currentLensFacing.value,
                hardwareLevelRaw = c2Info.getCameraCharacteristic(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL),
                availableCapabilities = caps,
                isoLower = sensitivityRange?.lower,
                isoUpper = sensitivityRange?.upper,
                exposureNsLower = exposureRange?.lower,
                exposureNsUpper = exposureRange?.upper,
                minFocusDistanceDiopters = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE),
                hyperfocalDistanceDiopters = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_HYPERFOCAL_DISTANCE),
                availableAfModes = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES),
                availableAeModes = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES),
                availableAwbModes = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES),
                aeLockAvailable = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE),
                focalLengthsMm = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS),
                maxDigitalZoom = c2Info.getCameraCharacteristic(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM)
            )
            _proCapabilities.value = proCaps

            val revalidation = PhotoProCapabilityResolver.validateProSettingsForCamera(_proSettings.value, proCaps)
            _proSettings.value = revalidation.validatedSettings

            _photoNotice.value = resMatch.noticeMessage
                ?: flashRes.noticeMessage
                ?: if (_proSettings.value.controlMode == PhotoControlMode.PRO) revalidation.notices.firstOrNull() else null
        } catch (e: Exception) {
            Log.w(TAG, "Photo capability probing fallback", e)
            _supportedResolutions.value = emptyList()
            _selectedResolution.value = null
            _supportedAspectRatios.value = listOf(PhotoAspectRatio.RATIO_4_3)
            _proCapabilities.value = PhotoProCapabilities(lensFacing = _currentLensFacing.value)
            _proSettings.value = PhotoProCapabilityResolver.validateProSettingsForCamera(
                _proSettings.value,
                _proCapabilities.value
            ).validatedSettings
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun createSessionTelemetryCallback(): CameraCaptureSession.CaptureCallback {
        return object : CameraCaptureSession.CaptureCallback() {
            override fun onCaptureCompleted(
                session: CameraCaptureSession,
                request: CaptureRequest,
                result: TotalCaptureResult
            ) {
                val obsIso = result.get(CaptureResult.SENSOR_SENSITIVITY)
                val obsExp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME)
                val obsFocus = result.get(CaptureResult.LENS_FOCUS_DISTANCE)
                val obsAeMode = result.get(CaptureResult.CONTROL_AE_MODE)
                val obsAeLock = result.get(CaptureResult.CONTROL_AE_LOCK) ?: false
                val obsAfMode = result.get(CaptureResult.CONTROL_AF_MODE)
                val obsAfState = result.get(CaptureResult.CONTROL_AF_STATE)
                val obsAwbMode = result.get(CaptureResult.CONTROL_AWB_MODE)

                if (obsAeMode != CaptureRequest.CONTROL_AE_MODE_OFF) {
                    if (obsIso != null && obsIso > 0) lastMeteredIso = obsIso
                    if (obsExp != null && obsExp > 0L) lastMeteredExposureNs = obsExp
                }

                val captureIntent = request.get(CaptureRequest.CONTROL_CAPTURE_INTENT)
                if (pendingStillCaptureVerifyWindowActive &&
                    captureIntent == CaptureRequest.CONTROL_CAPTURE_INTENT_STILL_CAPTURE
                ) {
                    lastConfirmedStillCaptureResult = StillCaptureObservation(
                        aeMode = obsAeMode,
                        iso = obsIso,
                        shutterNs = obsExp,
                        afMode = obsAfMode,
                        focusDiopters = obsFocus,
                        awbMode = obsAwbMode
                    )
                }

                val now = SystemClock.elapsedRealtime()
                if (now - lastTelemetryUpdateMs < 140L && !pendingStillCaptureVerifyWindowActive) {
                    return
                }
                lastTelemetryUpdateMs = now

                val activePro = _proSettings.value
                val caps = _proCapabilities.value
                val isPro = activePro.controlMode == PhotoControlMode.PRO
                val requestedPair = if (isPro) {
                    PhotoProCapabilityResolver.computeEffectiveManualExposurePair(
                        manualIso = activePro.manualIso,
                        manualShutterNs = activePro.manualShutterNs,
                        meteredIso = lastMeteredIso,
                        meteredShutterNs = lastMeteredExposureNs,
                        capabilities = caps
                    )
                } else null

                val manualAeConfirmed = PhotoProCapabilityResolver.verifyManualExposureConfirmed(
                    requestedManualAe = requestedPair != null,
                    requestedIso = requestedPair?.iso,
                    requestedShutterNs = requestedPair?.shutterNs,
                    observedAeMode = obsAeMode,
                    observedIso = obsIso,
                    observedShutterNs = obsExp
                )

                val manualAfConfirmed = PhotoProCapabilityResolver.verifyManualFocusConfirmed(
                    requestedManualFocus = isPro && activePro.manualFocusDiopters != null && caps.isManualFocusSupported,
                    requestedDiopters = activePro.manualFocusDiopters,
                    observedAfMode = obsAfMode,
                    observedFocusDiopters = obsFocus
                )

                _sensorTelemetry.value = PhotoSensorTelemetry(
                    appliedIso = obsIso,
                    appliedExposureTimeNs = obsExp,
                    appliedFocusDiopters = obsFocus,
                    appliedAeMode = obsAeMode,
                    appliedAeLocked = obsAeLock,
                    appliedAfMode = obsAfMode,
                    appliedAfState = obsAfState,
                    appliedAwbMode = obsAwbMode,
                    isManualExposureConfirmed = manualAeConfirmed,
                    isManualFocusConfirmed = manualAfConfirmed
                )
            }
        }
    }

    private fun isManualExposureActive(
        settings: PhotoProSettings = _proSettings.value,
        caps: PhotoProCapabilities = _proCapabilities.value
    ): Boolean {
        return settings.controlMode == PhotoControlMode.PRO &&
            (caps.isManualIsoSupported || caps.isManualShutterSupported) &&
            (settings.manualIso != null || settings.manualShutterNs != null)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyProOptionsToExtender(extender: Camera2Interop.Extender<*>) {
        val settings = _proSettings.value
        val caps = _proCapabilities.value

        if (settings.controlMode != PhotoControlMode.PRO) {
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, false)
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
            return
        }

        extender.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)

        val manualPair = PhotoProCapabilityResolver.computeEffectiveManualExposurePair(
            manualIso = settings.manualIso,
            manualShutterNs = settings.manualShutterNs,
            meteredIso = lastMeteredIso,
            meteredShutterNs = lastMeteredExposureNs,
            capabilities = caps
        )
        if (manualPair != null) {
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, false)
            extender.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, manualPair.iso)
            extender.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, manualPair.shutterNs)
        } else {
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            if (caps.isAeLockSupported) {
                extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, settings.aeLocked)
            }
        }

        if (settings.manualFocusDiopters != null && caps.isManualFocusSupported) {
            val clampedFocus = settings.manualFocusDiopters.coerceIn(0f, caps.minFocusDistanceDiopters)
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
            extender.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, clampedFocus)
        } else if (caps.availableAfModes.isNotEmpty()) {
            val autoAfMode = if (settings.afLocked && caps.availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_AUTO)) {
                CaptureRequest.CONTROL_AF_MODE_AUTO
            } else if (caps.availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)) {
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            } else {
                caps.availableAfModes.first()
            }
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, autoAfMode)
        }

        val validWb = PhotoProCapabilityResolver.validateWhiteBalance(settings.whiteBalance, caps).resolvedMode
        extender.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, validWb.camera2AwbMode)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyProOptionsLive() {
        val cam = camera ?: return
        val settings = _proSettings.value
        val caps = _proCapabilities.value

        try {
            val builder = CaptureRequestOptions.Builder()
            val isPro = settings.controlMode == PhotoControlMode.PRO

            if (!isPro) {
                cam.cameraControl.cancelFocusAndMetering()
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, false)
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                Camera2CameraControl.from(cam.cameraControl).setCaptureRequestOptions(builder.build())
                imageCapture?.flashMode = _selectedFlashMode.value.cameraXFlashMode
                return
            }

            builder.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)

            val manualPair = PhotoProCapabilityResolver.computeEffectiveManualExposurePair(
                manualIso = settings.manualIso,
                manualShutterNs = settings.manualShutterNs,
                meteredIso = lastMeteredIso,
                meteredShutterNs = lastMeteredExposureNs,
                capabilities = caps
            )

            if (manualPair != null) {
                cam.cameraControl.setExposureCompensationIndex(0)
                _exposureCompensationIndex.value = 0
                imageCapture?.flashMode = ImageCapture.FLASH_MODE_OFF
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, false)
                builder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, manualPair.iso)
                builder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, manualPair.shutterNs)
            } else {
                imageCapture?.flashMode = _selectedFlashMode.value.cameraXFlashMode
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                if (caps.isAeLockSupported) {
                    builder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, settings.aeLocked)
                }
            }

            if (settings.manualFocusDiopters != null && caps.isManualFocusSupported) {
                cam.cameraControl.cancelFocusAndMetering()
                val clampedFocus = settings.manualFocusDiopters.coerceIn(0f, caps.minFocusDistanceDiopters)
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                builder.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, clampedFocus)
            } else if (caps.availableAfModes.isNotEmpty()) {
                val autoAfMode = if (settings.afLocked && caps.availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_AUTO)) {
                    CaptureRequest.CONTROL_AF_MODE_AUTO
                } else if (caps.availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)) {
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                } else {
                    caps.availableAfModes.first()
                }
                builder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, autoAfMode)
            }

            val validWb = PhotoProCapabilityResolver.validateWhiteBalance(settings.whiteBalance, caps).resolvedMode
            builder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, validWb.camera2AwbMode)

            Camera2CameraControl.from(cam.cameraControl).setCaptureRequestOptions(builder.build())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to apply Camera2 Pro CaptureRequestOptions", e)
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindPhotoUseCases(previewView: PreviewView) {
        val provider = cameraProvider ?: return
        val selector = if (_currentLensFacing.value == CameraLensFacing.BACK) {
            CameraSelector.DEFAULT_BACK_CAMERA
        } else {
            CameraSelector.DEFAULT_FRONT_CAMERA
        }

        val targetRotation = previewView.display?.rotation ?: Surface.ROTATION_0
        val aspectStrategy = when (_selectedAspectRatio.value) {
            PhotoAspectRatio.RATIO_16_9 -> AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            PhotoAspectRatio.RATIO_4_3,
            PhotoAspectRatio.RATIO_1_1,
            PhotoAspectRatio.RATIO_4_5 -> AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
        }

        val effectiveFlash = if (isManualExposureActive()) {
            ImageCapture.FLASH_MODE_OFF
        } else {
            _selectedFlashMode.value.cameraXFlashMode
        }

        fun buildAndBind(useResolutionSelector: Boolean) {
            provider.unbindAll()
            camera = null
            preview = null
            imageCapture = null

            val sessionCallback = createSessionTelemetryCallback()

            val previewBuilder = Preview.Builder()
                .setTargetRotation(targetRotation)
            val previewExtender = Camera2Interop.Extender(previewBuilder)
            previewExtender.setSessionCaptureCallback(sessionCallback)
            applyProOptionsToExtender(previewExtender)

            val imageBuilder = ImageCapture.Builder()
                .setCaptureMode(_captureQuality.value.cameraXCaptureMode)
                .setFlashMode(effectiveFlash)
                .setJpegQuality(_captureQuality.value.jpegQuality)
                .setTargetRotation(targetRotation)
            val imageExtender = Camera2Interop.Extender(imageBuilder)
            applyProOptionsToExtender(imageExtender)

            if (useResolutionSelector) {
                val resSelectorBuilder = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(aspectStrategy)
                val targetOpt = _selectedResolution.value
                if (targetOpt != null) {
                    resSelectorBuilder.setResolutionStrategy(
                        ResolutionStrategy(
                            Size(targetOpt.width, targetOpt.height),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                }
                val resSelector = resSelectorBuilder.build()
                previewBuilder.setResolutionSelector(resSelector)
                imageBuilder.setResolutionSelector(resSelector)
            } else {
                val fallbackAspect = if (_selectedAspectRatio.value == PhotoAspectRatio.RATIO_16_9) {
                    AspectRatio.RATIO_16_9
                } else {
                    AspectRatio.RATIO_4_3
                }
                val fallbackSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(
                        if (fallbackAspect == AspectRatio.RATIO_16_9) {
                            AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                        } else {
                            AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                        }
                    )
                    .build()
                imageBuilder.setResolutionSelector(fallbackSelector)
            }

            preview = previewBuilder.build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            imageCapture = imageBuilder.build()

            camera = provider.bindToLifecycle(
                lifecycleOwner,
                selector,
                preview,
                imageCapture
            )
        }

        try {
            try {
                buildAndBind(useResolutionSelector = true)
            } catch (ex: IllegalArgumentException) {
                Log.w(TAG, "Hardware rejected specific ResolutionSelector, falling back safely", ex)
                buildAndBind(useResolutionSelector = false)
            }

            camera?.let { boundCam ->
                boundCam.cameraInfo.let { info ->
                    _hasFlashUnit.value = info.hasFlashUnit()
                    info.zoomState.value?.let { z ->
                        _zoomRatio.value = z.zoomRatio
                        _minZoomRatio.value = z.minZoomRatio
                        _maxZoomRatio.value = z.maxZoomRatio
                    }
                    val exp = info.exposureState
                    if (exp.isExposureCompensationSupported) {
                        val range = exp.exposureCompensationRange
                        _exposureRange.value = range.lower..range.upper
                        _exposureCompensationIndex.value = exp.exposureCompensationIndex
                    }
                }
                applyProOptionsLive()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Photo use case binding failed", e)
            camera = null
            preview = null
            imageCapture = null
        }
    }

    fun updateTargetRotation(rotation: Int) {
        preview?.targetRotation = rotation
        imageCapture?.targetRotation = rotation
    }

    fun flipCamera(previewView: PreviewView) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        _currentLensFacing.value = if (_currentLensFacing.value == CameraLensFacing.BACK) {
            CameraLensFacing.FRONT
        } else {
            CameraLensFacing.BACK
        }
        desiredResolutionKey = ""
        lastMeteredIso = null
        lastMeteredExposureNs = null
        detectCapabilities()
        bindPhotoUseCases(previewView)
    }

    fun setFlashMode(mode: PhotoFlashMode) {
        if (isManualExposureActive() && mode != PhotoFlashMode.OFF) {
            _photoNotice.value = "Flash is disabled while Manual ISO/Shutter is active."
            _selectedFlashMode.value = PhotoFlashMode.OFF
            imageCapture?.flashMode = ImageCapture.FLASH_MODE_OFF
            return
        }
        val resolved = PhotoCapabilityResolver.resolveFlashMode(mode, _hasFlashUnit.value)
        _selectedFlashMode.value = resolved.resolvedMode
        _photoNotice.value = resolved.noticeMessage
        imageCapture?.flashMode = resolved.resolvedMode.cameraXFlashMode
    }

    fun setAspectRatio(aspectRatio: PhotoAspectRatio, previewView: PreviewView) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        val previous = _selectedAspectRatio.value
        _selectedAspectRatio.value = aspectRatio
        val resMatch = PhotoCapabilityResolver.resolvePhotoResolution(
            desiredKey = "",
            supportedOptions = _supportedResolutions.value,
            targetAspect = aspectRatio
        )
        _selectedResolution.value = resMatch.resolvedOption
        desiredResolutionKey = resMatch.resolvedOption?.key ?: ""
        if (previous.isNativeCameraXRatio != aspectRatio.isNativeCameraXRatio ||
            aspectRatio.isNativeCameraXRatio
        ) {
            bindPhotoUseCases(previewView)
        }
    }

    fun setResolution(option: PhotoResolutionOption, previewView: PreviewView) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        if (!_supportedResolutions.value.contains(option)) {
            _photoNotice.value = "${option.displayLabel} is unsupported on this lens."
            return
        }
        desiredResolutionKey = option.key
        _selectedResolution.value = option
        option.nativeAspectRatio?.let { nativeAspect ->
            if (nativeAspect == PhotoAspectRatio.RATIO_4_3 || nativeAspect == PhotoAspectRatio.RATIO_16_9) {
                _selectedAspectRatio.value = nativeAspect
            }
        }
        _photoNotice.value = null
        bindPhotoUseCases(previewView)
    }

    fun setCaptureQuality(quality: PhotoCaptureQuality, previewView: PreviewView) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        if (_captureQuality.value == quality) return
        _captureQuality.value = quality
        bindPhotoUseCases(previewView)
    }

    fun setZoom(ratio: Float) {
        val cam = camera ?: return
        val clamped = ratio.coerceIn(_minZoomRatio.value, _maxZoomRatio.value)
        cam.cameraControl.setZoomRatio(clamped)
        _zoomRatio.value = clamped
    }

    fun setExposureIndex(index: Int) {
        val cam = camera ?: return
        if (isManualExposureActive()) {
            _photoNotice.value = "Exposure compensation is inactive while Manual ISO/Shutter is set."
            return
        }
        val clamped = index.coerceIn(_exposureRange.value.first, _exposureRange.value.last)
        cam.cameraControl.setExposureCompensationIndex(clamped)
        _exposureCompensationIndex.value = clamped
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        val settings = _proSettings.value
        val caps = _proCapabilities.value
        if (settings.controlMode == PhotoControlMode.PRO &&
            settings.manualFocusDiopters != null &&
            caps.isManualFocusSupported
        ) {
            // In Manual Focus mode, do not overwrite manual lens focus distance with tap-to-focus.
            if (!isManualExposureActive() && !settings.aeLocked) {
                val point = previewView.meteringPointFactory.createPoint(x, y)
                val aeOnly = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AE)
                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                    .build()
                cam.cameraControl.startFocusAndMetering(aeOnly)
            }
            return
        }

        val factory = previewView.meteringPointFactory
        val point = factory.createPoint(x, y)
        val flags = if (isManualExposureActive() || settings.aeLocked) {
            FocusMeteringAction.FLAG_AF
        } else {
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        }
        val builder = FocusMeteringAction.Builder(point, flags)
        if (settings.controlMode == PhotoControlMode.PRO && settings.afLocked) {
            builder.disableAutoCancel()
        } else {
            builder.setAutoCancelDuration(3, TimeUnit.SECONDS)
        }
        cam.cameraControl.startFocusAndMetering(builder.build())
    }

    // --- Pro Mode Manual Control Actions ---

    fun setProControlMode(mode: PhotoControlMode, previewView: PreviewView? = null) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        val caps = _proCapabilities.value
        val current = _proSettings.value
        if (current.controlMode == mode) return

        val updated = if (mode == PhotoControlMode.AUTO) {
            current.copy(controlMode = PhotoControlMode.AUTO)
        } else {
            PhotoProCapabilityResolver.validateProSettingsForCamera(
                current.copy(controlMode = PhotoControlMode.PRO),
                caps
            ).validatedSettings
        }
        _proSettings.value = updated
        _photoNotice.value = null
        if (previewView != null) {
            bindPhotoUseCases(previewView)
        } else {
            applyProOptionsLive()
        }
    }

    fun setProIso(iso: Int?) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        val caps = _proCapabilities.value
        val validation = PhotoProCapabilityResolver.validateIso(iso, caps)
        _photoNotice.value = validation.noticeMessage
        val current = _proSettings.value
        val clearAeLock = validation.resolvedIso != null || current.manualShutterNs != null
        _proSettings.value = current.copy(
            controlMode = PhotoControlMode.PRO,
            manualIso = validation.resolvedIso,
            aeLocked = if (clearAeLock) false else current.aeLocked
        )
        applyProOptionsLive()
    }

    fun setProShutterNs(shutterNs: Long?) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        val caps = _proCapabilities.value
        val validation = PhotoProCapabilityResolver.validateShutterNs(shutterNs, caps)
        _photoNotice.value = validation.noticeMessage
        val current = _proSettings.value
        val clearAeLock = validation.resolvedShutterNs != null || current.manualIso != null
        _proSettings.value = current.copy(
            controlMode = PhotoControlMode.PRO,
            manualShutterNs = validation.resolvedShutterNs,
            aeLocked = if (clearAeLock) false else current.aeLocked
        )
        applyProOptionsLive()
    }

    fun setProFocusDiopters(diopters: Float?) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        val caps = _proCapabilities.value
        val validation = PhotoProCapabilityResolver.validateFocusDiopters(diopters, caps)
        _photoNotice.value = validation.noticeMessage
        val current = _proSettings.value
        _proSettings.value = current.copy(
            controlMode = PhotoControlMode.PRO,
            manualFocusDiopters = validation.resolvedDiopters,
            afLocked = if (validation.resolvedDiopters != null) false else current.afLocked
        )
        applyProOptionsLive()
    }

    fun setProWhiteBalance(mode: PhotoWhiteBalanceMode) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        val caps = _proCapabilities.value
        val validation = PhotoProCapabilityResolver.validateWhiteBalance(mode, caps)
        _photoNotice.value = validation.noticeMessage
        _proSettings.value = _proSettings.value.copy(
            controlMode = PhotoControlMode.PRO,
            whiteBalance = validation.resolvedMode
        )
        applyProOptionsLive()
    }

    fun setProAeLocked(locked: Boolean) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        val caps = _proCapabilities.value
        if (!caps.isAeLockSupported) {
            _photoNotice.value = "AE Lock is unsupported on this camera."
            return
        }
        val current = _proSettings.value
        if (locked && (current.manualIso != null || current.manualShutterNs != null)) {
            _photoNotice.value = "Exposure is already manually set (AE Lock applies to Auto Exposure)."
            return
        }
        _photoNotice.value = null
        _proSettings.value = current.copy(
            controlMode = PhotoControlMode.PRO,
            aeLocked = locked
        )
        applyProOptionsLive()
    }

    fun setProAfLocked(locked: Boolean, previewView: PreviewView? = null) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        val caps = _proCapabilities.value
        if (!caps.isAfLockSupported) {
            _photoNotice.value = "AF Lock is unsupported on this camera."
            return
        }
        val current = _proSettings.value
        if (locked && current.manualFocusDiopters != null) {
            _photoNotice.value = "Focus is already manually fixed (AF Lock applies to Auto Focus)."
            return
        }
        _photoNotice.value = null
        _proSettings.value = current.copy(
            controlMode = PhotoControlMode.PRO,
            afLocked = locked
        )
        val cam = camera
        if (cam != null) {
            if (locked && previewView != null && previewView.width > 0 && previewView.height > 0) {
                val centerPoint = previewView.meteringPointFactory.createPoint(
                    previewView.width / 2f,
                    previewView.height / 2f
                )
                val lockAction = FocusMeteringAction.Builder(centerPoint, FocusMeteringAction.FLAG_AF)
                    .disableAutoCancel()
                    .build()
                cam.cameraControl.startFocusAndMetering(lockAction)
            } else if (!locked) {
                cam.cameraControl.cancelFocusAndMetering()
            }
        }
        applyProOptionsLive()
    }

    fun resetProToAuto(keepProModeActive: Boolean = false) {
        if (_captureState.value != PhotoCaptureState.IDLE) return
        _proSettings.value = PhotoProSettings(
            controlMode = if (keepProModeActive) PhotoControlMode.PRO else PhotoControlMode.AUTO,
            manualIso = null,
            manualShutterNs = null,
            manualFocusDiopters = null,
            whiteBalance = PhotoWhiteBalanceMode.AUTO,
            aeLocked = false,
            afLocked = false
        )
        _photoNotice.value = null
        applyProOptionsLive()
    }

    fun capturePhoto(
        previewView: PreviewView?,
        onPhotoCaptured: (CapturedPhotoResult) -> Unit,
        onCaptureError: (String) -> Unit
    ) {
        val ic = imageCapture ?: run {
            onCaptureError("Camera photo capture is not initialized")
            return
        }
        if (_captureState.value != PhotoCaptureState.IDLE) {
            return
        }

        updateStorageStatus()
        if (_availableStorageBytes.value < 20L * 1024 * 1024) {
            onCaptureError("Insufficient storage space (<20MB). Free up storage before taking photos.")
            return
        }

        previewView?.display?.rotation?.let { rot ->
            ic.targetRotation = rot
        }

        val activePro = _proSettings.value
        val caps = _proCapabilities.value
        val activeAspect = _selectedAspectRatio.value
        val activeFlash = if (isManualExposureActive(activePro, caps)) {
            PhotoFlashMode.OFF
        } else {
            _selectedFlashMode.value
        }
        ic.flashMode = activeFlash.cameraXFlashMode

        val activeQuality = _captureQuality.value
        val requestedPair = if (activePro.controlMode == PhotoControlMode.PRO) {
            PhotoProCapabilityResolver.computeEffectiveManualExposurePair(
                manualIso = activePro.manualIso,
                manualShutterNs = activePro.manualShutterNs,
                meteredIso = lastMeteredIso,
                meteredShutterNs = lastMeteredExposureNs,
                capabilities = caps
            )
        } else null

        val pendingDir = File(context.cacheDir, "pending_photos").apply { mkdirs() }
        val pendingFile = File(pendingDir, "photo_${System.currentTimeMillis()}.jpg")

        val metadata = ImageCapture.Metadata().apply {
            isReversedHorizontal = (_currentLensFacing.value == CameraLensFacing.FRONT)
        }
        val outputOptions = ImageCapture.OutputFileOptions.Builder(pendingFile)
            .setMetadata(metadata)
            .build()

        lastConfirmedStillCaptureResult = null
        pendingStillCaptureVerifyWindowActive = true
        _captureState.value = PhotoCaptureState.CAPTURING

        ic.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val stillObs = lastConfirmedStillCaptureResult
                    pendingStillCaptureVerifyWindowActive = false

                    engineScope.launch {
                        try {
                            if (!pendingFile.exists() || pendingFile.length() <= 0L) {
                                if (pendingFile.exists()) pendingFile.delete()
                                withContext(Dispatchers.Main) {
                                    _captureState.value = PhotoCaptureState.IDLE
                                    onCaptureError("Captured photo file was empty or missing.")
                                }
                                return@launch
                            }

                            if (!activeAspect.isNativeCameraXRatio) {
                                ProjectStorageManager.cropCapturedJpegToAspectRatioIfNeeded(
                                    sourceFile = pendingFile,
                                    desiredDisplayAspectRatio = activeAspect.ratioValue,
                                    jpegQuality = activeQuality.jpegQuality
                                )
                            }

                            val (width, height, orientationDeg) =
                                ProjectStorageManager.readImageDimensionsAndOrientation(pendingFile)

                            val thumbUri = ProjectStorageManager.generateImageThumbnail(
                                context = context,
                                projectId = "pending",
                                imageFile = pendingFile,
                                maxDimension = 512,
                                targetDirOverride = pendingDir
                            )

                            val telemetrySnapshot = _sensorTelemetry.value
                            val obsAeMode = stillObs?.aeMode ?: telemetrySnapshot.appliedAeMode
                            val obsIso = stillObs?.iso ?: telemetrySnapshot.appliedIso
                            val obsShutter = stillObs?.shutterNs ?: telemetrySnapshot.appliedExposureTimeNs
                            val obsAfMode = stillObs?.afMode ?: telemetrySnapshot.appliedAfMode
                            val obsFocus = stillObs?.focusDiopters ?: telemetrySnapshot.appliedFocusDiopters
                            val obsAwbMode = stillObs?.awbMode ?: telemetrySnapshot.appliedAwbMode

                            val manualExposureConfirmed = if (requestedPair != null) {
                                PhotoProCapabilityResolver.verifyManualExposureConfirmed(
                                    requestedManualAe = true,
                                    requestedIso = requestedPair.iso,
                                    requestedShutterNs = requestedPair.shutterNs,
                                    observedAeMode = obsAeMode,
                                    observedIso = obsIso,
                                    observedShutterNs = obsShutter
                                )
                            } else false

                            val manualFocusConfirmed = if (activePro.controlMode == PhotoControlMode.PRO &&
                                activePro.manualFocusDiopters != null &&
                                caps.isManualFocusSupported
                            ) {
                                PhotoProCapabilityResolver.verifyManualFocusConfirmed(
                                    requestedManualFocus = true,
                                    requestedDiopters = activePro.manualFocusDiopters,
                                    observedAfMode = obsAfMode,
                                    observedFocusDiopters = obsFocus
                                )
                            } else false

                            val confirmedWb = PhotoWhiteBalanceMode.entries.firstOrNull {
                                it.camera2AwbMode == obsAwbMode
                            } ?: if (activePro.controlMode == PhotoControlMode.PRO) activePro.whiteBalance else PhotoWhiteBalanceMode.AUTO

                            val result = CapturedPhotoResult(
                                file = pendingFile,
                                uriString = Uri.fromFile(pendingFile).toString(),
                                fileSize = pendingFile.length(),
                                width = width,
                                height = height,
                                orientationDegrees = orientationDeg,
                                thumbnailUriString = thumbUri?.toString(),
                                aspectRatio = activeAspect,
                                flashMode = activeFlash,
                                format = PhotoOutputFormat.JPEG,
                                controlMode = activePro.controlMode,
                                appliedIso = obsIso,
                                appliedShutterNs = obsShutter,
                                appliedFocusDiopters = obsFocus,
                                appliedWhiteBalance = confirmedWb,
                                isManualCaptureConfirmed = when {
                                    requestedPair != null && activePro.manualFocusDiopters != null ->
                                        manualExposureConfirmed && manualFocusConfirmed
                                    requestedPair != null -> manualExposureConfirmed
                                    activePro.manualFocusDiopters != null -> manualFocusConfirmed
                                    else -> activePro.controlMode == PhotoControlMode.PRO
                                }
                            )

                            withContext(Dispatchers.Main) {
                                _captureState.value = PhotoCaptureState.IDLE
                                onPhotoCaptured(result)
                            }
                        } catch (t: Throwable) {
                            if (pendingFile.exists()) pendingFile.delete()
                            withContext(Dispatchers.Main) {
                                _captureState.value = PhotoCaptureState.IDLE
                                onCaptureError(t.localizedMessage ?: "Failed to process captured photo.")
                            }
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    pendingStillCaptureVerifyWindowActive = false
                    if (pendingFile.exists()) pendingFile.delete()
                    _captureState.value = PhotoCaptureState.IDLE
                    val msg = "Photo capture failed (Code ${exception.imageCaptureError}): ${exception.localizedMessage ?: "Camera error"}"
                    Log.e(TAG, msg, exception)
                    onCaptureError(msg)
                }
            }
        )
    }

    fun unbindPreviewOnly() {
        try {
            pendingStillCaptureVerifyWindowActive = false
            cameraProvider?.unbindAll()
            camera = null
            preview = null
            imageCapture = null
        } catch (e: Exception) {
            Log.e(TAG, "Error unbinding photo use cases", e)
        }
    }

    fun release() {
        unbindPreviewOnly()
        engineScope.cancel()
    }
}
