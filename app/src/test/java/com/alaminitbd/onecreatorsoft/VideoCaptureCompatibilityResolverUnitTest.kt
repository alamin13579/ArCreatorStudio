package com.alaminitbd.onecreatorsoft

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import com.alaminitbd.onecreatorsoft.camera.CameraXDynamicRangeType
import com.alaminitbd.onecreatorsoft.camera.CompatibilitySupportStatus
import com.alaminitbd.onecreatorsoft.camera.VideoCaptureCompatibilityResolver
import com.alaminitbd.onecreatorsoft.camera.VideoFpsRangeSpec
import com.alaminitbd.onecreatorsoft.camera.VideoHardwareCapabilityResolver
import com.alaminitbd.onecreatorsoft.camera.VideoOutputSize
import com.alaminitbd.onecreatorsoft.camera.VideoQualityProfileSpec
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.CameraQuality
import com.alaminitbd.onecreatorsoft.ui.camera.FrameRate
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoCaptureCompatibilityResolverUnitTest {

    @Test
    fun `never guesses 4K 60fps from independent lists without combined resolution or profile evidence`() {
        val caps = VideoHardwareCapabilityResolver.buildFromInputs(
            cameraId = "0",
            lensFacing = CameraLensFacing.BACK,
            hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL,
            focalLengthsMm = floatArrayOf(4.5f),
            sensorOrientationDegrees = 90,
            physicalCameraIds = emptyList(),
            supportedQualities = listOf(CameraQuality.UHD_4K, CameraQuality.FHD_1080P),
            qualityProfiles = mapOf(
                CameraQuality.UHD_4K to VideoQualityProfileSpec(CameraQuality.UHD_4K, 3840, 2160, defaultFrameRate = 30),
                CameraQuality.FHD_1080P to VideoQualityProfileSpec(CameraQuality.FHD_1080P, 1920, 1080, defaultFrameRate = 60)
            ),
            // Sensor advertises 60fps range globally, and minFrameDuration is missing for 4K
            fpsRanges = listOf(VideoFpsRangeSpec(24, 24), VideoFpsRangeSpec(30, 30), VideoFpsRangeSpec(60, 60)),
            outputSizes = listOf(
                VideoOutputSize(3840, 2160, minFrameDurationNs = null),
                VideoOutputSize(1920, 1080, minFrameDurationNs = 16_666_667L)
            ),
            cameraXStabilizationSupported = true,
            camera2OisModes = null,
            camera2VideoStabModes = intArrayOf(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON),
            sdkInt = 34,
            cameraXDynamicRangeTypes = setOf(CameraXDynamicRangeType.SDR),
            camera2HasTenBitCapability = false,
            camera2TenBitProfiles = emptySet(),
            probeSucceeded = true
        )

        val matrix = VideoCaptureCompatibilityResolver.buildMatrix(
            capabilities = caps,
            selectedQuality = CameraQuality.UHD_4K,
            selectedFrameRate = FrameRate.FPS_60,
            selectedStabilization = VideoStabilizationType.ELECTRONIC
        )

        // Active quality/FPS is NEVER silently downgraded
        assertEquals(CameraQuality.UHD_4K, matrix.activeQuality)
        assertEquals(FrameRate.FPS_60, matrix.activeFrameRate)

        // 4K@60 has no combined 60fps evidence -> UNKNOWN (must NOT fabricate SUPPORTED)
        assertEquals(CompatibilitySupportStatus.UNKNOWN, matrix.statusFor(CameraQuality.UHD_4K, FrameRate.FPS_60))
        // 4K@30 is supported via EncoderProfile
        assertEquals(CompatibilitySupportStatus.SUPPORTED, matrix.statusFor(CameraQuality.UHD_4K, FrameRate.FPS_30))
        // 1080p@60 has combined 60fps profile + 16.6ms duration -> SUPPORTED
        assertEquals(CompatibilitySupportStatus.SUPPORTED, matrix.statusFor(CameraQuality.FHD_1080P, FrameRate.FPS_60))
        // HD_720P not in supportedQualities -> UNSUPPORTED
        assertEquals(CompatibilitySupportStatus.UNSUPPORTED, matrix.statusFor(CameraQuality.HD_720P, FrameRate.FPS_30))

        // Stabilization compatibility at 4K/60fps is UNKNOWN; at 1080p@30 it is SUPPORTED
        assertEquals(
            CompatibilitySupportStatus.UNKNOWN,
            matrix.cellFor(CameraQuality.UHD_4K, FrameRate.FPS_60)?.stabilizationCompatibility
        )
        assertEquals(
            CompatibilitySupportStatus.SUPPORTED,
            matrix.cellFor(CameraQuality.FHD_1080P, FrameRate.FPS_30)?.stabilizationCompatibility
        )
    }

    @Test
    fun `marks 4K 60fps UNSUPPORTED when minFrameDuration caps 4K output at 30fps`() {
        val caps = VideoHardwareCapabilityResolver.buildFromInputs(
            cameraId = "0",
            lensFacing = CameraLensFacing.BACK,
            hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3,
            focalLengthsMm = floatArrayOf(5.0f),
            sensorOrientationDegrees = 90,
            physicalCameraIds = emptyList(),
            supportedQualities = listOf(CameraQuality.UHD_4K, CameraQuality.FHD_1080P),
            qualityProfiles = emptyMap(),
            fpsRanges = listOf(VideoFpsRangeSpec(30, 30), VideoFpsRangeSpec(60, 60)),
            outputSizes = listOf(
                VideoOutputSize(3840, 2160, minFrameDurationNs = 33_333_333L), // capped at 30fps
                VideoOutputSize(1920, 1080, minFrameDurationNs = 16_666_667L)  // allows 60fps
            ),
            cameraXStabilizationSupported = false,
            camera2OisModes = null,
            camera2VideoStabModes = null,
            sdkInt = 34,
            cameraXDynamicRangeTypes = setOf(CameraXDynamicRangeType.SDR),
            camera2HasTenBitCapability = false,
            camera2TenBitProfiles = emptySet(),
            probeSucceeded = true
        )

        val matrix = VideoCaptureCompatibilityResolver.buildMatrix(
            capabilities = caps,
            selectedQuality = CameraQuality.UHD_4K,
            selectedFrameRate = FrameRate.FPS_60,
            selectedStabilization = VideoStabilizationType.OFF
        )

        assertEquals(CompatibilitySupportStatus.UNSUPPORTED, matrix.statusFor(CameraQuality.UHD_4K, FrameRate.FPS_60))
        assertEquals(CompatibilitySupportStatus.SUPPORTED, matrix.statusFor(CameraQuality.UHD_4K, FrameRate.FPS_30))
        assertEquals(CompatibilitySupportStatus.SUPPORTED, matrix.statusFor(CameraQuality.FHD_1080P, FrameRate.FPS_60))
    }

    @Test
    fun `marks 4K 60fps SUPPORTED only when combined 4K 60fps hardware evidence exists`() {
        val caps = VideoHardwareCapabilityResolver.buildFromInputs(
            cameraId = "0",
            lensFacing = CameraLensFacing.BACK,
            hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3,
            focalLengthsMm = floatArrayOf(5.0f),
            sensorOrientationDegrees = 90,
            physicalCameraIds = emptyList(),
            supportedQualities = listOf(CameraQuality.UHD_4K),
            qualityProfiles = mapOf(
                CameraQuality.UHD_4K to VideoQualityProfileSpec(CameraQuality.UHD_4K, 3840, 2160, defaultFrameRate = 60)
            ),
            fpsRanges = listOf(VideoFpsRangeSpec(30, 30), VideoFpsRangeSpec(60, 60)),
            outputSizes = listOf(VideoOutputSize(3840, 2160, minFrameDurationNs = 16_666_667L)),
            cameraXStabilizationSupported = true,
            camera2OisModes = null,
            camera2VideoStabModes = intArrayOf(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON),
            sdkInt = 35,
            cameraXDynamicRangeTypes = setOf(CameraXDynamicRangeType.SDR),
            camera2HasTenBitCapability = false,
            camera2TenBitProfiles = emptySet(),
            probeSucceeded = true
        )

        val matrix = VideoCaptureCompatibilityResolver.buildMatrix(
            capabilities = caps,
            selectedQuality = CameraQuality.UHD_4K,
            selectedFrameRate = FrameRate.FPS_60,
            selectedStabilization = VideoStabilizationType.OFF
        )

        assertEquals(CompatibilitySupportStatus.SUPPORTED, matrix.statusFor(CameraQuality.UHD_4K, FrameRate.FPS_60))
    }
}
