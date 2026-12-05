package com.alaminitbd.onecreatorsoft

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import com.alaminitbd.onecreatorsoft.camera.VideoCaptureResultSnapshot
import com.alaminitbd.onecreatorsoft.camera.VideoControlMode
import com.alaminitbd.onecreatorsoft.camera.VideoProCapabilityResolver
import com.alaminitbd.onecreatorsoft.camera.VideoProControlStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProController
import com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoProControllerUnitTest {

    private fun backFullCaps(fps: Int = 30) = VideoProCapabilityResolver.buildFromInputs(
        cameraId = "0",
        lensFacing = CameraLensFacing.BACK,
        hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL,
        availableCapabilities = intArrayOf(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR
        ),
        isoLower = 100,
        isoUpper = 3200,
        exposureNsLower = 100_000L,
        exposureNsUpper = 500_000_000L,
        minFocusDistanceDiopters = 10.0f,
        hyperfocalDistanceDiopters = 0.5f,
        availableAfModes = intArrayOf(
            CaptureRequest.CONTROL_AF_MODE_OFF,
            CaptureRequest.CONTROL_AF_MODE_AUTO,
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
        ),
        availableAeModes = intArrayOf(
            CaptureRequest.CONTROL_AE_MODE_OFF,
            CaptureRequest.CONTROL_AE_MODE_ON
        ),
        availableAwbModes = intArrayOf(
            CaptureRequest.CONTROL_AWB_MODE_AUTO,
            CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
            CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
        ),
        aeLockAvailable = true,
        activeFrameRateFps = fps,
        probeSucceeded = true
    )

    private fun frontFixedCaps(fps: Int = 30) = VideoProCapabilityResolver.buildFromInputs(
        cameraId = "1",
        lensFacing = CameraLensFacing.FRONT,
        hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED,
        availableCapabilities = intArrayOf(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR
        ),
        isoLower = 50,
        isoUpper = 1600,
        exposureNsLower = 200_000L,
        exposureNsUpper = 100_000_000L,
        minFocusDistanceDiopters = 0.0f,
        hyperfocalDistanceDiopters = 0.0f,
        availableAfModes = intArrayOf(
            CaptureRequest.CONTROL_AF_MODE_AUTO,
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
        ),
        availableAeModes = intArrayOf(
            CaptureRequest.CONTROL_AE_MODE_OFF,
            CaptureRequest.CONTROL_AE_MODE_ON
        ),
        availableAwbModes = intArrayOf(
            CaptureRequest.CONTROL_AWB_MODE_AUTO,
            CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
        ),
        aeLockAvailable = false,
        activeFrameRateFps = fps,
        probeSucceeded = true
    )

    @Test
    fun `10 unified request preserves sibling parameters when updating WB or ISO`() {
        val controller = VideoProController()
        controller.onCapabilitiesUpdated(backFullCaps(30), isLensChange = false)

        controller.setControlMode(VideoControlMode.PRO)
        controller.setManualIso(800)
        controller.setManualShutterNs(8_000_000L)
        controller.setManualFocusDiopters(2.5f)
        controller.setWhiteBalance(VideoProWhiteBalanceMode.DAYLIGHT)

        val afterWb = controller.controlState.value.lastCaptureRequest!!
        assertEquals(CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT, afterWb.awbMode)
        assertEquals(CaptureRequest.CONTROL_AE_MODE_OFF, afterWb.aeMode)
        assertEquals(800, afterWb.sensorSensitivity)
        assertEquals(8_000_000L, afterWb.sensorExposureTimeNs)
        assertEquals(CaptureRequest.CONTROL_AF_MODE_OFF, afterWb.afMode)
        assertEquals(2.5f, afterWb.lensFocusDistance!!, 0.001f)

        controller.setManualIso(1600)
        val afterIso = controller.controlState.value.lastCaptureRequest!!
        assertEquals(CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT, afterIso.awbMode)
        assertEquals(1600, afterIso.sensorSensitivity)
        assertEquals(8_000_000L, afterIso.sensorExposureTimeNs)
        assertEquals(2.5f, afterIso.lensFocusDistance!!, 0.001f)
    }

    @Test
    fun `11 single-axis manual ISO or shutter always supplies both Sensitivity and FPS-bounded ExposureTime`() {
        val controller = VideoProController()
        controller.onCapabilitiesUpdated(backFullCaps(30), isLensChange = false)
        // Feed metered baseline before switching to manual ISO only
        controller.onCaptureResultSnapshot(
            VideoCaptureResultSnapshot(
                elapsedRealtimeMs = 100L,
                controlAeMode = CaptureRequest.CONTROL_AE_MODE_ON,
                sensorSensitivity = 400,
                sensorExposureTimeNs = 10_000_000L
            )
        )

        controller.setManualIso(800)
        val reqIsoOnly = controller.controlState.value.lastCaptureRequest!!
        assertEquals(CaptureRequest.CONTROL_AE_MODE_OFF, reqIsoOnly.aeMode)
        assertEquals(800, reqIsoOnly.sensorSensitivity)
        assertNotNull(reqIsoOnly.sensorExposureTimeNs)
        assertFalse(reqIsoOnly.isIsoAutoAssisted)
        assertTrue(reqIsoOnly.isShutterAutoAssisted)
        assertTrue(reqIsoOnly.sensorExposureTimeNs!! <= 33_333_333L)

        // Now switch to Shutter-only manual
        controller.setManualIso(null)
        controller.setManualShutterNs(20_000_000L)
        val reqShutterOnly = controller.controlState.value.lastCaptureRequest!!
        assertEquals(CaptureRequest.CONTROL_AE_MODE_OFF, reqShutterOnly.aeMode)
        assertNotNull(reqShutterOnly.sensorSensitivity)
        assertEquals(20_000_000L, reqShutterOnly.sensorExposureTimeNs)
        assertTrue(reqShutterOnly.isIsoAutoAssisted)
        assertFalse(reqShutterOnly.isShutterAutoAssisted)
    }

    @Test
    fun `12 manual exposure and AE Lock resolve mutual exclusion safely`() {
        val controller = VideoProController()
        controller.onCapabilitiesUpdated(backFullCaps(30), isLensChange = false)

        controller.setAeLocked(true)
        var state = controller.controlState.value
        assertTrue(state.effectiveSettings.aeLocked)
        assertTrue(state.lastCaptureRequest!!.aeLock)
        assertEquals(CaptureRequest.CONTROL_AE_MODE_ON, state.lastCaptureRequest!!.aeMode)

        // Setting manual ISO clears AE lock
        controller.setManualIso(400)
        state = controller.controlState.value
        assertFalse(state.effectiveSettings.aeLocked)
        assertFalse(state.lastCaptureRequest!!.aeLock)
        assertEquals(CaptureRequest.CONTROL_AE_MODE_OFF, state.lastCaptureRequest!!.aeMode)

        // Enabling AE lock clears manual exposure
        controller.setAeLocked(true)
        state = controller.controlState.value
        assertTrue(state.effectiveSettings.aeLocked)
        assertNull(state.effectiveSettings.manualIso)
        assertNull(state.effectiveSettings.manualShutterNs)
        assertEquals(CaptureRequest.CONTROL_AE_MODE_ON, state.lastCaptureRequest!!.aeMode)
    }

    @Test
    fun `13 manual focus and AF Lock resolve mutual exclusion cleanly`() {
        val controller = VideoProController()
        controller.onCapabilitiesUpdated(backFullCaps(30), isLensChange = false)

        controller.setAfLocked(true)
        var state = controller.controlState.value
        assertTrue(state.effectiveSettings.afLocked)
        assertEquals(CaptureRequest.CONTROL_AF_MODE_AUTO, state.lastCaptureRequest!!.afMode)

        controller.setManualFocusDiopters(4.0f)
        state = controller.controlState.value
        assertFalse(state.effectiveSettings.afLocked)
        assertEquals(CaptureRequest.CONTROL_AF_MODE_OFF, state.lastCaptureRequest!!.afMode)
        assertEquals(4.0f, state.lastCaptureRequest!!.lensFocusDistance!!, 0.001f)
    }

    @Test
    fun `14 tap-to-focus guards block AF on manual focus or AF Lock and block AE on manual AE or AE Lock`() {
        val controller = VideoProController()
        controller.onCapabilitiesUpdated(backFullCaps(30), isLensChange = false)

        assertTrue(controller.shouldTriggerAutoFocusOnTap())
        assertTrue(controller.shouldTriggerAutoExposureOnTap())

        controller.setManualFocusDiopters(3.0f)
        assertFalse(controller.shouldTriggerAutoFocusOnTap())
        assertTrue(controller.shouldTriggerAutoExposureOnTap())

        controller.setManualFocusDiopters(null)
        controller.setAfLocked(true)
        assertFalse(controller.shouldTriggerAutoFocusOnTap())

        controller.setAeLocked(true)
        assertFalse(controller.shouldTriggerAutoExposureOnTap())
    }

    @Test
    fun `15 switching FPS from 30 to 60 automatically caps active shutter duration`() {
        val controller = VideoProController()
        controller.onCapabilitiesUpdated(backFullCaps(30), isLensChange = false)

        controller.setManualShutterNs(33_333_333L)
        assertEquals(33_333_333L, controller.controlState.value.effectiveSettings.manualShutterNs)

        controller.updateActiveFrameRate(60)
        val after60 = controller.controlState.value
        assertEquals(16_666_666L, after60.effectiveSettings.manualShutterNs)
        assertEquals(16_666_666L, after60.lastCaptureRequest!!.sensorExposureTimeNs)
        assertTrue(after60.statusNotices.isNotEmpty())
    }

    @Test
    fun `16 lens switch revalidates manual controls and clears previous telemetry`() {
        val controller = VideoProController()
        controller.onCapabilitiesUpdated(backFullCaps(30), isLensChange = false)
        controller.setManualIso(3200)
        controller.setManualFocusDiopters(5.0f)
        controller.setWhiteBalance(VideoProWhiteBalanceMode.CLOUDY)
        controller.onCaptureResultSnapshot(
            VideoCaptureResultSnapshot(
                elapsedRealtimeMs = 200L,
                controlAeMode = CaptureRequest.CONTROL_AE_MODE_OFF,
                sensorSensitivity = 3200
            )
        )
        assertTrue(controller.telemetry.value.hasReceivedAnyResult)

        // Switch to fixed-focus front lens with max ISO 1600 and no CLOUDY WB
        controller.onCapabilitiesUpdated(frontFixedCaps(30), isLensChange = true)

        val state = controller.controlState.value
        assertFalse(controller.telemetry.value.hasReceivedAnyResult)
        assertEquals(1600, state.effectiveSettings.manualIso)
        assertNull(state.effectiveSettings.manualFocusDiopters)
        assertEquals(VideoProWhiteBalanceMode.AUTO, state.effectiveSettings.whiteBalance)
        assertEquals(VideoProControlStatus.PRO_PARTIAL_FALLBACK, state.status)
        assertTrue(state.statusNotices.size >= 3)
    }

    @Test
    fun `17 resetToAuto clears manual controls and restores CONTINUOUS_VIDEO AF`() {
        val controller = VideoProController()
        controller.onCapabilitiesUpdated(backFullCaps(30), isLensChange = false)

        controller.setManualIso(800)
        controller.setManualShutterNs(8_000_000L)
        controller.setManualFocusDiopters(2.0f)
        controller.setWhiteBalance(VideoProWhiteBalanceMode.DAYLIGHT)

        controller.resetToAuto()
        val state = controller.controlState.value
        val req = state.lastCaptureRequest!!
        assertEquals(VideoControlMode.AUTO, state.effectiveSettings.controlMode)
        assertEquals(VideoProControlStatus.AUTO, state.status)
        assertEquals(CaptureRequest.CONTROL_AE_MODE_ON, req.aeMode)
        assertNull(req.sensorSensitivity)
        assertNull(req.sensorExposureTimeNs)
        assertFalse(req.aeLock)
        assertEquals(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO, req.afMode)
        assertNull(req.lensFocusDistance)
        assertEquals(CaptureRequest.CONTROL_AWB_MODE_AUTO, req.awbMode)
    }

    @Test
    fun `18 handleApplyFailure falls back safely to AUTO with error notice`() {
        val controller = VideoProController()
        controller.onCapabilitiesUpdated(backFullCaps(30), isLensChange = false)
        controller.setManualIso(1600)

        controller.handleApplyFailure("HAL apply failed")

        val state = controller.controlState.value
        assertEquals(VideoProControlStatus.FALLBACK_AUTO, state.status)
        assertTrue(state.didFallbackToAuto)
        assertEquals("HAL apply failed", state.lastErrorNotice)
        assertEquals(VideoControlMode.AUTO, state.effectiveSettings.controlMode)
        assertEquals(CaptureRequest.CONTROL_AE_MODE_ON, state.lastCaptureRequest!!.aeMode)
    }

    @Test
    fun `19 pre-probe applySettings keeps safe AUTO effective defaults until capabilities arrive`() {
        val controller = VideoProController()
        val persistedPro = com.alaminitbd.onecreatorsoft.camera.VideoProSettings(
            controlMode = VideoControlMode.PRO,
            manualIso = 800,
            manualShutterNs = 8_000_000L,
            manualFocusDiopters = 2.0f,
            whiteBalance = VideoProWhiteBalanceMode.DAYLIGHT
        )

        controller.applySettings(persistedPro)
        val preProbe = controller.controlState.value
        assertFalse(preProbe.capabilities.probeSucceeded)
        assertEquals(persistedPro, preProbe.requestedSettings)
        assertEquals(VideoControlMode.AUTO, preProbe.effectiveSettings.controlMode)
        assertNull(preProbe.lastCaptureRequest)
        assertTrue(preProbe.statusNotices.isEmpty())

        // Once capabilities arrive, persisted PRO settings activate cleanly
        controller.onCapabilitiesUpdated(backFullCaps(30), isLensChange = false)
        val postProbe = controller.controlState.value
        assertTrue(postProbe.capabilities.probeSucceeded)
        assertEquals(VideoControlMode.PRO, postProbe.effectiveSettings.controlMode)
        assertEquals(800, postProbe.effectiveSettings.manualIso)
        assertEquals(8_000_000L, postProbe.effectiveSettings.manualShutterNs)
        assertEquals(2.0f, postProbe.effectiveSettings.manualFocusDiopters!!, 0.001f)
        assertEquals(VideoProWhiteBalanceMode.DAYLIGHT, postProbe.effectiveSettings.whiteBalance)
    }
}
