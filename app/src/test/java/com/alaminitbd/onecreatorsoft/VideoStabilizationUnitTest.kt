package com.alaminitbd.onecreatorsoft

import android.hardware.camera2.CameraMetadata
import com.alaminitbd.onecreatorsoft.camera.HardwareStabilizationSupport
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationResolver
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationStatus
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoStabilizationUnitTest {

    @Test
    fun `OIS and EIS capabilities remain strictly separated and OIS is never user toggleable`() {
        val oisOnlyCaps = VideoStabilizationResolver.buildCapabilities(
            cameraXStabilizationSupported = false,
            camera2OisModes = intArrayOf(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON),
            camera2VideoStabModes = intArrayOf(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF),
            probeSucceeded = true
        )

        assertEquals(HardwareStabilizationSupport.SUPPORTED, oisOnlyCaps.oisHardwareStatus)
        assertEquals(HardwareStabilizationSupport.UNSUPPORTED, oisOnlyCaps.eisHardwareStatus)
        assertFalse(oisOnlyCaps.oisIsUserToggleable)
        assertFalse(oisOnlyCaps.isUserControlSupported)

        val resolved = VideoStabilizationResolver.resolveState(
            requestedType = VideoStabilizationType.ELECTRONIC,
            capabilities = oisOnlyCaps
        )
        assertEquals(VideoStabilizationType.OFF, resolved.selectedType)
        assertEquals(VideoStabilizationStatus.UNSUPPORTED, resolved.effectiveStatus)
        assertEquals(listOf(VideoStabilizationType.OFF), resolved.selectableTypes)
        assertEquals("video_stab_unsupported_reset_notice", resolved.noticeKey)
    }

    @Test
    fun `stabilization state machine distinguishes AVAILABLE SELECTED CONFIGURED and CONFIRMED`() {
        val caps = VideoStabilizationResolver.buildCapabilities(
            cameraXStabilizationSupported = true,
            camera2OisModes = intArrayOf(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF),
            camera2VideoStabModes = intArrayOf(
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF,
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
            ),
            probeSucceeded = true
        )

        assertTrue(caps.isUserControlSupported)

        // 1) OFF -> AVAILABLE
        val availableState = VideoStabilizationResolver.resolveState(
            requestedType = VideoStabilizationType.OFF,
            capabilities = caps
        )
        assertEquals(VideoStabilizationStatus.AVAILABLE, availableState.effectiveStatus)
        assertFalse(availableState.shouldEnableCameraXStabilization)

        // 2) ELECTRONIC requested before VideoCapture bind -> SELECTED
        val selectedState = VideoStabilizationResolver.resolveState(
            requestedType = VideoStabilizationType.ELECTRONIC,
            capabilities = caps,
            isVideoCaptureBound = false,
            isVideoCaptureStabilizationEnabled = null
        )
        assertEquals(VideoStabilizationStatus.SELECTED, selectedState.effectiveStatus)
        assertTrue(selectedState.shouldEnableCameraXStabilization)

        // 3) VideoCapture bound with isVideoStabilizationEnabled=true but no CaptureResult yet -> CONFIGURED
        val configuredState = VideoStabilizationResolver.resolveState(
            requestedType = VideoStabilizationType.ELECTRONIC,
            capabilities = caps,
            isVideoCaptureBound = true,
            isVideoCaptureStabilizationEnabled = true,
            observedCaptureResultVideoMode = null
        )
        assertEquals(VideoStabilizationStatus.CONFIGURED, configuredState.effectiveStatus)
        assertEquals("ELECTRONIC_CONFIGURED_UNCONFIRMED", configuredState.metadataStabilizationSummary)

        // 4) CaptureResult explicitly reports mode OFF -> stays CONFIGURED (never falsely CONFIRMED)
        val unconfirmedResultState = VideoStabilizationResolver.resolveState(
            requestedType = VideoStabilizationType.ELECTRONIC,
            capabilities = caps,
            isVideoCaptureBound = true,
            isVideoCaptureStabilizationEnabled = true,
            observedCaptureResultVideoMode = CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF
        )
        assertEquals(VideoStabilizationStatus.CONFIGURED, unconfirmedResultState.effectiveStatus)

        // 5) CaptureResult confirms mode ON -> CONFIRMED
        val confirmedState = VideoStabilizationResolver.resolveState(
            requestedType = VideoStabilizationType.ELECTRONIC,
            capabilities = caps,
            isVideoCaptureBound = true,
            isVideoCaptureStabilizationEnabled = true,
            observedCaptureResultVideoMode = CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
        )
        assertEquals(VideoStabilizationStatus.CONFIRMED, confirmedState.effectiveStatus)
        assertEquals("ELECTRONIC_CONFIRMED", confirmedState.metadataStabilizationSummary)
    }

    @Test
    fun `requesting OPTICAL directly falls back safely to OFF with system-managed notice`() {
        val caps = VideoStabilizationResolver.buildCapabilities(
            cameraXStabilizationSupported = true,
            camera2OisModes = intArrayOf(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON),
            camera2VideoStabModes = intArrayOf(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON),
            probeSucceeded = true
        )

        val state = VideoStabilizationResolver.resolveState(
            requestedType = VideoStabilizationType.OPTICAL,
            capabilities = caps
        )
        assertEquals(VideoStabilizationType.OFF, state.selectedType)
        assertEquals(VideoStabilizationStatus.AVAILABLE, state.effectiveStatus)
        assertEquals("video_stab_ois_system_managed_notice", state.noticeKey)
    }

    @Test
    fun `failed capability probe reports UNKNOWN without guessing stabilization`() {
        val unknownCaps = VideoStabilizationResolver.buildCapabilities(
            cameraXStabilizationSupported = null,
            camera2OisModes = null,
            camera2VideoStabModes = null,
            probeSucceeded = false
        )
        val state = VideoStabilizationResolver.resolveState(
            requestedType = VideoStabilizationType.AUTO,
            capabilities = unknownCaps
        )
        assertEquals(VideoStabilizationStatus.UNKNOWN, state.effectiveStatus)
        assertEquals(VideoStabilizationType.OFF, state.selectedType)
        assertNull(state.noticeKey)
    }
}
