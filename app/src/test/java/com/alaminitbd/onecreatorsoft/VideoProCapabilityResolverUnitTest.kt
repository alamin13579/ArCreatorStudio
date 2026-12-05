package com.alaminitbd.onecreatorsoft

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import com.alaminitbd.onecreatorsoft.camera.VideoProCapabilityResolver
import com.alaminitbd.onecreatorsoft.camera.VideoProSupportStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode
import com.alaminitbd.onecreatorsoft.ui.camera.Camera2HardwareLevel
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoProCapabilityResolverUnitTest {

    private fun fullBackCapabilities(activeFps: Int = 30) = VideoProCapabilityResolver.buildFromInputs(
        cameraId = "0",
        lensFacing = CameraLensFacing.BACK,
        hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL,
        availableCapabilities = intArrayOf(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE,
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR
        ),
        isoLower = 100,
        isoUpper = 3200,
        exposureNsLower = 100_000L,          // 1/10000s
        exposureNsUpper = 1_000_000_000L,    // 1s
        minFocusDistanceDiopters = 10.0f,
        hyperfocalDistanceDiopters = 0.5f,
        availableAfModes = intArrayOf(
            CaptureRequest.CONTROL_AF_MODE_OFF,
            CaptureRequest.CONTROL_AF_MODE_AUTO,
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
        ),
        availableAeModes = intArrayOf(
            CaptureRequest.CONTROL_AE_MODE_OFF,
            CaptureRequest.CONTROL_AE_MODE_ON
        ),
        availableAwbModes = intArrayOf(
            CaptureRequest.CONTROL_AWB_MODE_AUTO,
            CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
            CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
            CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT,
            CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
        ),
        aeLockAvailable = true,
        focalLengthsMm = floatArrayOf(4.25f),
        activeFrameRateFps = activeFps,
        probeSucceeded = true
    )

    @Test
    fun `1 FULL device with MANUAL_SENSOR resolves full Video Pro capabilities and denies Kelvin WB`() {
        val caps = fullBackCapabilities(activeFps = 30)

        assertTrue(caps.probeSucceeded)
        assertEquals(Camera2HardwareLevel.FULL, caps.hardwareLevel)
        assertEquals(VideoProSupportStatus.SUPPORTED, caps.isoSupport)
        assertEquals(100..3200, caps.isoRange)
        assertEquals(VideoProSupportStatus.SUPPORTED, caps.shutterSupport)
        assertEquals(VideoProSupportStatus.SUPPORTED, caps.manualFocusSupport)
        assertFalse(caps.isFixedFocus)
        assertEquals(10.0f, caps.minFocusDistanceDiopters, 0.001f)
        assertEquals(VideoProSupportStatus.SUPPORTED, caps.aeLockSupport)
        assertEquals(VideoProSupportStatus.SUPPORTED, caps.afLockSupport)
        assertEquals(VideoProSupportStatus.SUPPORTED, caps.whiteBalanceSupport)
        assertFalse(caps.isKelvinManualWbSupported)
        assertTrue(caps.limitationCodes.contains("VIDEO_PRO_KELVIN_WB_UNAVAILABLE"))
        assertTrue(caps.isAnyProControlSupported)
    }

    @Test
    fun `2 LEGACY device without MANUAL_SENSOR marks manual exposure unsupported cleanly`() {
        val legacy = VideoProCapabilityResolver.buildFromInputs(
            cameraId = "1",
            lensFacing = CameraLensFacing.BACK,
            hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY,
            availableCapabilities = intArrayOf(
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE
            ),
            isoLower = 100,
            isoUpper = 800,
            exposureNsLower = 1_000_000L,
            exposureNsUpper = 100_000_000L,
            minFocusDistanceDiopters = 5.0f,
            hyperfocalDistanceDiopters = 0.2f,
            availableAfModes = intArrayOf(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO),
            availableAeModes = intArrayOf(CaptureRequest.CONTROL_AE_MODE_ON),
            availableAwbModes = intArrayOf(CaptureRequest.CONTROL_AWB_MODE_AUTO),
            aeLockAvailable = false,
            activeFrameRateFps = 30,
            probeSucceeded = true
        )

        assertEquals(Camera2HardwareLevel.LEGACY, legacy.hardwareLevel)
        assertEquals(VideoProSupportStatus.UNSUPPORTED, legacy.isoSupport)
        assertFalse(legacy.isManualIsoSupported)
        assertEquals(VideoProSupportStatus.UNSUPPORTED, legacy.shutterSupport)
        assertFalse(legacy.isManualShutterSupported)
        assertEquals(VideoProSupportStatus.UNSUPPORTED, legacy.manualFocusSupport)
        assertEquals(VideoProSupportStatus.UNSUPPORTED, legacy.aeLockSupport)
        assertTrue(legacy.limitationCodes.contains("VIDEO_PRO_LEGACY_LIMITED"))
        assertTrue(legacy.limitationCodes.contains("VIDEO_PRO_NO_MANUAL_SENSOR"))
    }

    @Test
    fun `3 failed probe returns UNKNOWN across all controls without fabricating support`() {
        val failed = VideoProCapabilityResolver.buildFromInputs(
            cameraId = null,
            lensFacing = CameraLensFacing.BACK,
            hardwareLevelRaw = null,
            availableCapabilities = null,
            isoLower = null,
            isoUpper = null,
            exposureNsLower = null,
            exposureNsUpper = null,
            minFocusDistanceDiopters = null,
            hyperfocalDistanceDiopters = null,
            availableAfModes = null,
            availableAeModes = null,
            availableAwbModes = null,
            aeLockAvailable = null,
            activeFrameRateFps = 30,
            probeSucceeded = false
        )

        assertFalse(failed.probeSucceeded)
        assertEquals(VideoProSupportStatus.UNKNOWN, failed.isoSupport)
        assertEquals(VideoProSupportStatus.UNKNOWN, failed.shutterSupport)
        assertEquals(VideoProSupportStatus.UNKNOWN, failed.manualFocusSupport)
        assertEquals(VideoProSupportStatus.UNKNOWN, failed.aeLockSupport)
        assertEquals(VideoProSupportStatus.UNKNOWN, failed.afLockSupport)
        assertEquals(VideoProSupportStatus.UNKNOWN, failed.whiteBalanceSupport)
        assertNull(failed.effectiveExposureTimeRangeNs)
        assertTrue(failed.supportedShutterPresetsNs.isEmpty())
        assertTrue(failed.limitationCodes.contains("VIDEO_PRO_PROBE_UNAVAILABLE"))
    }

    @Test
    fun `4 fixed-focus lens marks manual focus unsupported with VIDEO_PRO_FIXED_FOCUS`() {
        val fixedFront = VideoProCapabilityResolver.buildFromInputs(
            cameraId = "1",
            lensFacing = CameraLensFacing.FRONT,
            hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED,
            availableCapabilities = intArrayOf(
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR
            ),
            isoLower = 100,
            isoUpper = 1600,
            exposureNsLower = 200_000L,
            exposureNsUpper = 500_000_000L,
            minFocusDistanceDiopters = 0.0f,
            hyperfocalDistanceDiopters = 0.0f,
            availableAfModes = intArrayOf(CaptureRequest.CONTROL_AF_MODE_OFF),
            availableAeModes = intArrayOf(
                CaptureRequest.CONTROL_AE_MODE_OFF,
                CaptureRequest.CONTROL_AE_MODE_ON
            ),
            availableAwbModes = intArrayOf(CaptureRequest.CONTROL_AWB_MODE_AUTO),
            aeLockAvailable = true,
            activeFrameRateFps = 30,
            probeSucceeded = true
        )

        assertTrue(fixedFront.isFixedFocus)
        assertEquals(VideoProSupportStatus.UNSUPPORTED, fixedFront.manualFocusSupport)
        assertFalse(fixedFront.isManualFocusSupported)
        assertTrue(fixedFront.limitationCodes.contains("VIDEO_PRO_FIXED_FOCUS"))
    }

    @Test
    fun `5 shutter range and presets are strictly bounded by active FPS 24 30 and 60`() {
        assertEquals(41_666_666L, VideoProCapabilityResolver.maximumExposureTimeNs(24))
        assertEquals(33_333_333L, VideoProCapabilityResolver.maximumExposureTimeNs(30))
        assertEquals(16_666_666L, VideoProCapabilityResolver.maximumExposureTimeNs(60))

        val caps24 = fullBackCapabilities(activeFps = 24)
        assertEquals(41_666_666L, caps24.effectiveExposureTimeRangeNs?.last)
        assertTrue(caps24.supportedShutterPresetsNs.all { it <= 41_666_666L })
        assertTrue(caps24.supportedShutterPresetsNs.contains(41_666_666L))

        val caps30 = VideoProCapabilityResolver.withActiveFrameRate(caps24, 30)
        assertEquals(33_333_333L, caps30.effectiveExposureTimeRangeNs?.last)
        assertTrue(caps30.supportedShutterPresetsNs.all { it <= 33_333_333L })
        assertFalse(caps30.supportedShutterPresetsNs.contains(41_666_666L))

        val caps60 = VideoProCapabilityResolver.withActiveFrameRate(caps30, 60)
        assertEquals(16_666_666L, caps60.effectiveExposureTimeRangeNs?.last)
        assertTrue(caps60.supportedShutterPresetsNs.all { it <= 16_666_666L })
        assertFalse(caps60.supportedShutterPresetsNs.contains(33_333_333L))
        assertTrue(caps60.supportedShutterPresetsNs.contains(16_666_666L))
    }

    @Test
    fun `6 white balance presets strictly reflect CONTROL_AWB_AVAILABLE_MODES`() {
        val caps = fullBackCapabilities(30)
        assertTrue(caps.supportedWhiteBalanceModes.contains(VideoProWhiteBalanceMode.AUTO))
        assertTrue(caps.supportedWhiteBalanceModes.contains(VideoProWhiteBalanceMode.DAYLIGHT))
        assertTrue(caps.supportedWhiteBalanceModes.contains(VideoProWhiteBalanceMode.FLUORESCENT))
        assertFalse(caps.supportedWhiteBalanceModes.contains(VideoProWhiteBalanceMode.SHADE))
        assertFalse(caps.supportedWhiteBalanceModes.contains(VideoProWhiteBalanceMode.WARM_FLUORESCENT))

        val wbRejected = VideoProCapabilityResolver.validateWhiteBalance(
            desired = VideoProWhiteBalanceMode.SHADE,
            capabilities = caps
        )
        assertTrue(wbRejected.didFallback)
        assertEquals(VideoProWhiteBalanceMode.AUTO, wbRejected.resolvedMode)
        assertNotNull(wbRejected.noticeMessage)
    }

    @Test
    fun `7 preferred video AF mode selects CONTINUOUS_VIDEO first and falls back cleanly`() {
        assertEquals(
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
            VideoProCapabilityResolver.resolvePreferredVideoAutoAfMode(
                setOf(
                    CaptureRequest.CONTROL_AF_MODE_AUTO,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                )
            )
        )
        assertEquals(
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
            VideoProCapabilityResolver.resolvePreferredVideoAutoAfMode(
                setOf(
                    CaptureRequest.CONTROL_AF_MODE_AUTO,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )
            )
        )
        assertEquals(
            CaptureRequest.CONTROL_AF_MODE_AUTO,
            VideoProCapabilityResolver.resolvePreferredVideoAutoAfMode(
                setOf(CaptureRequest.CONTROL_AF_MODE_AUTO)
            )
        )
    }

    @Test
    fun `8 validation clamps out-of-range ISO shutter and focus diopters`() {
        val caps = fullBackCapabilities(activeFps = 60)

        val isoTooHigh = VideoProCapabilityResolver.validateIso(12800, caps)
        assertTrue(isoTooHigh.didFallback)
        assertEquals(3200, isoTooHigh.resolvedIso)

        val isoTooLow = VideoProCapabilityResolver.validateIso(25, caps)
        assertTrue(isoTooLow.didFallback)
        assertEquals(100, isoTooLow.resolvedIso)

        // 1/30s requested at 60fps gets capped to 1/60s (16_666_666L)
        val shutterTooSlowFor60Fps = VideoProCapabilityResolver.validateShutterNs(33_333_333L, caps)
        assertTrue(shutterTooSlowFor60Fps.didFallback)
        assertEquals(16_666_666L, shutterTooSlowFor60Fps.resolvedShutterNs)

        val focusTooClose = VideoProCapabilityResolver.validateFocusDiopters(25.0f, caps)
        assertTrue(focusTooClose.didFallback)
        assertEquals(10.0f, focusTooClose.resolvedDiopters!!, 0.001f)
    }

    @Test
    fun `9 shutter and focus formatters produce readable DSLR labels`() {
        assertEquals("Auto", VideoProCapabilityResolver.formatShutterSpeed(null))
        assertEquals("1/60s", VideoProCapabilityResolver.formatShutterSpeed(16_666_666L))
        assertEquals("1/30s", VideoProCapabilityResolver.formatShutterSpeed(33_333_333L))
        assertEquals("1/24s", VideoProCapabilityResolver.formatShutterSpeed(41_666_666L))

        assertEquals("AF", VideoProCapabilityResolver.formatFocusDistance(null))
        assertEquals("∞", VideoProCapabilityResolver.formatFocusDistance(0.0f))
        assertEquals("2.00m", VideoProCapabilityResolver.formatFocusDistance(0.5f))
        assertEquals("20cm", VideoProCapabilityResolver.formatFocusDistance(5.0f))
    }
}
