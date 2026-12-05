package com.alaminitbd.onecreatorsoft.camera

import android.hardware.camera2.CameraCharacteristics
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.DynamicRange
import androidx.camera.video.Quality
import androidx.camera.video.Recorder
import com.alaminitbd.onecreatorsoft.ui.camera.Camera2HardwareLevel
import com.alaminitbd.onecreatorsoft.ui.camera.CameraCapabilityResolver
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.CameraQuality
import com.alaminitbd.onecreatorsoft.ui.camera.FrameRate
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoProCapabilityResolver
import kotlin.math.roundToInt

/**
 * Pure-JVM FPS range wrapper avoiding Android Range dependency in unit tests.
 */
data class VideoFpsRangeSpec(
    val lower: Int,
    val upper: Int
)

/**
 * Pure-JVM output size and optional hardware min-frame-duration probe.
 */
data class VideoOutputSize(
    val width: Int,
    val height: Int,
    val minFrameDurationNs: Long? = null
) {
    val maxFrameRate: Int?
        get() = minFrameDurationNs?.takeIf { it > 0L }?.let { ns ->
            (1_000_000_000.0 / ns.toDouble()).roundToInt().takeIf { it in 1..1000 }
        }
}

/**
 * Pure-JVM CameraX EncoderProfiles / VideoProfileProxy snapshot for one Quality tier.
 */
data class VideoQualityProfileSpec(
    val quality: CameraQuality,
    val width: Int,
    val height: Int,
    val defaultFrameRate: Int? = null,
    val bitrate: Int? = null,
    val bitDepth: Int? = null
)

/**
 * Complete per-camera hardware capability snapshot for the currently selected lens.
 * Strictly read-only hardware truth — never fabricates unsupported capabilities or enables multi-lens switching.
 */
data class VideoHardwareCapabilities(
    val cameraId: String? = null,
    val lensFacing: CameraLensFacing = CameraLensFacing.BACK,
    val hardwareLevel: Camera2HardwareLevel = Camera2HardwareLevel.UNKNOWN,
    val focalLengthsMm: List<Float> = emptyList(),
    val sensorOrientationDegrees: Int? = null,
    val physicalCameraIds: List<String> = emptyList(),
    val supportedQualities: List<CameraQuality> = emptyList(),
    val qualityProfiles: Map<CameraQuality, VideoQualityProfileSpec> = emptyMap(),
    val supportedFpsRanges: List<VideoFpsRangeSpec> = emptyList(),
    val supportedFrameRates: List<FrameRate> = listOf(FrameRate.FPS_30),
    val supportedOutputSizes: List<VideoOutputSize> = emptyList(),
    val highSpeedFpsRangesBySize: Map<String, List<VideoFpsRangeSpec>> = emptyMap(),
    val stabilizationCapabilities: VideoStabilizationCapabilities = VideoStabilizationCapabilities(),
    val dynamicRangeCapabilities: VideoDynamicRangeCapabilities = VideoDynamicRangeCapabilities(),
    val recordingLimitations: List<String> = emptyList(),
    val capabilityProbeSucceeded: Boolean = false,
    val probedAtElapsedMs: Long = 0L
)

object VideoHardwareCapabilityResolver {
    private const val TAG = "VideoHwCapResolver"

