package com.alaminitbd.onecreatorsoft.ui.camera

import androidx.camera.core.ImageCapture
import androidx.compose.ui.graphics.Color
import java.io.File

enum class CameraLensFacing {
    BACK, FRONT
}

enum class CameraQuality(val label: String, val height: Int) {
    UHD_4K("4K UHD (2160p)", 2160),
    FHD_1080P("1080p FHD", 1080),
    HD_720P("720p HD", 720),
    SD_480P("480p SD", 480);

    companion object {
        fun fromQualityString(str: String): CameraQuality {
            return entries.firstOrNull { it.name.equals(str, ignoreCase = true) } ?: FHD_1080P
        }
    }
}

enum class FrameRate(val fps: Int, val label: String) {
    FPS_60(60, "60 FPS"),
    FPS_30(30, "30 FPS"),
    FPS_24(24, "24 FPS")
}

enum class WhiteBalanceMode(
    val labelKey: String,
    val fallbackLabel: String,
    val camera2AwbMode: Int
) {
    AUTO("wb_auto", "Auto", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_AUTO),
    DAYLIGHT("wb_daylight", "Daylight", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT),
    CLOUDY("wb_cloudy", "Cloudy", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT),
    TUNGSTEN("wb_tungsten", "Tungsten", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT),
    FLUORESCENT("wb_fluorescent", "Fluorescent", android.hardware.camera2.CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT)
}

enum class FramingGuide(val label: String, val aspectRatio: Float) {
    NONE("Full Sensor", 0f),
    GUIDE_16_9("16:9 Landscape", 16f / 9f),
    GUIDE_9_16("9:16 Portrait", 9f / 16f),
    GUIDE_1_1("1:1 Square", 1f),
    GUIDE_4_5("4:5 Social", 4f / 5f)
}

enum class RecordingState {
    IDLE,
    COUNTDOWN,
    RECORDING,
    PAUSED,
    FINALIZING
}

data class TeleprompterConfig(
    val scrollSpeed: Float = 1.5f,
    val fontSizeSp: Int = 24,
    val textColor: Color = Color.White,
    val backgroundOpacity: Float = 0.65f,
    val textAlign: String = "center",
    val lineSpacingMultiplier: Float = 1.4f,
    val isMirrored: Boolean = false,
    val dockPosition: String = "center",
    val heightFraction: Float = 0.38f,
    val isVisible: Boolean = true,
    val showGuideLine: Boolean = true
)

data class RecordedVideoResult(
    val file: File,
    val uriString: String,
    val durationMs: Long,
    val fileSize: Long,
    val width: Int,
    val height: Int,
    val thumbnailUriString: String? = null,
    val codecMimeType: String? = null,
    val extractedFrameRate: Float? = null,
    val metadataJson: String? = null,
    val stopReasonName: String = "USER"
)

/**
 * Separate capture modes inside Camera Studio.
 * Photo and Video maintain completely independent CameraX use cases and settings.
 */
enum class CameraStudioMode {
    VIDEO,
    PHOTO
}

enum class PhotoAspectRatio(
    val label: String,
    val ratioValue: Float,
    val isNativeCameraXRatio: Boolean
) {
    RATIO_4_3("4:3", 4f / 3f, true),
    RATIO_16_9("16:9", 16f / 9f, true),
    RATIO_1_1("1:1", 1f, false),
    RATIO_4_5("4:5", 4f / 5f, false);

    companion object {
        fun fromName(raw: String?): PhotoAspectRatio {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: RATIO_4_3
        }
    }
}

enum class PhotoFlashMode(
    val labelKey: String,
    val fallbackLabel: String,
    val cameraXFlashMode: Int
) {
    AUTO("photo_flash_auto", "Auto", ImageCapture.FLASH_MODE_AUTO),
    ON("photo_flash_on", "On", ImageCapture.FLASH_MODE_ON),
    OFF("photo_flash_off", "Off", ImageCapture.FLASH_MODE_OFF);

    companion object {
        fun fromName(raw: String?): PhotoFlashMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
        }
    }
}

enum class PhotoTimerOption(
    val seconds: Int,
    val labelKey: String,
    val fallbackLabel: String
) {
    OFF(0, "photo_timer_off", "Off"),
    SEC_3(3, "photo_timer_3s", "3s"),
    SEC_5(5, "photo_timer_5s", "5s"),
    SEC_10(10, "photo_timer_10s", "10s");

    companion object {
        fun fromName(raw: String?): PhotoTimerOption {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OFF
        }
    }
}

