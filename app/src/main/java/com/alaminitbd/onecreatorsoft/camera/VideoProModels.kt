package com.alaminitbd.onecreatorsoft.camera

import android.hardware.camera2.CaptureRequest
import com.alaminitbd.onecreatorsoft.ui.camera.Camera2HardwareLevel
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.WhiteBalanceMode

/**
 * Video exposure/focus/WB control mode inside Camera Studio Video Mode.
 */
enum class VideoControlMode {
    AUTO,
    PRO;

    companion object {
        fun fromName(raw: String?): VideoControlMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
        }
    }
}

/**
 * Hardware capability verification status — never guessed or fabricated.
 */
enum class VideoProSupportStatus {
    SUPPORTED,
    UNSUPPORTED,
    UNKNOWN
}

/**
 * White Balance presets supported by Camera2 CONTROL_AWB_MODE_* for Video Pro.
 * Manual Kelvin temperature has no portable Camera2 capture key and is explicitly unsupported.
 */
enum class VideoProWhiteBalanceMode(
    val labelKey: String,
    val fallbackLabel: String,
    val camera2AwbMode: Int
) {
    AUTO("wb_auto", "Auto", CaptureRequest.CONTROL_AWB_MODE_AUTO),
    DAYLIGHT("wb_daylight", "Daylight", CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT),
    CLOUDY("wb_cloudy", "Cloudy", CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
    SHADE("wb_shade", "Shade", CaptureRequest.CONTROL_AWB_MODE_SHADE),
    INCANDESCENT("wb_tungsten", "Incandescent", CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT),
    FLUORESCENT("wb_fluorescent", "Fluorescent", CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT),
    WARM_FLUORESCENT("wb_warm_fluorescent", "Warm Fluorescent", CaptureRequest.CONTROL_AWB_MODE_WARM_FLUORESCENT);

    companion object {
        fun fromName(raw: String?): VideoProWhiteBalanceMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
        }

        fun fromWhiteBalanceMode(mode: WhiteBalanceMode): VideoProWhiteBalanceMode = when (mode) {
            WhiteBalanceMode.AUTO -> AUTO
            WhiteBalanceMode.DAYLIGHT -> DAYLIGHT
            WhiteBalanceMode.CLOUDY -> CLOUDY
            WhiteBalanceMode.TUNGSTEN -> INCANDESCENT
            WhiteBalanceMode.FLUORESCENT -> FLUORESCENT
        }

        fun toWhiteBalanceMode(mode: VideoProWhiteBalanceMode): WhiteBalanceMode = when (mode) {
            AUTO -> WhiteBalanceMode.AUTO
            DAYLIGHT -> WhiteBalanceMode.DAYLIGHT
            CLOUDY, SHADE -> WhiteBalanceMode.CLOUDY
            INCANDESCENT -> WhiteBalanceMode.TUNGSTEN
            FLUORESCENT, WARM_FLUORESCENT -> WhiteBalanceMode.FLUORESCENT
        }
    }
}

/**
 * Runtime operational state of Video Pro manual controls.
 */
enum class VideoProControlStatus {
    AUTO,
    PRO_ACTIVE,
    PRO_PARTIAL_FALLBACK,
    FALLBACK_AUTO
}

/**
 * CaptureResult hardware confirmation status for live telemetry.
 */
enum class VideoProTelemetryConfirmStatus {
    UNKNOWN,
    AUTO,
    REQUESTED_PENDING,
    CONFIRMED,
    MISMATCH
}

/**
 * Hardware-probed Camera2 video manual control capabilities for one camera lens at the active FPS.
 * Populated strictly from CameraCharacteristics — never fabricated on LEGACY or failed probes.
 */
data class VideoProCapabilities(
    val lensFacing: CameraLensFacing = CameraLensFacing.BACK,
    val cameraId: String? = null,
    val hardwareLevel: Camera2HardwareLevel = Camera2HardwareLevel.UNKNOWN,
    val probeSucceeded: Boolean = false,
    val hasManualSensorCapability: Boolean = false,
    val isoSupport: VideoProSupportStatus = VideoProSupportStatus.UNKNOWN,
    val isoRange: IntRange? = null,
    val shutterSupport: VideoProSupportStatus = VideoProSupportStatus.UNKNOWN,
    val hardwareExposureTimeRangeNs: LongRange? = null,
    val activeFrameRateFps: Int = 30,
    val maxExposureTimeForFpsNs: Long = 33_333_333L,
    val effectiveExposureTimeRangeNs: LongRange? = null,
    val supportedShutterPresetsNs: List<Long> = emptyList(),
    val manualFocusSupport: VideoProSupportStatus = VideoProSupportStatus.UNKNOWN,
    val isFixedFocus: Boolean = false,
    val minFocusDistanceDiopters: Float = 0f,
    val hyperfocalDistanceDiopters: Float = 0f,
    val whiteBalanceSupport: VideoProSupportStatus = VideoProSupportStatus.UNKNOWN,
    val availableAwbModes: Set<Int> = emptySet(),
    val supportedWhiteBalanceModes: List<VideoProWhiteBalanceMode> = listOf(VideoProWhiteBalanceMode.AUTO),
    val isKelvinManualWbSupported: Boolean = false,
    val kelvinManualWbUnavailableReason: String =
        "Manual Kelvin white balance is unavailable in this recording pipeline.",
    val aeLockSupport: VideoProSupportStatus = VideoProSupportStatus.UNKNOWN,
    val afLockSupport: VideoProSupportStatus = VideoProSupportStatus.UNKNOWN,
    val availableAeModes: Set<Int> = emptySet(),
    val availableAfModes: Set<Int> = emptySet(),
    val preferredAutoAfMode: Int = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
    val limitationCodes: List<String> = emptyList(),
    val focalLengthsMm: List<Float> = emptyList()
) {
    val isManualIsoSupported: Boolean
        get() = isoSupport == VideoProSupportStatus.SUPPORTED && isoRange != null

    val isManualShutterSupported: Boolean
        get() = shutterSupport == VideoProSupportStatus.SUPPORTED && effectiveExposureTimeRangeNs != null

    val isManualFocusSupported: Boolean
        get() = manualFocusSupport == VideoProSupportStatus.SUPPORTED && minFocusDistanceDiopters > 0f

    val isAeLockSupported: Boolean
        get() = aeLockSupport == VideoProSupportStatus.SUPPORTED

    val isAfLockSupported: Boolean
        get() = afLockSupport == VideoProSupportStatus.SUPPORTED

    val isAnyProControlSupported: Boolean
        get() = isManualIsoSupported ||
            isManualShutterSupported ||
            isManualFocusSupported ||
            supportedWhiteBalanceModes.size > 1 ||
            isAeLockSupported ||
            isAfLockSupported
}

