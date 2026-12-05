package com.alaminitbd.onecreatorsoft.ui.camera

import android.hardware.camera2.CaptureRequest

/**
 * Photo Mode control level: standard Auto or DSLR-style Pro manual controls.
 */
enum class PhotoControlMode {
    AUTO,
    PRO;

    companion object {
        fun fromName(raw: String?): PhotoControlMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
        }
    }
}

enum class Camera2HardwareLevel(val label: String) {
    LEGACY("LEGACY"),
    LIMITED("LIMITED"),
    FULL("FULL"),
    LEVEL_3("LEVEL_3"),
    EXTERNAL("EXTERNAL"),
    UNKNOWN("UNKNOWN")
}

/**
 * White Balance presets supported by Photo Mode Pro controls, mapped directly
 * to Android Camera2 CaptureRequest.CONTROL_AWB_MODE_* constants.
 */
enum class PhotoWhiteBalanceMode(
    val labelKey: String,
    val fallbackLabel: String,
    val camera2AwbMode: Int
) {
    AUTO("wb_auto", "Auto", CaptureRequest.CONTROL_AWB_MODE_AUTO),
    DAYLIGHT("wb_daylight", "Daylight", CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT),
    CLOUDY("wb_cloudy", "Cloudy", CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
    SHADE("wb_shade", "Shade", CaptureRequest.CONTROL_AWB_MODE_SHADE),
    TUNGSTEN("wb_tungsten", "Tungsten", CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT),
    FLUORESCENT("wb_fluorescent", "Fluorescent", CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT),
    WARM_FLUORESCENT("wb_warm_fluorescent", "Warm Fluorescent", CaptureRequest.CONTROL_AWB_MODE_WARM_FLUORESCENT),
    TWILIGHT("wb_twilight", "Twilight", CaptureRequest.CONTROL_AWB_MODE_TWILIGHT);

    companion object {
        fun fromName(raw: String?): PhotoWhiteBalanceMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
        }
    }
}

/**
 * Hardware-probed Camera2 capabilities for the currently active Photo lens.
 * Populated strictly from CameraCharacteristics — never inferred from marketing specs.
 */
data class PhotoProCapabilities(
    val lensFacing: CameraLensFacing = CameraLensFacing.BACK,
    val hardwareLevel: Camera2HardwareLevel = Camera2HardwareLevel.UNKNOWN,
    val hasManualSensorCapability: Boolean = false,
    val hasManualPostProcessingCapability: Boolean = false,
    val hasRawCapability: Boolean = false,
    val isoRange: IntRange? = null,
    val exposureTimeRangeNs: LongRange? = null,
    val minFocusDistanceDiopters: Float = 0f,
    val hyperfocalDistanceDiopters: Float = 0f,
    val availableAfModes: Set<Int> = emptySet(),
    val availableAeModes: Set<Int> = emptySet(),
    val availableAwbModes: Set<Int> = emptySet(),
    val supportedWhiteBalanceModes: List<PhotoWhiteBalanceMode> = listOf(PhotoWhiteBalanceMode.AUTO),
    val isAeLockSupported: Boolean = false,
    val isAfLockSupported: Boolean = false,
    val isManualIsoSupported: Boolean = false,
    val isManualShutterSupported: Boolean = false,
    val isManualFocusSupported: Boolean = false,
    val isKelvinManualWbSupported: Boolean = false,
    val focalLengthsMm: List<Float> = emptyList(),
    val maxDigitalZoom: Float = 1.0f
)

/**
 * Persisted Pro Mode preferences stored under separate CAM_PHOTO_PRO_* DataStore keys.
 * Null manual values represent Auto for that parameter.
 */
data class PhotoProSettings(
    val controlMode: PhotoControlMode = PhotoControlMode.AUTO,
    val manualIso: Int? = null,
    val manualShutterNs: Long? = null,
    val manualFocusDiopters: Float? = null,
    val whiteBalance: PhotoWhiteBalanceMode = PhotoWhiteBalanceMode.AUTO,
    val aeLocked: Boolean = false,
    val afLocked: Boolean = false
)

/**
 * Live sensor telemetry & hardware confirmation parsed from Camera2 TotalCaptureResult.
 */
data class PhotoSensorTelemetry(
    val appliedIso: Int? = null,
    val appliedExposureTimeNs: Long? = null,
    val appliedFocusDiopters: Float? = null,
    val appliedAeMode: Int? = null,
    val appliedAeLocked: Boolean = false,
    val appliedAfMode: Int? = null,
    val appliedAfState: Int? = null,
    val appliedAwbMode: Int? = null,
    val isManualExposureConfirmed: Boolean = false,
    val isManualFocusConfirmed: Boolean = false
)