enum class PhotoCaptureQuality(
    val labelKey: String,
    val fallbackLabel: String,
    val cameraXCaptureMode: Int,
    val jpegQuality: Int
) {
    MAX_QUALITY("photo_quality_max", "Max Quality", ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY, 95),
    BALANCED("photo_quality_balanced", "Fast Shutter", ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY, 90);

    companion object {
        fun fromName(raw: String?): PhotoCaptureQuality {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MAX_QUALITY
        }
    }
}

enum class PhotoSaveDestination(
    val labelKey: String,
    val fallbackLabel: String
) {
    PROJECT_ONLY("photo_dest_project", "Project Only"),
    PROJECT_AND_GALLERY("photo_dest_project_gallery", "Project + Gallery");

    companion object {
        fun fromName(raw: String?): PhotoSaveDestination {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PROJECT_ONLY
        }
    }
}

enum class PhotoOutputFormat(
    val label: String,
    val mimeType: String,
    val extension: String,
    val isPipelineSupported: Boolean
) {
    JPEG("JPEG", "image/jpeg", "jpg", true),
    RAW_DNG("RAW (DNG)", "image/x-adobe-dng", "dng", false),
    HEIC("HEIC", "image/heic", "heic", false);

    companion object {
        fun fromName(raw: String?): PhotoOutputFormat {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: JPEG
        }
    }
}

data class PhotoResolutionOption(
    val width: Int,
    val height: Int,
    val megapixelsLabel: String,
    val nativeAspectRatio: PhotoAspectRatio? = null
) {
    val key: String get() = "${width}x${height}"
    val displayLabel: String get() = "$megapixelsLabel (${width}×${height})"
}

enum class PhotoCaptureState {
    IDLE,
    COUNTDOWN,
    CAPTURING
}

data class CapturedPhotoResult(
    val file: File,
    val uriString: String,
    val fileSize: Long,
    val width: Int,
    val height: Int,
    val orientationDegrees: Int,
    val thumbnailUriString: String? = null,
    val aspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_4_3,
    val flashMode: PhotoFlashMode = PhotoFlashMode.AUTO,
    val format: PhotoOutputFormat = PhotoOutputFormat.JPEG,
    val exportedGalleryUri: String? = null,
    val controlMode: PhotoControlMode = PhotoControlMode.AUTO,
    val appliedIso: Int? = null,
    val appliedShutterNs: Long? = null,
    val appliedFocusDiopters: Float? = null,
    val appliedWhiteBalance: PhotoWhiteBalanceMode = PhotoWhiteBalanceMode.AUTO,
    val isManualCaptureConfirmed: Boolean = false
)

data class CameraVideoSettings(
    val lensFacing: CameraLensFacing = CameraLensFacing.BACK,
    val quality: CameraQuality = CameraQuality.FHD_1080P,
    val frameRate: FrameRate = FrameRate.FPS_30,
    val whiteBalance: WhiteBalanceMode = WhiteBalanceMode.AUTO,
    val framingGuide: FramingGuide = FramingGuide.NONE,
    val showGrid: Boolean = false,
    val isAudioEnabled: Boolean = true,
    val mirrorFrontCamera: Boolean = false,
    val autoExportToGallery: Boolean = false,
    val stabilizationType: com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType =
        com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType.OFF
)

/**
 * Independent Photo Capture settings persisted separately from CameraVideoSettings.
 */
data class CameraPhotoSettings(
    val lensFacing: CameraLensFacing = CameraLensFacing.BACK,
    val resolutionKey: String = "",
    val aspectRatio: PhotoAspectRatio = PhotoAspectRatio.RATIO_4_3,
    val flashMode: PhotoFlashMode = PhotoFlashMode.AUTO,
    val timer: PhotoTimerOption = PhotoTimerOption.OFF,
    val showGrid: Boolean = true,
    val framingGuide: FramingGuide = FramingGuide.NONE,
    val saveDestination: PhotoSaveDestination = PhotoSaveDestination.PROJECT_ONLY,
    val captureQuality: PhotoCaptureQuality = PhotoCaptureQuality.MAX_QUALITY,
    val outputFormat: PhotoOutputFormat = PhotoOutputFormat.JPEG
)

data class CameraStudioSettingsSnapshot(
    val activeMode: CameraStudioMode = CameraStudioMode.VIDEO,
    val videoSettings: CameraVideoSettings = CameraVideoSettings(),
    val photoSettings: CameraPhotoSettings = CameraPhotoSettings(),
    val proSettings: PhotoProSettings = PhotoProSettings(),
    val videoProSettings: com.alaminitbd.onecreatorsoft.camera.VideoProSettings =
        com.alaminitbd.onecreatorsoft.camera.VideoProSettings()
) {
    /**
     * Kept as an explicit alias for callers checking the separated photo boundary.
     */
    val photoSettingsBoundary: CameraPhotoSettings
        get() = photoSettings
}