/**
 * Requested Video Pro control settings. Null manual parameters represent Auto for that axis.
 */
data class VideoProSettings(
    val controlMode: VideoControlMode = VideoControlMode.AUTO,
    val manualIso: Int? = null,
    val manualShutterNs: Long? = null,
    val manualFocusDiopters: Float? = null,
    val whiteBalance: VideoProWhiteBalanceMode = VideoProWhiteBalanceMode.AUTO,
    val aeLocked: Boolean = false,
    val afLocked: Boolean = false
) {
    fun hasAnyManualOverride(): Boolean =
        manualIso != null ||
            manualShutterNs != null ||
            manualFocusDiopters != null ||
            whiteBalance != VideoProWhiteBalanceMode.AUTO ||
            aeLocked ||
            afLocked
}

/**
 * Complete unified Camera2 capture request payload for Preview + VideoCapture session control.
 * Every control axis is represented together so changing one option never overwrites sibling options.
 * Never overrides CONTROL_VIDEO_STABILIZATION_MODE or CONTROL_AE_TARGET_FPS_RANGE.
 */
data class VideoProCaptureRequest(
    val controlMode: VideoControlMode = VideoControlMode.AUTO,
    val aeMode: Int = CaptureRequest.CONTROL_AE_MODE_ON,
    val sensorSensitivity: Int? = null,
    val sensorExposureTimeNs: Long? = null,
    val isIsoAutoAssisted: Boolean = false,
    val isShutterAutoAssisted: Boolean = false,
    val aeLock: Boolean = false,
    val afMode: Int = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
    val lensFocusDistance: Float? = null,
    val awbMode: Int = CaptureRequest.CONTROL_AWB_MODE_AUTO,
    val requestedSettings: VideoProSettings = VideoProSettings(),
    val effectiveSettings: VideoProSettings = VideoProSettings()
) {
    val isManualExposureRequested: Boolean
        get() = aeMode == CaptureRequest.CONTROL_AE_MODE_OFF

    val isManualFocusRequested: Boolean
        get() = afMode == CaptureRequest.CONTROL_AF_MODE_OFF && lensFocusDistance != null
}

/**
 * Live sensor telemetry & CaptureResult confirmation snapshot emitted at throttled intervals.
 */
data class VideoProTelemetrySnapshot(
    val observedAtElapsedMs: Long = 0L,
    val frameNumber: Long? = null,
    val observedIso: Int? = null,
    val observedExposureTimeNs: Long? = null,
    val observedFocusDiopters: Float? = null,
    val observedAeMode: Int? = null,
    val observedAeState: Int? = null,
    val observedAeLocked: Boolean? = null,
    val observedAfMode: Int? = null,
    val observedAfState: Int? = null,
    val observedAwbMode: Int? = null,
    val observedVideoStabilizationMode: Int? = null,
    val isoConfirmStatus: VideoProTelemetryConfirmStatus = VideoProTelemetryConfirmStatus.UNKNOWN,
    val shutterConfirmStatus: VideoProTelemetryConfirmStatus = VideoProTelemetryConfirmStatus.UNKNOWN,
    val focusConfirmStatus: VideoProTelemetryConfirmStatus = VideoProTelemetryConfirmStatus.UNKNOWN,
    val aeLockConfirmStatus: VideoProTelemetryConfirmStatus = VideoProTelemetryConfirmStatus.UNKNOWN,
    val afLockConfirmStatus: VideoProTelemetryConfirmStatus = VideoProTelemetryConfirmStatus.UNKNOWN,
    val whiteBalanceConfirmStatus: VideoProTelemetryConfirmStatus = VideoProTelemetryConfirmStatus.UNKNOWN,
    val lastValidMeteredIso: Int? = null,
    val lastValidMeteredExposureNs: Long? = null,
    val hasReceivedAnyResult: Boolean = false
)

/**
 * Observable controller state combining probed capabilities, requested vs effective settings,
 * the active unified CaptureRequest snapshot, and any safety notices / fallback markers.
 */
data class VideoProControlState(
    val capabilities: VideoProCapabilities = VideoProCapabilities(),
    val requestedSettings: VideoProSettings = VideoProSettings(),
    val effectiveSettings: VideoProSettings = VideoProSettings(),
    val lastCaptureRequest: VideoProCaptureRequest? = null,
    val status: VideoProControlStatus = VideoProControlStatus.AUTO,
    val isApplying: Boolean = false,
    val statusNotices: List<String> = emptyList(),
    val lastErrorNotice: String? = null,
    val didFallbackToAuto: Boolean = false
)
