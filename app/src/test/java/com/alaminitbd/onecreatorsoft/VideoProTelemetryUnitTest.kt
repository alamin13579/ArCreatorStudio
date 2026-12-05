package com.alaminitbd.onecreatorsoft

import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import com.alaminitbd.onecreatorsoft.camera.VideoCaptureResultSnapshot
import com.alaminitbd.onecreatorsoft.camera.VideoControlMode
import com.alaminitbd.onecreatorsoft.camera.VideoProCaptureRequest
import com.alaminitbd.onecreatorsoft.camera.VideoProSettings
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetryConfirmStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetryTracker
import com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoProTelemetryUnitTest {

    @Test
    fun `19 telemetry tracks metered baseline and differentiates PENDING CONFIRMED MISMATCH and UNKNOWN`() {
        val tracker = VideoProTelemetryTracker(throttleIntervalMs = 140L)

        // Initial AUTO metered frame
        val autoSnap = tracker.processCaptureResult(
            VideoCaptureResultSnapshot(
                frameNumber = 1L,
                elapsedRealtimeMs = 100L,
                controlAeMode = CaptureRequest.CONTROL_AE_MODE_ON,
                sensorSensitivity = 320,
                sensorExposureTimeNs = 16_666_666L,
                controlAfMode = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
                controlAwbMode = CaptureRequest.CONTROL_AWB_MODE_AUTO
            ),
            activeRequest = VideoProCaptureRequest()
        )
        assertNotNull(autoSnap)
        assertEquals(320, tracker.latestMeteredIso())
        assertEquals(16_666_666L, tracker.latestMeteredExposureNs())
        assertEquals(VideoProTelemetryConfirmStatus.AUTO, autoSnap!!.isoConfirmStatus)
        assertEquals(VideoProTelemetryConfirmStatus.AUTO, autoSnap.shutterConfirmStatus)

        // Manual Pro request submitted, HAL still on AE_MODE_ON for 1st frame -> REQUESTED_PENDING
        val manualReq = VideoProCaptureRequest(
            controlMode = VideoControlMode.PRO,
            aeMode = CaptureRequest.CONTROL_AE_MODE_OFF,
            sensorSensitivity = 800,
            sensorExposureTimeNs = 8_000_000L,
            afMode = CaptureRequest.CONTROL_AF_MODE_OFF,
            lensFocusDistance = 2.0f,
            awbMode = CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
            effectiveSettings = VideoProSettings(
                controlMode = VideoControlMode.PRO,
                manualIso = 800,
                manualShutterNs = 8_000_000L,
                manualFocusDiopters = 2.0f,
                whiteBalance = VideoProWhiteBalanceMode.DAYLIGHT
            )
        )

        val pendingSnap = tracker.processCaptureResult(
            VideoCaptureResultSnapshot(
                frameNumber = 2L,
                elapsedRealtimeMs = 120L,
                controlAeMode = CaptureRequest.CONTROL_AE_MODE_ON,
                sensorSensitivity = 320,
                sensorExposureTimeNs = 16_666_666L,
                controlAfMode = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
                controlAwbMode = CaptureRequest.CONTROL_AWB_MODE_AUTO
            ),
            activeRequest = manualReq
        )
        assertNotNull(pendingSnap)
        assertEquals(VideoProTelemetryConfirmStatus.REQUESTED_PENDING, pendingSnap!!.isoConfirmStatus)
        assertEquals(VideoProTelemetryConfirmStatus.REQUESTED_PENDING, pendingSnap.focusConfirmStatus)
        assertEquals(VideoProTelemetryConfirmStatus.REQUESTED_PENDING, pendingSnap.whiteBalanceConfirmStatus)

        // HAL settles on manual settings -> CONFIRMED immediately (status changed)
        val confirmedSnap = tracker.processCaptureResult(
            VideoCaptureResultSnapshot(
                frameNumber = 3L,
                elapsedRealtimeMs = 140L,
                controlAeMode = CaptureRequest.CONTROL_AE_MODE_OFF,
                sensorSensitivity = 800,
                sensorExposureTimeNs = 8_000_000L,
                controlAfMode = CaptureRequest.CONTROL_AF_MODE_OFF,
                lensFocusDistance = 2.05f,
                controlAwbMode = CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
            ),
            activeRequest = manualReq
        )
        assertNotNull(confirmedSnap)
        assertEquals(VideoProTelemetryConfirmStatus.CONFIRMED, confirmedSnap!!.isoConfirmStatus)
        assertEquals(VideoProTelemetryConfirmStatus.CONFIRMED, confirmedSnap.shutterConfirmStatus)
        assertEquals(VideoProTelemetryConfirmStatus.CONFIRMED, confirmedSnap.focusConfirmStatus)
        assertEquals(VideoProTelemetryConfirmStatus.CONFIRMED, confirmedSnap.whiteBalanceConfirmStatus)
        // Metered reference preserved while manual AE is active
        assertEquals(320, confirmedSnap.lastValidMeteredIso)

        // HAL silently caps ISO to 100 while AE_MODE_OFF -> MISMATCH
        val mismatchSnap = tracker.processCaptureResult(
            VideoCaptureResultSnapshot(
                frameNumber = 4L,
                elapsedRealtimeMs = 160L,
                controlAeMode = CaptureRequest.CONTROL_AE_MODE_OFF,
                sensorSensitivity = 100,
                sensorExposureTimeNs = 8_000_000L,
                controlAfMode = CaptureRequest.CONTROL_AF_MODE_OFF,
                lensFocusDistance = 2.0f,
                controlAwbMode = CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
            ),
            activeRequest = manualReq
        )
        assertNotNull(mismatchSnap)
        assertEquals(VideoProTelemetryConfirmStatus.MISMATCH, mismatchSnap!!.isoConfirmStatus)

        // Null HAL keys -> UNKNOWN
        val unknownSnap = tracker.processCaptureResult(
            VideoCaptureResultSnapshot(
                frameNumber = 5L,
                elapsedRealtimeMs = 180L
            ),
            activeRequest = manualReq
        )
        assertNotNull(unknownSnap)
        assertEquals(VideoProTelemetryConfirmStatus.UNKNOWN, unknownSnap!!.isoConfirmStatus)
        assertEquals(VideoProTelemetryConfirmStatus.UNKNOWN, unknownSnap.shutterConfirmStatus)
        assertEquals(VideoProTelemetryConfirmStatus.UNKNOWN, unknownSnap.focusConfirmStatus)
    }

    @Test
    fun `20 AE Lock AF Lock and stabilization mode are observed accurately`() {
        val tracker = VideoProTelemetryTracker(throttleIntervalMs = 140L)
        val lockReq = VideoProCaptureRequest(
            controlMode = VideoControlMode.PRO,
            aeMode = CaptureRequest.CONTROL_AE_MODE_ON,
            aeLock = true,
            afMode = CaptureRequest.CONTROL_AF_MODE_AUTO,
            awbMode = CaptureRequest.CONTROL_AWB_MODE_AUTO,
            effectiveSettings = VideoProSettings(
                controlMode = VideoControlMode.PRO,
                aeLocked = true,
                afLocked = true
            )
        )

        val lockedSnap = tracker.processCaptureResult(
            VideoCaptureResultSnapshot(
                frameNumber = 10L,
                elapsedRealtimeMs = 500L,
                controlAeMode = CaptureRequest.CONTROL_AE_MODE_ON,
                controlAeLock = true,
                controlAfMode = CaptureRequest.CONTROL_AF_MODE_AUTO,
                controlAfState = CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED,
                controlAwbMode = CaptureRequest.CONTROL_AWB_MODE_AUTO,
                controlVideoStabilizationMode = CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
            ),
            activeRequest = lockReq
        )
        assertNotNull(lockedSnap)
        assertEquals(VideoProTelemetryConfirmStatus.CONFIRMED, lockedSnap!!.aeLockConfirmStatus)
        assertEquals(VideoProTelemetryConfirmStatus.CONFIRMED, lockedSnap.afLockConfirmStatus)
        assertEquals(
            CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON,
            lockedSnap.observedVideoStabilizationMode
        )
    }

    @Test
    fun `21 telemetry throttles redundant frames under 140ms and resets cleanly`() {
        val tracker = VideoProTelemetryTracker(throttleIntervalMs = 140L)
        val req = VideoProCaptureRequest()

        val first = tracker.processCaptureResult(
            VideoCaptureResultSnapshot(
                frameNumber = 1L,
                elapsedRealtimeMs = 1000L,
                controlAeMode = CaptureRequest.CONTROL_AE_MODE_ON,
                sensorSensitivity = 200,
                sensorExposureTimeNs = 10_000_000L,
                controlAfMode = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
                controlAwbMode = CaptureRequest.CONTROL_AWB_MODE_AUTO
            ),
            activeRequest = req
        )
        assertNotNull(first)

        // Same status within 50ms -> throttled (null), though metered cache updates
        val throttled = tracker.processCaptureResult(
            VideoCaptureResultSnapshot(
                frameNumber = 2L,
                elapsedRealtimeMs = 1050L,
                controlAeMode = CaptureRequest.CONTROL_AE_MODE_ON,
                sensorSensitivity = 250,
                sensorExposureTimeNs = 12_000_000L,
                controlAfMode = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
                controlAwbMode = CaptureRequest.CONTROL_AWB_MODE_AUTO
            ),
            activeRequest = req
        )
        assertNull(throttled)
        assertEquals(250, tracker.latestMeteredIso())
        assertEquals(12_000_000L, tracker.latestMeteredExposureNs())

        // After >= 140ms -> emits updated frame
        val emitted = tracker.processCaptureResult(
            VideoCaptureResultSnapshot(
                frameNumber = 3L,
                elapsedRealtimeMs = 1150L,
                controlAeMode = CaptureRequest.CONTROL_AE_MODE_ON,
                sensorSensitivity = 250,
                sensorExposureTimeNs = 12_000_000L,
                controlAfMode = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
                controlAwbMode = CaptureRequest.CONTROL_AWB_MODE_AUTO
            ),
            activeRequest = req
        )
        assertNotNull(emitted)
        assertEquals(250, emitted!!.observedIso)

        tracker.reset()
        assertNull(tracker.latestMeteredIso())
        assertNull(tracker.latestMeteredExposureNs())
        assertFalse(tracker.currentSnapshot().hasReceivedAnyResult)
    }
}