/**
 * Immutable UI-ready projection of Video Pro state separating requested saved preferences,
 * effective capability-validated settings, pending apply status, and CaptureResult telemetry confirmation.
 */
data class VideoProUiState(
    val savedSettings: com.alaminitbd.onecreatorsoft.camera.VideoProSettings =
        com.alaminitbd.onecreatorsoft.camera.VideoProSettings(),
    val capabilities: com.alaminitbd.onecreatorsoft.camera.VideoProCapabilities =
        com.alaminitbd.onecreatorsoft.camera.VideoProCapabilities(),
    val effectiveSettings: com.alaminitbd.onecreatorsoft.camera.VideoProSettings =
        com.alaminitbd.onecreatorsoft.camera.VideoProSettings(),
    val controlStatus: com.alaminitbd.onecreatorsoft.camera.VideoProControlStatus =
        com.alaminitbd.onecreatorsoft.camera.VideoProControlStatus.AUTO,
    val isApplying: Boolean = false,
    val telemetry: com.alaminitbd.onecreatorsoft.camera.VideoProTelemetrySnapshot =
        com.alaminitbd.onecreatorsoft.camera.VideoProTelemetrySnapshot(),
    val statusNotices: List<String> = emptyList(),
    val lastErrorNotice: String? = null,
    val didFallbackToAuto: Boolean = false
) {
    val controlMode: com.alaminitbd.onecreatorsoft.camera.VideoControlMode
        get() = effectiveSettings.controlMode

    val requestedControlMode: com.alaminitbd.onecreatorsoft.camera.VideoControlMode
        get() = savedSettings.controlMode

    val currentLensContext: CameraLensFacing
        get() = capabilities.lensFacing

    val isCapabilityProbeCompleted: Boolean
        get() = capabilities.probeSucceeded

    val isAnyProControlSupported: Boolean
        get() = capabilities.isAnyProControlSupported

    val unsupportedReasonCodes: List<String>
        get() = capabilities.limitationCodes

    val isManualExposureConfirmed: Boolean
        get() = telemetry.isoConfirmStatus == com.alaminitbd.onecreatorsoft.camera.VideoProTelemetryConfirmStatus.CONFIRMED &&
            telemetry.shutterConfirmStatus == com.alaminitbd.onecreatorsoft.camera.VideoProTelemetryConfirmStatus.CONFIRMED

    val isManualFocusConfirmed: Boolean
        get() = telemetry.focusConfirmStatus == com.alaminitbd.onecreatorsoft.camera.VideoProTelemetryConfirmStatus.CONFIRMED
}

data class CameraStudioUiState(
    val settingsSnapshot: CameraStudioSettingsSnapshot = CameraStudioSettingsSnapshot(),
    val videoProControlState: com.alaminitbd.onecreatorsoft.camera.VideoProControlState =
        com.alaminitbd.onecreatorsoft.camera.VideoProControlState(),
    val videoProTelemetry: com.alaminitbd.onecreatorsoft.camera.VideoProTelemetrySnapshot =
        com.alaminitbd.onecreatorsoft.camera.VideoProTelemetrySnapshot(),
    val selectedProjectId: String? = null,
    val isCountingDown: Boolean = false,
    val countdownValue: Int = 0,
    val reviewResult: RecordedVideoResult? = null,
    val showDiscardConfirmation: Boolean = false,
    val photoReviewResult: CapturedPhotoResult? = null,
    val showPhotoDiscardConfirmation: Boolean = false,
    val lastCapturedPhotoThumbnailUri: String? = null,
    val isSavingMedia: Boolean = false,
    val isDefaultsLoaded: Boolean = false
) {
    val activeMode: CameraStudioMode
        get() = settingsSnapshot.activeMode

    val videoSettings: CameraVideoSettings
        get() = settingsSnapshot.videoSettings

    val photoSettings: CameraPhotoSettings
        get() = settingsSnapshot.photoSettings

    val proSettings: PhotoProSettings
        get() = settingsSnapshot.proSettings

    val videoProSettings: com.alaminitbd.onecreatorsoft.camera.VideoProSettings
        get() = settingsSnapshot.videoProSettings

    val videoProUi: VideoProUiState
        get() = VideoProUiState(
            savedSettings = settingsSnapshot.videoProSettings,
            capabilities = videoProControlState.capabilities,
            effectiveSettings = videoProControlState.effectiveSettings,
            controlStatus = videoProControlState.status,
            isApplying = videoProControlState.isApplying,
            telemetry = videoProTelemetry,
            statusNotices = videoProControlState.statusNotices,
            lastErrorNotice = videoProControlState.lastErrorNotice,
            didFallbackToAuto = videoProControlState.didFallbackToAuto
        )
}
