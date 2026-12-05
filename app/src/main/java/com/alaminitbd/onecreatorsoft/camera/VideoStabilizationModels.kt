package com.alaminitbd.onecreatorsoft.camera

import android.hardware.camera2.CameraMetadata

/**
 * Video stabilization modes tracked by Camera Studio.
 * Note: OPTICAL is hardware-managed and never independently user-toggled via CameraX VideoCapture.
 */
enum class VideoStabilizationType {
    OFF,
    OPTICAL,
    ELECTRONIC,
    AUTO;

    companion object {
        fun fromName(raw: String?): VideoStabilizationType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OFF
        }
    }
}

/**
 * Honest state machine separating availability, user selection, VideoCapture configuration,
 * and CaptureResult confirmation.
 */
enum class VideoStabilizationStatus {
    UNSUPPORTED,
    AVAILABLE,
    SELECTED,
    CONFIGURED,
    CONFIRMED,
    UNKNOWN
}

enum class HardwareStabilizationSupport {
    SUPPORTED,
    UNSUPPORTED,
    UNKNOWN
}

/**
 * Hardware-probed stabilization capability summary separating OIS and EIS/CameraX control.
 */
data class VideoStabilizationCapabilities(
    val oisHardwareStatus: HardwareStabilizationSupport = HardwareStabilizationSupport.UNKNOWN,
    val eisHardwareStatus: HardwareStabilizationSupport = HardwareStabilizationSupport.UNKNOWN,
    val isCameraXStabilizationSupported: Boolean? = null,
    val supportsPreviewStabilizationMode: Boolean = false,
    val oisIsUserToggleable: Boolean = false,
    val probeSucceeded: Boolean = false
) {
    val isUserControlSupported: Boolean
        get() = probeSucceeded &&
            isCameraXStabilizationSupported == true &&
            eisHardwareStatus != HardwareStabilizationSupport.UNSUPPORTED
}

/**
 * Effective stabilization state exposed to Camera Studio UI, ViewModel, and VideoMetadataBuilder.
 */
data class VideoStabilizationState(
    val capabilities: VideoStabilizationCapabilities = VideoStabilizationCapabilities(),
    val requestedType: VideoStabilizationType = VideoStabilizationType.OFF,
    val selectedType: VideoStabilizationType = VideoStabilizationType.OFF,
    val effectiveStatus: VideoStabilizationStatus = VideoStabilizationStatus.UNKNOWN,
    val isCameraXControlSupported: Boolean = false,
    val selectableTypes: List<VideoStabilizationType> = listOf(VideoStabilizationType.OFF),
    val isVideoCaptureConfigured: Boolean = false,
    val observedCaptureResultVideoMode: Int? = null,
    val observedCaptureResultOisMode: Int? = null,
    val noticeKey: String? = null
) {
    val shouldEnableCameraXStabilization: Boolean
        get() = isCameraXControlSupported &&
            (selectedType == VideoStabilizationType.ELECTRONIC || selectedType == VideoStabilizationType.AUTO)

    val metadataStabilizationSummary: String
        get() = when (effectiveStatus) {
            VideoStabilizationStatus.CONFIRMED -> "${selectedType.name}_CONFIRMED"
            VideoStabilizationStatus.CONFIGURED -> "${selectedType.name}_CONFIGURED_UNCONFIRMED"
            VideoStabilizationStatus.SELECTED -> "${selectedType.name}_SELECTED"
            VideoStabilizationStatus.AVAILABLE -> "OFF"
            VideoStabilizationStatus.UNSUPPORTED -> "UNSUPPORTED"
            VideoStabilizationStatus.UNKNOWN -> VideoCaptureMetadata.VALUE_UNKNOWN
        }
}

object VideoStabilizationResolver {

    // Match android.hardware.camera2.CameraMetadata integer constants for pure-JVM testability
    private const val OIS_MODE_ON = CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON // 1
    private const val VIDEO_STAB_MODE_OFF = CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF // 0
    private const val VIDEO_STAB_MODE_ON = CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON // 1
    private const val VIDEO_STAB_MODE_PREVIEW = 2 // CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION (API 33+)

    fun buildCapabilities(
        cameraXStabilizationSupported: Boolean?,
        camera2OisModes: IntArray?,
        camera2VideoStabModes: IntArray?,
        probeSucceeded: Boolean
    ): VideoStabilizationCapabilities {
        if (!probeSucceeded) {
            return VideoStabilizationCapabilities(
                oisHardwareStatus = HardwareStabilizationSupport.UNKNOWN,
                eisHardwareStatus = HardwareStabilizationSupport.UNKNOWN,
                isCameraXStabilizationSupported = null,
                supportsPreviewStabilizationMode = false,
                oisIsUserToggleable = false,
                probeSucceeded = false
            )
        }

        val oisStatus = when {
            camera2OisModes == null -> HardwareStabilizationSupport.UNKNOWN
            camera2OisModes.any { it == OIS_MODE_ON } -> HardwareStabilizationSupport.SUPPORTED
            else -> HardwareStabilizationSupport.UNSUPPORTED
        }

        val eisStatus = when {
            camera2VideoStabModes == null -> {
                if (cameraXStabilizationSupported == true) {
                    HardwareStabilizationSupport.UNKNOWN
                } else if (cameraXStabilizationSupported == false) {
                    HardwareStabilizationSupport.UNSUPPORTED
                } else {
                    HardwareStabilizationSupport.UNKNOWN
                }
            }
            camera2VideoStabModes.any { it == VIDEO_STAB_MODE_ON || it == VIDEO_STAB_MODE_PREVIEW } ->
                HardwareStabilizationSupport.SUPPORTED
            else -> HardwareStabilizationSupport.UNSUPPORTED
        }

        val previewStabSupported = camera2VideoStabModes?.any { it == VIDEO_STAB_MODE_PREVIEW } == true

        return VideoStabilizationCapabilities(
            oisHardwareStatus = oisStatus,
            eisHardwareStatus = eisStatus,
            isCameraXStabilizationSupported = cameraXStabilizationSupported,
            supportsPreviewStabilizationMode = previewStabSupported,
            oisIsUserToggleable = false,
            probeSucceeded = true
        )
    }

