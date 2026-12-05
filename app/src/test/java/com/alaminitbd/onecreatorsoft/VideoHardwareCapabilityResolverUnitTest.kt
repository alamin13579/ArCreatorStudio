package com.alaminitbd.onecreatorsoft

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import com.alaminitbd.onecreatorsoft.camera.Camera2TenBitProfile
import com.alaminitbd.onecreatorsoft.camera.CameraXDynamicRangeType
import com.alaminitbd.onecreatorsoft.camera.HardwareStabilizationSupport
import com.alaminitbd.onecreatorsoft.camera.VideoCaptureMetadata
import com.alaminitbd.onecreatorsoft.camera.VideoFpsRangeSpec
import com.alaminitbd.onecreatorsoft.camera.VideoHardwareCapabilityResolver
import com.alaminitbd.onecreatorsoft.camera.VideoMetadataSerializer
import com.alaminitbd.onecreatorsoft.camera.VideoOutputSize
import com.alaminitbd.onecreatorsoft.camera.VideoQualityProfileSpec
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.camera.Camera2HardwareLevel
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.CameraQuality
import com.alaminitbd.onecreatorsoft.ui.camera.CameraStudioViewModel
import com.alaminitbd.onecreatorsoft.ui.camera.FrameRate
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoFlashMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoHardwareCapabilityResolverUnitTest {

    @Test
    fun `maps Camera2 hardware levels and extracts focal orientation and output size max fps`() {
        val fullCaps = VideoHardwareCapabilityResolver.buildFromInputs(
            cameraId = "0",
            lensFacing = CameraLensFacing.BACK,
            hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL,
            focalLengthsMm = floatArrayOf(4.25f, 4.25f, -1f),
            sensorOrientationDegrees = 90,
            physicalCameraIds = listOf("2", "3", "2"),
            supportedQualities = listOf(CameraQuality.UHD_4K, CameraQuality.FHD_1080P, CameraQuality.HD_720P),
            qualityProfiles = mapOf(
                CameraQuality.FHD_1080P to VideoQualityProfileSpec(CameraQuality.FHD_1080P, 1920, 1080, 30, 16_000_000, 8)
            ),
            fpsRanges = listOf(VideoFpsRangeSpec(15, 30), VideoFpsRangeSpec(30, 30), VideoFpsRangeSpec(60, 60)),
            outputSizes = listOf(
                VideoOutputSize(3840, 2160, 33_333_333L), // ~30 fps
                VideoOutputSize(1920, 1080, 16_666_667L)  // ~60 fps
            ),
            cameraXStabilizationSupported = true,
            camera2OisModes = intArrayOf(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON),
            camera2VideoStabModes = intArrayOf(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON),
            sdkInt = 34,
            cameraXDynamicRangeTypes = setOf(CameraXDynamicRangeType.SDR, CameraXDynamicRangeType.HLG10),
            camera2HasTenBitCapability = true,
            camera2TenBitProfiles = setOf(Camera2TenBitProfile.HLG10),
            probeSucceeded = true
        )

        assertEquals("0", fullCaps.cameraId)
        assertEquals(CameraLensFacing.BACK, fullCaps.lensFacing)
        assertEquals(Camera2HardwareLevel.FULL, fullCaps.hardwareLevel)
        assertEquals(listOf(4.25f), fullCaps.focalLengthsMm)
        assertEquals(90, fullCaps.sensorOrientationDegrees)
        assertEquals(listOf("2", "3"), fullCaps.physicalCameraIds)
        assertEquals(listOf(FrameRate.FPS_60, FrameRate.FPS_30, FrameRate.FPS_24), fullCaps.supportedFrameRates)
        assertEquals(30, fullCaps.supportedOutputSizes[0].maxFrameRate)
        assertEquals(60, fullCaps.supportedOutputSizes[1].maxFrameRate)
        assertEquals(HardwareStabilizationSupport.SUPPORTED, fullCaps.stabilizationCapabilities.oisHardwareStatus)
        assertEquals(HardwareStabilizationSupport.SUPPORTED, fullCaps.stabilizationCapabilities.eisHardwareStatus)
        assertTrue(fullCaps.recordingLimitations.contains("LIMIT_HDR_PROFILE_ONLY_SDR_ACTIVE"))
        assertTrue(fullCaps.capabilityProbeSucceeded)
    }

    @Test
    fun `legacy and failed probes report truthful limitations without fabricating capabilities`() {
        val legacyCaps = VideoHardwareCapabilityResolver.buildFromInputs(
            cameraId = "1",
            lensFacing = CameraLensFacing.FRONT,
            hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY,
            focalLengthsMm = null,
            sensorOrientationDegrees = 270,
            physicalCameraIds = emptyList(),
            supportedQualities = listOf(CameraQuality.HD_720P),
            qualityProfiles = emptyMap(),
            fpsRanges = listOf(VideoFpsRangeSpec(15, 30)),
            outputSizes = emptyList(),
            cameraXStabilizationSupported = false,
            camera2OisModes = intArrayOf(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF),
            camera2VideoStabModes = intArrayOf(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF),
            sdkInt = 28,
            cameraXDynamicRangeTypes = setOf(CameraXDynamicRangeType.SDR),
            camera2HasTenBitCapability = false,
            camera2TenBitProfiles = emptySet(),
            probeSucceeded = true
        )

        assertEquals(Camera2HardwareLevel.LEGACY, legacyCaps.hardwareLevel)
        assertTrue(legacyCaps.recordingLimitations.contains("LIMIT_LEGACY_CAMERA2"))
        assertTrue(legacyCaps.recordingLimitations.contains("LIMIT_NO_4K_UHD"))
        assertTrue(legacyCaps.recordingLimitations.contains("LIMIT_NO_60FPS"))
        assertTrue(legacyCaps.recordingLimitations.contains("LIMIT_NO_EIS_CONTROL"))

        val failedProbe = VideoHardwareCapabilityResolver.buildFromInputs(
            cameraId = null,
            lensFacing = CameraLensFacing.BACK,
            hardwareLevelRaw = null,
            focalLengthsMm = null,
            sensorOrientationDegrees = null,
            physicalCameraIds = emptyList(),
            supportedQualities = emptyList(),
            qualityProfiles = emptyMap(),
            fpsRanges = emptyList(),
            outputSizes = emptyList(),
            cameraXStabilizationSupported = null,
            camera2OisModes = null,
            camera2VideoStabModes = null,
            sdkInt = 34,
            cameraXDynamicRangeTypes = null,
            camera2HasTenBitCapability = null,
            camera2TenBitProfiles = null,
            probeSucceeded = false
        )

        assertFalse(failedProbe.capabilityProbeSucceeded)
        assertEquals(Camera2HardwareLevel.UNKNOWN, failedProbe.hardwareLevel)
        assertEquals(listOf("LIMIT_PROBE_UNAVAILABLE"), failedProbe.recordingLimitations)
    }

    @Test
    fun `stabilization preference key is isolated from Photo and Teleprompter keys`() {
        assertEquals("cam_video_stabilization_mode", PreferencesManager.CAM_VIDEO_STABILIZATION_MODE_KEY.name)
        val videoStabKey = PreferencesManager.CAM_VIDEO_STABILIZATION_MODE_KEY.name
        val photoKeys = setOf(
            PreferencesManager.CAM_PHOTO_LENS_FACING_KEY.name,
            PreferencesManager.CAM_PHOTO_FLASH_MODE_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_MODE_KEY.name
        )
        val srKeys = setOf(
            PreferencesManager.SR_RESOLUTION_KEY.name,
            PreferencesManager.SR_FPS_KEY.name,
            PreferencesManager.SR_BITRATE_KEY.name
        )
        assertFalse(photoKeys.contains(videoStabKey))
        assertFalse(srKeys.contains(videoStabKey))

        val vm = CameraStudioViewModel()
        assertEquals(VideoStabilizationType.OFF, vm.uiState.value.videoSettings.stabilizationType)
        vm.setVideoStabilizationType(VideoStabilizationType.ELECTRONIC)
        assertEquals(VideoStabilizationType.ELECTRONIC, vm.uiState.value.videoSettings.stabilizationType)
        assertEquals(PhotoFlashMode.AUTO, vm.uiState.value.photoSettings.flashMode)
    }

    @Test
    fun `all Phase 04C localization keys are populated across all five languages`() {
        val phase04cKeys = listOf(
            "video_stab_title",
            "video_stab_off",
            "video_stab_electronic",
            "video_stab_auto",
            "video_stab_optical_label",
            "video_stab_status_unsupported",
            "video_stab_status_available",
            "video_stab_status_selected",
            "video_stab_status_configured",
            "video_stab_status_confirmed",
            "video_stab_status_unknown",
            "video_stab_ois_system_managed",
            "video_stab_ois_system_managed_notice",
            "video_stab_unsupported_reset_notice",
            "video_hw_caps_button",
            "video_hw_caps_title",
            "video_hw_camera_id",
            "video_hw_level",
            "video_hw_focal_length",
            "video_hw_sensor_orientation",
            "video_hw_ois_label",
            "video_hw_eis_label",
            "video_hw_supported",
            "video_hw_unsupported",
            "video_hw_unknown",
            "video_dr_section_title",
            "video_dr_active_profile",
            "video_dr_hdr_not_implemented",
            "video_compat_section_title",
            "video_compat_unverified",
            "video_compat_stab_note",
            "video_compat_no_silent_downgrade",
            "video_hw_limitations_title",
            "video_limit_probe_unavailable",
            "video_limit_legacy_camera2",
            "video_limit_no_4k_uhd",
            "video_limit_no_60fps",
            "video_limit_no_eis_control",
            "video_limit_hdr_profile_only"
        )

        AppLanguage.entries.forEach { lang ->
            phase04cKeys.forEach { key ->
                val value = Strings.get(lang, key)
                assertTrue("Blank translation for '$key' in ${lang.name}", value.isNotBlank())
                assertNotEquals("Missing translation for '$key' in ${lang.name}", key, value)
            }
        }
    }
}