    /**
     * Pure-JVM builder usable in unit tests without CameraProvider or CameraCharacteristics.
     */
    fun buildFromInputs(
        cameraId: String?,
        lensFacing: CameraLensFacing,
        hardwareLevelRaw: Int?,
        focalLengthsMm: FloatArray?,
        sensorOrientationDegrees: Int?,
        physicalCameraIds: List<String>,
        supportedQualities: List<CameraQuality>,
        qualityProfiles: Map<CameraQuality, VideoQualityProfileSpec>,
        fpsRanges: List<VideoFpsRangeSpec>,
        outputSizes: List<VideoOutputSize>,
        highSpeedFpsRangesBySize: Map<String, List<VideoFpsRangeSpec>> = emptyMap(),
        cameraXStabilizationSupported: Boolean?,
        camera2OisModes: IntArray?,
        camera2VideoStabModes: IntArray?,
        sdkInt: Int,
        cameraXDynamicRangeTypes: Set<CameraXDynamicRangeType>?,
        camera2HasTenBitCapability: Boolean?,
        camera2TenBitProfiles: Set<Camera2TenBitProfile>?,
        probeSucceeded: Boolean,
        probedAtElapsedMs: Long = 0L
    ): VideoHardwareCapabilities {
        val hwLevel = PhotoProCapabilityResolver.mapHardwareLevel(hardwareLevelRaw)
        val stabCaps = VideoStabilizationResolver.buildCapabilities(
            cameraXStabilizationSupported = cameraXStabilizationSupported,
            camera2OisModes = camera2OisModes,
            camera2VideoStabModes = camera2VideoStabModes,
            probeSucceeded = probeSucceeded
        )
        val drCaps = VideoDynamicRangeResolver.resolve(
            sdkInt = sdkInt,
            cameraXSupportedTypes = cameraXDynamicRangeTypes,
            camera2HasTenBitCapability = camera2HasTenBitCapability,
            camera2TenBitProfiles = camera2TenBitProfiles,
            probeSucceeded = probeSucceeded
        )

        val detectedFps = detectSupportedFrameRatesFromSpecs(fpsRanges)
        val limitations = buildRecordingLimitations(
            hardwareLevel = hwLevel,
            supportedQualities = supportedQualities,
            supportedFrameRates = detectedFps,
            stabilizationCapabilities = stabCaps,
            dynamicRangeCapabilities = drCaps,
            probeSucceeded = probeSucceeded
        )

        return VideoHardwareCapabilities(
            cameraId = cameraId?.takeIf { it.isNotBlank() },
            lensFacing = lensFacing,
            hardwareLevel = hwLevel,
            focalLengthsMm = focalLengthsMm?.filter { it > 0f }?.distinct() ?: emptyList(),
            sensorOrientationDegrees = sensorOrientationDegrees,
            physicalCameraIds = physicalCameraIds.distinct().sorted(),
            supportedQualities = supportedQualities,
            qualityProfiles = qualityProfiles,
            supportedFpsRanges = fpsRanges,
            supportedFrameRates = detectedFps,
            supportedOutputSizes = outputSizes,
            highSpeedFpsRangesBySize = highSpeedFpsRangesBySize,
            stabilizationCapabilities = stabCaps,
            dynamicRangeCapabilities = drCaps,
            recordingLimitations = limitations,
            capabilityProbeSucceeded = probeSucceeded,
            probedAtElapsedMs = probedAtElapsedMs
        )
    }

    fun detectSupportedFrameRatesFromSpecs(fpsRanges: List<VideoFpsRangeSpec>): List<FrameRate> {
        if (fpsRanges.isEmpty()) return listOf(FrameRate.FPS_30)
        val detected = mutableListOf<FrameRate>()
        if (fpsRanges.any { it.upper >= 60 }) detected.add(FrameRate.FPS_60)
        if (fpsRanges.any { it.lower <= 30 && it.upper >= 30 }) detected.add(FrameRate.FPS_30)
        if (fpsRanges.any { it.lower <= 24 && it.upper >= 24 }) detected.add(FrameRate.FPS_24)
        return if (detected.isNotEmpty()) detected else listOf(FrameRate.FPS_30)
    }

    fun buildRecordingLimitations(
        hardwareLevel: Camera2HardwareLevel,
        supportedQualities: List<CameraQuality>,
        supportedFrameRates: List<FrameRate>,
        stabilizationCapabilities: VideoStabilizationCapabilities,
        dynamicRangeCapabilities: VideoDynamicRangeCapabilities,
        probeSucceeded: Boolean
    ): List<String> = buildList {
        if (!probeSucceeded) {
            add("LIMIT_PROBE_UNAVAILABLE")
            return@buildList
        }
        if (hardwareLevel == Camera2HardwareLevel.LEGACY) {
            add("LIMIT_LEGACY_CAMERA2")
        }
        if (!supportedQualities.contains(CameraQuality.UHD_4K)) {
            add("LIMIT_NO_4K_UHD")
        }
        if (!supportedFrameRates.contains(FrameRate.FPS_60)) {
            add("LIMIT_NO_60FPS")
        }
        if (!stabilizationCapabilities.isUserControlSupported) {
            add("LIMIT_NO_EIS_CONTROL")
        }
        if (dynamicRangeCapabilities.hasAnyHdrCapability && !dynamicRangeCapabilities.isHdrRecordingImplemented) {
            add("LIMIT_HDR_PROFILE_ONLY_SDR_ACTIVE")
        }
    }