    fun resolveState(
        requestedType: VideoStabilizationType,
        capabilities: VideoStabilizationCapabilities,
        isVideoCaptureBound: Boolean = false,
        isVideoCaptureStabilizationEnabled: Boolean? = null,
        observedCaptureResultVideoMode: Int? = null,
        observedCaptureResultOisMode: Int? = null
    ): VideoStabilizationState {
        if (!capabilities.probeSucceeded) {
            return VideoStabilizationState(
                capabilities = capabilities,
                requestedType = requestedType,
                selectedType = VideoStabilizationType.OFF,
                effectiveStatus = VideoStabilizationStatus.UNKNOWN,
                isCameraXControlSupported = false,
                selectableTypes = listOf(VideoStabilizationType.OFF),
                isVideoCaptureConfigured = false,
                observedCaptureResultVideoMode = observedCaptureResultVideoMode,
                observedCaptureResultOisMode = observedCaptureResultOisMode
            )
        }

        val controlSupported = capabilities.isUserControlSupported
        val selectable = if (controlSupported) {
            listOf(
                VideoStabilizationType.OFF,
                VideoStabilizationType.ELECTRONIC,
                VideoStabilizationType.AUTO
            )
        } else {
            listOf(VideoStabilizationType.OFF)
        }

        if (!controlSupported) {
            val resetNotice = if (requestedType != VideoStabilizationType.OFF) {
                "video_stab_unsupported_reset_notice"
            } else null
            return VideoStabilizationState(
                capabilities = capabilities,
                requestedType = requestedType,
                selectedType = VideoStabilizationType.OFF,
                effectiveStatus = VideoStabilizationStatus.UNSUPPORTED,
                isCameraXControlSupported = false,
                selectableTypes = selectable,
                isVideoCaptureConfigured = false,
                observedCaptureResultVideoMode = observedCaptureResultVideoMode,
                observedCaptureResultOisMode = observedCaptureResultOisMode,
                noticeKey = resetNotice
            )
        }

        // CameraX VideoCapture cannot toggle hardware OIS independently
        if (requestedType == VideoStabilizationType.OPTICAL) {
            return VideoStabilizationState(
                capabilities = capabilities,
                requestedType = requestedType,
                selectedType = VideoStabilizationType.OFF,
                effectiveStatus = VideoStabilizationStatus.AVAILABLE,
                isCameraXControlSupported = true,
                selectableTypes = selectable,
                isVideoCaptureConfigured = false,
                observedCaptureResultVideoMode = observedCaptureResultVideoMode,
                observedCaptureResultOisMode = observedCaptureResultOisMode,
                noticeKey = "video_stab_ois_system_managed_notice"
            )
        }

        if (requestedType == VideoStabilizationType.OFF) {
            return VideoStabilizationState(
                capabilities = capabilities,
                requestedType = requestedType,
                selectedType = VideoStabilizationType.OFF,
                effectiveStatus = VideoStabilizationStatus.AVAILABLE,
                isCameraXControlSupported = true,
                selectableTypes = selectable,
                isVideoCaptureConfigured = isVideoCaptureBound && isVideoCaptureStabilizationEnabled == false,
                observedCaptureResultVideoMode = observedCaptureResultVideoMode,
                observedCaptureResultOisMode = observedCaptureResultOisMode
            )
        }

        val configuredOk = isVideoCaptureBound && isVideoCaptureStabilizationEnabled == true
        val confirmedByCaptureResult = configuredOk &&
            observedCaptureResultVideoMode != null &&
            observedCaptureResultVideoMode != VIDEO_STAB_MODE_OFF

        val status = when {
            confirmedByCaptureResult -> VideoStabilizationStatus.CONFIRMED
            configuredOk -> VideoStabilizationStatus.CONFIGURED
            else -> VideoStabilizationStatus.SELECTED
        }

        return VideoStabilizationState(
            capabilities = capabilities,
            requestedType = requestedType,
            selectedType = requestedType,
            effectiveStatus = status,
            isCameraXControlSupported = true,
            selectableTypes = selectable,
            isVideoCaptureConfigured = configuredOk,
            observedCaptureResultVideoMode = observedCaptureResultVideoMode,
            observedCaptureResultOisMode = observedCaptureResultOisMode
        )
    }
}
