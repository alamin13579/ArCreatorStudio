package com.alaminitbd.onecreatorsoft.camera

import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.util.Log
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates Video Pro manual settings, capability-bounded request building,
 * unified Camera2CameraControl session updates (without rebinding Preview/VideoCapture),
 * CaptureResult telemetry tracking, and automatic safe fallback to AUTO on hardware errors.
 */
class VideoProController(
    private val logTag: String = "VideoProController"
) {
    private val telemetryTracker = VideoProTelemetryTracker()
    private val applySequence = AtomicLong(0L)
    private val directExecutor = Executor { runnable -> runnable.run() }

    @Volatile
    private var boundCamera: Camera? = null

    @Volatile
    private var hasReceivedCapabilities: Boolean = false

    private val _capabilities = MutableStateFlow(VideoProCapabilities())
    val capabilities: StateFlow<VideoProCapabilities> = _capabilities.asStateFlow()

    private val _controlState = MutableStateFlow(VideoProControlState())
    val controlState: StateFlow<VideoProControlState> = _controlState.asStateFlow()

    private val _telemetry = MutableStateFlow(VideoProTelemetrySnapshot())
    val telemetry: StateFlow<VideoProTelemetrySnapshot> = _telemetry.asStateFlow()

    /**
     * Updates active lens capabilities (e.g. initial probe or camera flip),
     * revalidates any active manual overrides for the new lens/FPS, clears telemetry on lens switch,
     * and applies the unified CaptureRequestOptions if a camera is currently bound.
     */
    fun onCapabilitiesUpdated(
        newCapabilities: VideoProCapabilities,
        isLensChange: Boolean = false
    ) {
        synchronized(this) {
            hasReceivedCapabilities = true
            if (isLensChange) {
                telemetryTracker.reset()
                _telemetry.value = VideoProTelemetrySnapshot()
            }
            _capabilities.value = newCapabilities
            recomputeAndApplyLocked(
                requested = _controlState.value.requestedSettings,
                capabilities = newCapabilities,
                clearLastError = true
            )
        }
    }

    /**
     * Updates only the active video frame rate ceiling without losing the remaining probed lens caps.
     */
    fun updateActiveFrameRate(activeFps: Int) {
        synchronized(this) {
            val updatedCaps = VideoProCapabilityResolver.withActiveFrameRate(
                capabilities = _capabilities.value,
                activeFrameRateFps = activeFps
            )
            _capabilities.value = updatedCaps
            recomputeAndApplyLocked(
                requested = _controlState.value.requestedSettings,
                capabilities = updatedCaps,
                clearLastError = false
            )
        }
    }

    fun setControlMode(mode: VideoControlMode) {
        synchronized(this) {
            val current = _controlState.value.requestedSettings
            val nextRequested = if (mode == VideoControlMode.AUTO) {
                current.copy(
                    controlMode = VideoControlMode.AUTO,
                    manualIso = null,
                    manualShutterNs = null,
                    manualFocusDiopters = null,
                    aeLocked = false,
                    afLocked = false
                )
            } else {
                current.copy(controlMode = VideoControlMode.PRO)
            }
            recomputeAndApplyLocked(
                requested = nextRequested,
                capabilities = _capabilities.value,
                clearLastError = true
            )
        }
    }

    fun setManualIso(iso: Int?) {
        synchronized(this) {
            val current = _controlState.value.requestedSettings
            val nextMode = if (iso != null) VideoControlMode.PRO else current.controlMode
            val nextAeLock = if (iso != null) false else current.aeLocked
            recomputeAndApplyLocked(
                requested = current.copy(
                    controlMode = nextMode,
                    manualIso = iso,
                    aeLocked = nextAeLock
                ),
                capabilities = _capabilities.value,
                clearLastError = true
            )
        }
    }

    fun setManualShutterNs(shutterNs: Long?) {
        synchronized(this) {
            val current = _controlState.value.requestedSettings
            val nextMode = if (shutterNs != null) VideoControlMode.PRO else current.controlMode
            val nextAeLock = if (shutterNs != null) false else current.aeLocked
            recomputeAndApplyLocked(
                requested = current.copy(
                    controlMode = nextMode,
                    manualShutterNs = shutterNs,
                    aeLocked = nextAeLock
                ),
                capabilities = _capabilities.value,
                clearLastError = true
            )
        }
    }

    fun setManualFocusDiopters(diopters: Float?) {
        synchronized(this) {
            val current = _controlState.value.requestedSettings
            val nextMode = if (diopters != null) VideoControlMode.PRO else current.controlMode
            val nextAfLock = if (diopters != null) false else current.afLocked
            recomputeAndApplyLocked(
                requested = current.copy(
                    controlMode = nextMode,
                    manualFocusDiopters = diopters,
                    afLocked = nextAfLock
                ),
                capabilities = _capabilities.value,
                clearLastError = true
            )
        }
    }

    fun setWhiteBalance(mode: VideoProWhiteBalanceMode) {
        synchronized(this) {
            val current = _controlState.value.requestedSettings
            recomputeAndApplyLocked(
                requested = current.copy(whiteBalance = mode),
                capabilities = _capabilities.value,
                clearLastError = true
            )
        }
    }

    fun setAeLocked(locked: Boolean) {
        synchronized(this) {
            val current = _controlState.value.requestedSettings
            val nextRequested = if (locked) {
                current.copy(
                    controlMode = VideoControlMode.PRO,
                    manualIso = null,
                    manualShutterNs = null,
                    aeLocked = true
                )
            } else {
                current.copy(aeLocked = false)
            }
            recomputeAndApplyLocked(
                requested = nextRequested,
                capabilities = _capabilities.value,
                clearLastError = true
            )
        }
    }

    fun setAfLocked(locked: Boolean) {
        synchronized(this) {
            val current = _controlState.value.requestedSettings
            val nextRequested = if (locked) {
                current.copy(
                    controlMode = VideoControlMode.PRO,
                    manualFocusDiopters = null,
                    afLocked = true
                )
            } else {
                current.copy(afLocked = false)
            }
            recomputeAndApplyLocked(
                requested = nextRequested,
                capabilities = _capabilities.value,
                clearLastError = true
            )
        }
    }

    fun resetToAuto() {
        synchronized(this) {
            recomputeAndApplyLocked(
                requested = VideoProSettings(),
                capabilities = _capabilities.value,
                clearLastError = true
            )
        }
    }

    fun applySettings(settings: VideoProSettings) {
        synchronized(this) {
            recomputeAndApplyLocked(
                requested = settings,
                capabilities = _capabilities.value,
                clearLastError = true
            )
        }
    }

    fun bindCamera(camera: Camera) {
        synchronized(this) {
            boundCamera = camera
            val currentRequest = _controlState.value.lastCaptureRequest
                ?: buildUnifiedCaptureRequest(
                    settings = _controlState.value.requestedSettings,
                    capabilities = _capabilities.value,
                    meteredIso = telemetryTracker.latestMeteredIso(),
                    meteredExposureNs = telemetryTracker.latestMeteredExposureNs()
                ).first
            applyCaptureRequestLocked(camera, currentRequest)
        }
    }

    fun unbindCamera() {
        synchronized(this) {
            applySequence.incrementAndGet()
            boundCamera = null
            telemetryTracker.reset()
            _telemetry.value = VideoProTelemetrySnapshot()
            _controlState.value = _controlState.value.copy(isApplying = false)
        }
    }

    fun release() {
        synchronized(this) {
            applySequence.incrementAndGet()
            val cam = boundCamera
            boundCamera = null
            hasReceivedCapabilities = false
            if (cam != null) {
                runCatching {
                    val safeAuto = buildUnifiedCaptureRequest(
                        settings = VideoProSettings(),
                        capabilities = _capabilities.value,
                        meteredIso = null,
                        meteredExposureNs = null
                    ).first
                    applyCaptureOptionsBestEffort(cam, safeAuto)
                }
            }
            telemetryTracker.reset()
            _capabilities.value = VideoProCapabilities()
            _telemetry.value = VideoProTelemetrySnapshot()
            _controlState.value = VideoProControlState()
        }
    }

    fun shouldTriggerAutoFocusOnTap(): Boolean {
        val state = _controlState.value
        val req = state.lastCaptureRequest
        if (req != null && req.isManualFocusRequested) return false
        if (state.effectiveSettings.controlMode == VideoControlMode.PRO && state.effectiveSettings.afLocked) {
            return false
        }
        return true
    }

    fun shouldTriggerAutoExposureOnTap(): Boolean {
        val state = _controlState.value
        val req = state.lastCaptureRequest
        if (req != null && req.isManualExposureRequested) return false
        if (state.effectiveSettings.controlMode == VideoControlMode.PRO && state.effectiveSettings.aeLocked) {
            return false
        }
        return true
    }

    fun onCaptureCompleted(result: TotalCaptureResult, elapsedRealtimeMs: Long) {
        val snapshot = VideoProTelemetryExtractor.fromTotalCaptureResult(result, elapsedRealtimeMs)
        onCaptureResultSnapshot(snapshot)
    }

    /**
     * Pure-JVM entry point for CaptureResult snapshots — safe in unit tests.
     */
    fun onCaptureResultSnapshot(snapshot: VideoCaptureResultSnapshot) {
        val activeReq = _controlState.value.lastCaptureRequest
        val updated = telemetryTracker.processCaptureResult(snapshot, activeReq)
        if (updated != null) {
            _telemetry.value = updated
        }
    }

    /**
     * Handles unexpected Camera2 hardware apply failure by reverting cleanly to AUTO.
     * Also usable in unit tests to verify deterministic fallback recovery.
     */
    fun handleApplyFailure(errorMessage: String?) {
        synchronized(this) {
            val caps = _capabilities.value
            val fallbackSettings = VideoProSettings(
                controlMode = VideoControlMode.AUTO,
                whiteBalance = _controlState.value.effectiveSettings.whiteBalance
            )
            val (fallbackReq, _) = buildUnifiedCaptureRequest(
                settings = fallbackSettings,
                capabilities = caps,
                meteredIso = telemetryTracker.latestMeteredIso(),
                meteredExposureNs = telemetryTracker.latestMeteredExposureNs()
            )
            val reason = errorMessage?.takeIf { it.isNotBlank() }
                ?: "Manual camera settings could not be applied on this device. Reverted to Auto."
            _controlState.value = VideoProControlState(
                capabilities = caps,
                requestedSettings = fallbackSettings,
                effectiveSettings = fallbackReq.effectiveSettings,
                lastCaptureRequest = fallbackReq,
                status = VideoProControlStatus.FALLBACK_AUTO,
                isApplying = false,
                statusNotices = listOf(reason),
                lastErrorNotice = reason,
                didFallbackToAuto = true
            )
            boundCamera?.let { cam ->
                runCatching { applyCaptureOptionsBestEffort(cam, fallbackReq) }
            }
        }
    }

    private fun recomputeAndApplyLocked(
        requested: VideoProSettings,
        capabilities: VideoProCapabilities,
        clearLastError: Boolean
    ) {
        val cam = boundCamera
        if (!hasReceivedCapabilities && cam == null) {
            // Safe AUTO defaults before initial hardware probe completes, while preserving requestedSettings
            _controlState.value = VideoProControlState(
                capabilities = capabilities,
                requestedSettings = requested,
                effectiveSettings = VideoProSettings(),
                lastCaptureRequest = null,
                status = VideoProControlStatus.AUTO,
                isApplying = false,
                statusNotices = emptyList(),
                lastErrorNotice = if (clearLastError) null else _controlState.value.lastErrorNotice,
                didFallbackToAuto = false
            )
            return
        }
        val (request, revalidation) = buildUnifiedCaptureRequest(
            settings = requested,
            capabilities = capabilities,
            meteredIso = telemetryTracker.latestMeteredIso(),
            meteredExposureNs = telemetryTracker.latestMeteredExposureNs()
        )
        val status = when {
            request.effectiveSettings.controlMode == VideoControlMode.AUTO -> VideoProControlStatus.AUTO
            revalidation.hadAdjustment -> VideoProControlStatus.PRO_PARTIAL_FALLBACK
            else -> VideoProControlStatus.PRO_ACTIVE
        }
        _controlState.value = VideoProControlState(
            capabilities = capabilities,
            requestedSettings = requested,
            effectiveSettings = request.effectiveSettings,
            lastCaptureRequest = request,
            status = status,
            isApplying = cam != null,
            statusNotices = revalidation.notices,
            lastErrorNotice = if (clearLastError) null else _controlState.value.lastErrorNotice,
            didFallbackToAuto = false
        )
        if (cam != null) {
            applyCaptureRequestLocked(cam, request)
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyCaptureRequestLocked(
        camera: Camera,
        request: VideoProCaptureRequest
    ) {
        val seq = applySequence.incrementAndGet()
        try {
            val options = toCaptureRequestOptions(request)
            val future = Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(options)
            future.addListener({
                try {
                    future.get()
                    synchronized(this) {
                        if (applySequence.get() == seq) {
                            _controlState.value = _controlState.value.copy(isApplying = false)
                        }
                    }
                } catch (e: Exception) {
                    val cause = e.cause ?: e
                    if (cause is CameraControl.OperationCanceledException ||
                        cause is java.util.concurrent.CancellationException
                    ) {
                        return@addListener
                    }
                    Log.w(logTag, "Camera2CameraControl rejected Video Pro options; falling back to Auto", cause)
                    if (applySequence.get() == seq) {
                        handleApplyFailure("Hardware rejected manual video parameter. Reverted to Auto.")
                    }
                }
            }, directExecutor)
        } catch (e: Exception) {
            Log.w(logTag, "Synchronous failure applying Video Pro CaptureRequestOptions", e)
            handleApplyFailure("Manual video settings could not be applied. Reverted to Auto.")
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyCaptureOptionsBestEffort(
        camera: Camera,
        request: VideoProCaptureRequest
    ) {
        val options = toCaptureRequestOptions(request)
        Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(options)
    }

    companion object {
        /**
         * Pure-JVM unified request builder guaranteeing that:
         * - AE_MODE_OFF always supplies BOTH SENSOR_SENSITIVITY and SENSOR_EXPOSURE_TIME
         * - SENSOR_EXPOSURE_TIME is bounded by capabilities.maxExposureTimeForFpsNs
         * - Manual Focus sets AF_MODE_OFF + LENS_FOCUS_DISTANCE
         * - Auto Video Focus restores CONTINUOUS_VIDEO (or device fallback)
         * - AWB mode is always included so sibling options never clear white balance
         * - CONTROL_VIDEO_STABILIZATION_MODE is NEVER written here
         */
        fun buildUnifiedCaptureRequest(
            settings: VideoProSettings,
            capabilities: VideoProCapabilities,
            meteredIso: Int?,
            meteredExposureNs: Long?
        ): Pair<VideoProCaptureRequest, VideoProRevalidationResult> {
            val revalidation = VideoProCapabilityResolver.revalidateSettings(
                settings = settings,
                capabilities = capabilities
            )
            val effective = revalidation.validatedSettings

            val manualPair = if (effective.controlMode == VideoControlMode.PRO) {
                VideoProCapabilityResolver.computeEffectiveManualExposurePair(
                    manualIso = effective.manualIso,
                    manualShutterNs = effective.manualShutterNs,
                    meteredIso = meteredIso,
                    meteredShutterNs = meteredExposureNs,
                    capabilities = capabilities
                )
            } else {
                null
            }

            val aeMode = if (manualPair != null) {
                CaptureRequest.CONTROL_AE_MODE_OFF
            } else {
                CaptureRequest.CONTROL_AE_MODE_ON
            }

            val aeLock = aeMode != CaptureRequest.CONTROL_AE_MODE_OFF &&
                effective.controlMode == VideoControlMode.PRO &&
                effective.aeLocked &&
                capabilities.isAeLockSupported

            val manualFocus = effective.controlMode == VideoControlMode.PRO &&
                effective.manualFocusDiopters != null &&
                capabilities.isManualFocusSupported

            val afMode = when {
                manualFocus -> CaptureRequest.CONTROL_AF_MODE_OFF
                effective.controlMode == VideoControlMode.PRO &&
                    effective.afLocked &&
                    capabilities.isAfLockSupported &&
                    capabilities.availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_AUTO) ->
                    CaptureRequest.CONTROL_AF_MODE_AUTO
                else -> capabilities.preferredAutoAfMode
            }

            val request = VideoProCaptureRequest(
                controlMode = effective.controlMode,
                aeMode = aeMode,
                sensorSensitivity = manualPair?.iso,
                sensorExposureTimeNs = manualPair?.shutterNs,
                isIsoAutoAssisted = manualPair?.isIsoAutoAssisted == true,
                isShutterAutoAssisted = manualPair?.isShutterAutoAssisted == true,
                aeLock = aeLock,
                afMode = afMode,
                lensFocusDistance = if (manualFocus) effective.manualFocusDiopters else null,
                awbMode = effective.whiteBalance.camera2AwbMode,
                requestedSettings = settings,
                effectiveSettings = effective
            )
            return request to revalidation
        }

        /**
         * Translates a unified [VideoProCaptureRequest] into Android CameraX [CaptureRequestOptions].
         * Does NOT overwrite CONTROL_VIDEO_STABILIZATION_MODE or CONTROL_AE_TARGET_FPS_RANGE.
         */
        @OptIn(ExperimentalCamera2Interop::class)
        fun toCaptureRequestOptions(request: VideoProCaptureRequest): CaptureRequestOptions {
            val builder = CaptureRequestOptions.Builder()
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, request.awbMode)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, request.aeMode)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, request.aeLock)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, request.afMode)

            if (request.aeMode == CaptureRequest.CONTROL_AE_MODE_OFF) {
                request.sensorSensitivity?.let { iso ->
                    builder.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
                }
                request.sensorExposureTimeNs?.let { expNs ->
                    builder.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, expNs)
                }
            }

            if (request.afMode == CaptureRequest.CONTROL_AF_MODE_OFF) {
                request.lensFocusDistance?.let { diopters ->
                    builder.setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, diopters)
                }
            }

            return builder.build()
        }
    }
}
