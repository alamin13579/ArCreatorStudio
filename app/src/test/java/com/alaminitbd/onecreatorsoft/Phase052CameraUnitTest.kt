package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.util.Range
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.audio.hardware.AudioHardwareRepository
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceInfo
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceType
import com.alaminitbd.onecreatorsoft.ui.camera.CameraAudioRouteSupportLevel
import com.alaminitbd.onecreatorsoft.ui.camera.CameraAudioRoutingResolver
import com.alaminitbd.onecreatorsoft.ui.camera.CameraCapabilityResolver
import com.alaminitbd.onecreatorsoft.ui.camera.CameraStudioManager
import com.alaminitbd.onecreatorsoft.ui.camera.FrameRate
import com.alaminitbd.onecreatorsoft.ui.camera.WhiteBalanceMode
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase052CameraUnitTest {

    private class FakeLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry(this).apply {
            currentState = Lifecycle.State.RESUMED
        }
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun `fps capability detection never claims 60fps when hardware only supports 30fps`() {
        val ranges30Only = listOf(Range(15, 30), Range(30, 30), Range(24, 24))
        val detected = CameraCapabilityResolver.detectSupportedFrameRates(ranges30Only)

        assertFalse(detected.contains(FrameRate.FPS_60))
        assertTrue(detected.contains(FrameRate.FPS_30))
        assertTrue(detected.contains(FrameRate.FPS_24))

        val resolution = CameraCapabilityResolver.resolveTargetFpsRange(FrameRate.FPS_60, ranges30Only)
        assertTrue(resolution.didFallback)
        assertEquals(FrameRate.FPS_30, resolution.resolvedFrameRate)
        assertEquals(Range(30, 30), resolution.appliedRange)
        assertNotNull(resolution.noticeMessage)
    }

    @Test
    fun `fps range resolver picks exact fixed range before variable range`() {
        val rangesWith60 = listOf(Range(15, 30), Range(30, 30), Range(30, 60), Range(60, 60))
        val detected = CameraCapabilityResolver.detectSupportedFrameRates(rangesWith60)
        assertTrue(detected.contains(FrameRate.FPS_60))

        val res60 = CameraCapabilityResolver.resolveTargetFpsRange(FrameRate.FPS_60, rangesWith60)
        assertFalse(res60.didFallback)
        assertEquals(FrameRate.FPS_60, res60.resolvedFrameRate)
        assertEquals(Range(60, 60), res60.appliedRange)

        // When only variable 30..60 is available, pick tightest variable range with upper=60
        val variableOnly = listOf(Range(15, 60), Range(30, 60))
        val resVar = CameraCapabilityResolver.resolveTargetFpsRange(FrameRate.FPS_60, variableOnly)
        assertEquals(Range(30, 60), resVar.appliedRange)
    }

    @Test
    fun `empty hardware fps ranges safely fall back to 30fps default`() {
        val detected = CameraCapabilityResolver.detectSupportedFrameRates(emptyList())
        assertEquals(listOf(FrameRate.FPS_30), detected)

        val fallback = CameraCapabilityResolver.resolveTargetFpsRange(FrameRate.FPS_60, emptyList())
        assertTrue(fallback.didFallback)
        assertEquals(FrameRate.FPS_30, fallback.resolvedFrameRate)
        assertNull(fallback.appliedRange)
    }

    @Test
    fun `camera manager setFrameRate updates state or falls back cleanly when unsupported`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = CameraStudioManager(context, FakeLifecycleOwner())

        assertEquals(FrameRate.FPS_30, manager.selectedFrameRate.value)
        assertEquals(0, manager.rebindCount.value)

        // Initially only 30 FPS is in default supported list before CameraProvider initializes
        manager.setFrameRate(FrameRate.FPS_60)
        assertEquals(FrameRate.FPS_30, manager.selectedFrameRate.value)
        assertNotNull(manager.qualityNotice.value)

        manager.setFrameRate(FrameRate.FPS_30)
        assertEquals(FrameRate.FPS_30, manager.selectedFrameRate.value)
        assertNull(manager.qualityNotice.value)
    }

    @Test
    fun `white balance mode detection maps supported Camera2 AWB constants honestly`() {
        val hardwareAwb = intArrayOf(
            CaptureRequest.CONTROL_AWB_MODE_AUTO,
            CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
            CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
        )
        val supported = CameraCapabilityResolver.detectSupportedWhiteBalanceModes(hardwareAwb)
        assertEquals(
            listOf(WhiteBalanceMode.AUTO, WhiteBalanceMode.DAYLIGHT, WhiteBalanceMode.CLOUDY),
            supported
        )
        assertFalse(supported.contains(WhiteBalanceMode.TUNGSTEN))
        assertFalse(supported.contains(WhiteBalanceMode.FLUORESCENT))
        assertFalse(CameraCapabilityResolver.isReliableKelvinControlSupported())
    }

    @Test
    fun `white balance unsupported selection falls back to Auto and reset restores Auto`() {
        val supported = listOf(WhiteBalanceMode.AUTO, WhiteBalanceMode.DAYLIGHT)

        val supportedRes = CameraCapabilityResolver.resolveWhiteBalanceSelection(WhiteBalanceMode.DAYLIGHT, supported)
        assertFalse(supportedRes.didFallback)
        assertEquals(WhiteBalanceMode.DAYLIGHT, supportedRes.resolvedMode)

        val unsupportedRes = CameraCapabilityResolver.resolveWhiteBalanceSelection(WhiteBalanceMode.TUNGSTEN, supported)
        assertTrue(unsupportedRes.didFallback)
        assertEquals(WhiteBalanceMode.AUTO, unsupportedRes.resolvedMode)
        assertNotNull(unsupportedRes.noticeMessage)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = CameraStudioManager(context, FakeLifecycleOwner())
        assertEquals(WhiteBalanceMode.AUTO, manager.selectedWhiteBalance.value)
        manager.setWhiteBalance(WhiteBalanceMode.FLUORESCENT) // Not supported by default
        assertEquals(WhiteBalanceMode.AUTO, manager.selectedWhiteBalance.value)
        assertNotNull(manager.qualityNotice.value)

        manager.resetWhiteBalance()
        assertEquals(WhiteBalanceMode.AUTO, manager.selectedWhiteBalance.value)
        assertNull(manager.qualityNotice.value)
    }

    @Test
    fun `camera audio routing resolver classifies wired usb bluetooth and silent honestly`() {
        val usbMic = MicrophoneDeviceInfo(
            id = 10,
            name = "USB-C Microphone",
            type = MicrophoneDeviceType.USB_MICROPHONE,
            isSource = true,
            channelCounts = listOf(1, 2),
            sampleRates = listOf(48000)
        )
        val btMic = MicrophoneDeviceInfo(
            id = 11,
            name = "Wireless Mic",
            type = MicrophoneDeviceType.BLUETOOTH_WIRELESS,
            isSource = true,
            channelCounts = listOf(1),
            sampleRates = listOf(16000)
        )
        val wiredMic = MicrophoneDeviceInfo(
            id = 12,
            name = "3.5mm Wired Headset Mic",
            type = MicrophoneDeviceType.WIRED_HEADSET_35MM,
            isSource = true,
            channelCounts = listOf(1),
            sampleRates = listOf(48000)
        )
        val builtIn = MicrophoneDeviceInfo(
            id = 1,
            name = "Built-in Phone Microphone",
            type = MicrophoneDeviceType.BUILTIN_MIC,
            isSource = true,
            channelCounts = listOf(1),
            sampleRates = listOf(48000)
        )
        val devices = listOf(builtIn, wiredMic, usbMic, btMic)

        // Silent / audio off
        val silentState = CameraAudioRoutingResolver.resolve(
            isAudioEnabled = false,
            hasAudioPermission = true,
            availableDevices = devices,
            selectedDevice = usbMic,
            disconnectWarning = null
        )
        assertEquals(CameraAudioRouteSupportLevel.SILENT_OR_UNPERMITTED, silentState.supportLevel)
        assertEquals("camera_mic_silent", silentState.statusLabelKey)

        // Permission missing
        val noPermState = CameraAudioRoutingResolver.resolve(
            isAudioEnabled = true,
            hasAudioPermission = false,
            availableDevices = devices,
            selectedDevice = usbMic,
            disconnectWarning = null
        )
        assertEquals(CameraAudioRouteSupportLevel.SILENT_OR_UNPERMITTED, noPermState.supportLevel)
        assertEquals("camera_mic_permission_needed", noPermState.statusLabelKey)

        // USB & 3.5mm Wired reflect system CAMCORDER auto-policy honestly
        val usbState = CameraAudioRoutingResolver.resolve(true, true, devices, usbMic, null)
        assertEquals(CameraAudioRouteSupportLevel.SYSTEM_POLICY_WIRED_EXTERNAL, usbState.supportLevel)
        assertEquals("camera_mic_policy_note", usbState.limitationNoticeKey)

        val wiredState = CameraAudioRoutingResolver.resolve(true, true, devices, wiredMic, null)
        assertEquals(CameraAudioRouteSupportLevel.SYSTEM_POLICY_WIRED_EXTERNAL, wiredState.supportLevel)

        // Bluetooth honestly surfaces CameraX CAMCORDER limitation
        val btState = CameraAudioRoutingResolver.resolve(true, true, devices, btMic, null)
        assertEquals(CameraAudioRouteSupportLevel.LIMITED_BLUETOOTH_BEST_EFFORT, btState.supportLevel)
        assertEquals("camera_mic_bluetooth_limitation", btState.limitationNoticeKey)

        // Built-in with disconnect alert
        val fallbackState = CameraAudioRoutingResolver.resolve(true, true, listOf(builtIn), builtIn, "USB-C Microphone")
        assertEquals(CameraAudioRouteSupportLevel.BUILTIN_SYSTEM_DEFAULT, fallbackState.supportLevel)
        assertEquals("USB-C Microphone", fallbackState.disconnectAlertDeviceName)
    }

    @Test
    fun `camera studio manager synchronizes with AudioHardwareRepository and releases cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AudioHardwareRepository.getInstance(context)
        val manager = CameraStudioManager(context, FakeLifecycleOwner())

        manager.updateAudioPermissionState(true)
        assertTrue(manager.cameraAudioRoutingState.value.hasAudioPermission)

        val usbMic = MicrophoneDeviceInfo(
            id = 99,
            name = "USB-C Lavalier",
            type = MicrophoneDeviceType.USB_MICROPHONE,
            isSource = true,
            channelCounts = listOf(1),
            sampleRates = listOf(48000)
        )
        manager.selectCameraMicrophone(usbMic)
        assertEquals(usbMic.id, repo.deviceManager.selectedDevice.value?.id)

        repo.deviceManager.notifyDisconnectDuringCapture("USB-C Lavalier")
        assertEquals("USB-C Lavalier", repo.deviceManager.disconnectWarning.value)

        manager.dismissMicDisconnectAlert()
        assertNull(repo.deviceManager.disconnectWarning.value)

        manager.release()
    }
}