    /**
     * Android CameraX + Camera2 interop capability probe for the active cameraInfo.
     * Safe for LEGACY devices and nullable characteristics; designed to run on a background thread.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    fun probeCameraCapabilities(
        cameraInfo: CameraInfo,
        lensFacing: CameraLensFacing
    ): VideoHardwareCapabilities {
        val elapsedNow = SystemClock.elapsedRealtime()
        var supportedQualities = emptyList<CameraQuality>()
        val qualityProfiles = mutableMapOf<CameraQuality, VideoQualityProfileSpec>()
        var cameraXStabSupported: Boolean? = null
        var cameraXDynamicRanges: Set<CameraXDynamicRangeType>? = null

        try {
            val videoCaps = Recorder.getVideoCapabilities(cameraInfo)
            val rawQualities = videoCaps.getSupportedQualities(DynamicRange.SDR)
            val mappedQualities = mutableListOf<CameraQuality>()
            if (rawQualities.contains(Quality.UHD)) mappedQualities.add(CameraQuality.UHD_4K)
            if (rawQualities.contains(Quality.FHD)) mappedQualities.add(CameraQuality.FHD_1080P)
            if (rawQualities.contains(Quality.HD)) mappedQualities.add(CameraQuality.HD_720P)
            if (rawQualities.contains(Quality.SD)) mappedQualities.add(CameraQuality.SD_480P)
            supportedQualities = mappedQualities

            val qualityPairings = listOf(
                CameraQuality.UHD_4K to Quality.UHD,
                CameraQuality.FHD_1080P to Quality.FHD,
                CameraQuality.HD_720P to Quality.HD,
                CameraQuality.SD_480P to Quality.SD
            )
            qualityPairings.forEach { (camQuality, cxQuality) ->
                if (mappedQualities.contains(camQuality)) {
                    runCatching {
                        val validated = videoCaps.getProfiles(cxQuality, DynamicRange.SDR)
                        val defaultVideo = validated?.defaultVideoProfile
                        if (defaultVideo != null) {
                            qualityProfiles[camQuality] = VideoQualityProfileSpec(
                                quality = camQuality,
                                width = defaultVideo.width,
                                height = defaultVideo.height,
                                defaultFrameRate = defaultVideo.frameRate.takeIf { it > 0 },
                                bitrate = defaultVideo.bitrate.takeIf { it > 0 },
                                bitDepth = defaultVideo.bitDepth.takeIf { it > 0 }
                            )
                        }
                    }
                }
            }

            cameraXStabSupported = runCatching { videoCaps.isStabilizationSupported() }.getOrNull()
            cameraXDynamicRanges = runCatching {
                VideoDynamicRangeResolver.mapCameraXDynamicRanges(videoCaps.getSupportedDynamicRanges())
            }.getOrNull()
        } catch (e: Exception) {
            Log.w(TAG, "CameraX VideoCapabilities probe partial/failed", e)
        }

        var cameraId: String? = null
        var hardwareLevelRaw: Int? = null
        var focalLengths: FloatArray? = null
        var sensorOrientation: Int? = null
        var physicalIds: List<String> = emptyList()
        var fpsRangeSpecs = emptyList<VideoFpsRangeSpec>()
        var outputSizes = emptyList<VideoOutputSize>()
        val highSpeedRanges = mutableMapOf<String, List<VideoFpsRangeSpec>>()
        var oisModes: IntArray? = null
        var videoStabModes: IntArray? = null
        var hasTenBitCap: Boolean? = null
        var tenBitProfiles: Set<Camera2TenBitProfile>? = null
        var camera2Succeeded = false

        try {
            val c2Info = Camera2CameraInfo.from(cameraInfo)
            cameraId = c2Info.cameraId
            hardwareLevelRaw = c2Info.getCameraCharacteristic(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
            focalLengths = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            sensorOrientation = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_ORIENTATION)
            oisModes = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
            videoStabModes = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)

            val rawFpsRanges = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            fpsRangeSpecs = rawFpsRanges?.map { VideoFpsRangeSpec(it.lower, it.upper) } ?: emptyList()

            val streamConfigMap = c2Info.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            if (streamConfigMap != null) {
                val sizes = runCatching { streamConfigMap.getOutputSizes(MediaRecorder::class.java) }.getOrNull()
                if (sizes != null) {
                    outputSizes = sizes.map { sz ->
                        val minDuration = runCatching {
                            streamConfigMap.getOutputMinFrameDuration(MediaRecorder::class.java, sz)
                        }.getOrNull()?.takeIf { it > 0L }
                        VideoOutputSize(
                            width = sz.width,
                            height = sz.height,
                            minFrameDurationNs = minDuration
                        )
                    }
                }
                val hsSizes = runCatching { streamConfigMap.highSpeedVideoSizes }.getOrNull()
                hsSizes?.forEach { sz ->
                    val ranges = runCatching { streamConfigMap.getHighSpeedVideoFpsRangesFor(sz) }.getOrNull()
                    if (ranges != null && ranges.isNotEmpty()) {
                        highSpeedRanges["${sz.width}x${sz.height}"] = ranges.map {
                            VideoFpsRangeSpec(it.lower, it.upper)
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val capabilities = c2Info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                val isLogicalMultiCam = capabilities?.contains(
                    CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA
                ) == true
                if (isLogicalMultiCam) {
                    // Camera2CameraInfo does not directly expose CameraCharacteristics.physicalCameraIds;
                    // check camera characteristics map safely only if available.
                    physicalIds = emptyList()
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val capabilities = c2Info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                hasTenBitCap = capabilities?.contains(
                    CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DYNAMIC_RANGE_TEN_BIT
                ) == true
                val profilesObj = c2Info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES)
                tenBitProfiles = VideoDynamicRangeResolver.mapCamera2ProfileFlags(profilesObj?.supportedProfiles)
            }

            camera2Succeeded = true
        } catch (e: Exception) {
            Log.w(TAG, "Camera2CameraInfo capability probe fallback", e)
        }

        val probeSucceeded = camera2Succeeded || supportedQualities.isNotEmpty() || cameraXStabSupported != null

        return buildFromInputs(
            cameraId = cameraId,
            lensFacing = lensFacing,
            hardwareLevelRaw = hardwareLevelRaw,
            focalLengthsMm = focalLengths,
            sensorOrientationDegrees = sensorOrientation,
            physicalCameraIds = physicalIds,
            supportedQualities = supportedQualities,
            qualityProfiles = qualityProfiles,
            fpsRanges = fpsRangeSpecs,
            outputSizes = outputSizes,
            highSpeedFpsRangesBySize = highSpeedRanges,
            cameraXStabilizationSupported = cameraXStabSupported,
            camera2OisModes = oisModes,
            camera2VideoStabModes = videoStabModes,
            sdkInt = Build.VERSION.SDK_INT,
            cameraXDynamicRangeTypes = cameraXDynamicRanges,
            camera2HasTenBitCapability = hasTenBitCap,
            camera2TenBitProfiles = tenBitProfiles,
            probeSucceeded = probeSucceeded,
            probedAtElapsedMs = elapsedNow
        )
    }

    /**
     * Converts pure [VideoFpsRangeSpec] back to Android [android.util.Range] when binding CameraX.
     */
    fun resolveTargetFpsRangeForEngine(
        desired: FrameRate,
        specs: List<VideoFpsRangeSpec>
    ) = CameraCapabilityResolver.resolveTargetFpsRange(
        desired = desired,
        availableFpsRanges = specs.map { android.util.Range(it.lower, it.upper) }
    )
}
