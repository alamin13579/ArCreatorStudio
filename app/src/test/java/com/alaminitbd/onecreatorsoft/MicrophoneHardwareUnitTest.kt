package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.media.AudioDeviceInfo
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.audio.AudioRecordingEngine
import com.alaminitbd.onecreatorsoft.audio.AudioStudioState
import com.alaminitbd.onecreatorsoft.audio.hardware.AudioHardwareRepository
import com.alaminitbd.onecreatorsoft.audio.hardware.AudioInputRouter
import com.alaminitbd.onecreatorsoft.audio.hardware.AudioRecordingSettings
import com.alaminitbd.onecreatorsoft.audio.hardware.InputRouteStatus
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceInfo
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceType
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneMonitor
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneMonitoringConfig
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneSignalCalculator
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneTestController
import com.alaminitbd.onecreatorsoft.audio.hardware.SignalHealthStatus
import com.alaminitbd.onecreatorsoft.audio.model.RecordingState
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MicrophoneHardwareUnitTest {

    @Test
    fun `device type classification maps standard Android types and rejects output sinks`() {
        assertEquals(
            MicrophoneDeviceType.BUILTIN_MIC,
            MicrophoneDeviceType.fromAndroidTypeCode(AudioDeviceInfo.TYPE_BUILTIN_MIC, isSource = true)
        )
        assertEquals(
            MicrophoneDeviceType.WIRED_HEADSET_35MM,
            MicrophoneDeviceType.fromAndroidTypeCode(AudioDeviceInfo.TYPE_WIRED_HEADSET, isSource = true)
        )
        assertEquals(
            MicrophoneDeviceType.USB_MICROPHONE,
            MicrophoneDeviceType.fromAndroidTypeCode(AudioDeviceInfo.TYPE_USB_DEVICE, isSource = true)
        )
        assertEquals(
            MicrophoneDeviceType.USB_MICROPHONE,
            MicrophoneDeviceType.fromAndroidTypeCode(AudioDeviceInfo.TYPE_USB_HEADSET, isSource = true)
        )
        assertEquals(
            MicrophoneDeviceType.USB_AUDIO_INTERFACE,
            MicrophoneDeviceType.fromAndroidTypeCode(AudioDeviceInfo.TYPE_USB_ACCESSORY, isSource = true)
        )
        assertEquals(
            MicrophoneDeviceType.BLUETOOTH_WIRELESS,
            MicrophoneDeviceType.fromAndroidTypeCode(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, isSource = true)
        )
        assertEquals(
            MicrophoneDeviceType.BLUETOOTH_WIRELESS,
            MicrophoneDeviceType.fromAndroidTypeCode(AudioDeviceInfo.TYPE_BLE_HEADSET, isSource = true)
        )
        assertEquals(
            MicrophoneDeviceType.UNKNOWN_EXTERNAL,
            MicrophoneDeviceType.fromAndroidTypeCode(9999, isSource = true)
        )

        // Output-only sinks (isSource = false) never classify as external mic types
        assertEquals(
            MicrophoneDeviceType.BUILTIN_MIC,
            MicrophoneDeviceType.fromAndroidTypeCode(AudioDeviceInfo.TYPE_WIRED_HEADSET, isSource = false)
        )
        assertEquals(
            MicrophoneDeviceType.BUILTIN_MIC,
            MicrophoneDeviceType.fromAndroidTypeCode(AudioDeviceInfo.TYPE_USB_DEVICE, isSource = false)
        )
    }

    @Test
    fun `honest device naming never fabricates BOYA BY-M1 brand on generic wired headset`() {
        val genericWiredName = AudioInputRouter.resolveHonestDeviceName(
            productName = null,
            type = MicrophoneDeviceType.WIRED_HEADSET_35MM
        )
        assertEquals("3.5mm Wired Headset Mic", genericWiredName)
        assertFalse(genericWiredName.contains("BOYA", ignoreCase = true))

        val defaultProductWired = AudioInputRouter.resolveHonestDeviceName(
            productName = "default",
            type = MicrophoneDeviceType.WIRED_HEADSET_35MM
        )
        assertEquals("3.5mm Wired Headset Mic", defaultProductWired)
        assertFalse(defaultProductWired.contains("BOYA", ignoreCase = true))

        val usbGeneric = AudioInputRouter.resolveHonestDeviceName(null, MicrophoneDeviceType.USB_MICROPHONE)
        assertEquals("USB-C Microphone", usbGeneric)

        val usbNamed = AudioInputRouter.resolveHonestDeviceName("Shure MV7", MicrophoneDeviceType.USB_MICROPHONE)
        assertEquals("USB Mic (Shure MV7)", usbNamed)

        val builtinGeneric = AudioInputRouter.resolveHonestDeviceName(null, MicrophoneDeviceType.BUILTIN_MIC)
        assertEquals("Built-in Phone Microphone", builtinGeneric)
    }

    @Test
    fun `sample rate selection prefers 48kHz and falls back to 44_1kHz safely`() {
        assertEquals(
            48000,
            AudioInputRouter.selectBestSampleRateFromCapabilities(listOf(16000, 44100, 48000), prefer48kHz = true)
        )
        assertEquals(
            44100,
            AudioInputRouter.selectBestSampleRateFromCapabilities(listOf(16000, 44100), prefer48kHz = true)
        )
        assertEquals(
            48000,
            AudioInputRouter.selectBestSampleRateFromCapabilities(emptyList(), prefer48kHz = true)
        )
        assertEquals(
            44100,
            AudioInputRouter.selectBestSampleRateFromCapabilities(listOf(44100, 48000), prefer48kHz = false)
        )
        assertEquals(
            96000,
            AudioInputRouter.selectBestSampleRateFromCapabilities(listOf(96000), prefer48kHz = true)
        )
    }

    @Test
    fun `channel count resolution respects device capabilities and defaults to mono`() {
        val monoOnly = MicrophoneDeviceInfo(
            id = 10,
            name = "USB Mic",
            type = MicrophoneDeviceType.USB_MICROPHONE,
            isSource = true,
            channelCounts = listOf(1),
            sampleRates = listOf(48000)
        )
        val stereoInterface = MicrophoneDeviceInfo(
            id = 11,
            name = "Audio Interface",
            type = MicrophoneDeviceType.USB_AUDIO_INTERFACE,
            isSource = true,
            channelCounts = listOf(1, 2),
            sampleRates = listOf(44100, 48000)
        )

        assertEquals(1, AudioInputRouter.resolveSupportedChannelCount(monoOnly, requestedChannels = 2))
        assertEquals(2, AudioInputRouter.resolveSupportedChannelCount(stereoInterface, requestedChannels = 2))
        assertEquals(1, AudioInputRouter.resolveSupportedChannelCount(stereoInterface, requestedChannels = 1))
        assertEquals(1, AudioInputRouter.resolveSupportedChannelCount(null, requestedChannels = 1))
    }

    @Test
    fun `route match evaluation accurately distinguishes verified mismatch and unverified`() {
        assertEquals(
            InputRouteStatus.PREFERRED_APPLIED_UNVERIFIED,
            AudioInputRouter.evaluateRouteMatch(preferredDeviceId = 12, preferredIsSynthetic = false, actualRoutedDeviceId = null)
        )
        assertEquals(
            InputRouteStatus.ROUTE_VERIFIED,
            AudioInputRouter.evaluateRouteMatch(preferredDeviceId = 12, preferredIsSynthetic = false, actualRoutedDeviceId = 12)
        )
        assertEquals(
            InputRouteStatus.ROUTE_MISMATCH,
            AudioInputRouter.evaluateRouteMatch(preferredDeviceId = 12, preferredIsSynthetic = false, actualRoutedDeviceId = 5)
        )
        assertEquals(
            InputRouteStatus.ROUTE_VERIFIED,
            AudioInputRouter.evaluateRouteMatch(preferredDeviceId = 0, preferredIsSynthetic = true, actualRoutedDeviceId = 1)
        )
    }

    @Test
    fun `RMS peak dBFS clipping and PCM conversion calculations are accurate and safe`() {
        // Constant half-scale wave (16384 / 32768 = 0.5) -> RMS = 0.5, dB ~ -6.02 dBFS
        val halfScale = ShortArray(1024) { 16384 }
        val rms = MicrophoneSignalCalculator.calculateRms(halfScale)
        val peak = MicrophoneSignalCalculator.calculatePeak(halfScale)
        val rmsDb = MicrophoneSignalCalculator.amplitudeToDb(rms)

        assertEquals(0.5f, rms, 0.001f)
        assertEquals(0.5f, peak, 0.001f)
        assertEquals(-6.02f, rmsDb, 0.1f)
        assertFalse(MicrophoneSignalCalculator.checkClipping(halfScale))

        // Full negative Short.MIN_VALUE (-32768) does not overflow and detects peak = 1.0 + clipping
        val minValSamples = shortArrayOf(0, Short.MIN_VALUE, 100)
        assertEquals(1.0f, MicrophoneSignalCalculator.calculatePeak(minValSamples), 0.001f)
        assertTrue(MicrophoneSignalCalculator.checkClipping(minValSamples))
        assertEquals(0.0f, MicrophoneSignalCalculator.amplitudeToDb(1.0f), 0.01f)

        // Custom clip threshold sensitivity
        val hotSamples = shortArrayOf(30000, -1000)
        assertFalse(MicrophoneSignalCalculator.checkClipping(hotSamples, thresholdSample = 32760))
        assertTrue(MicrophoneSignalCalculator.checkClipping(hotSamples, thresholdSample = 29500))

        // Silence & NaN edge cases
        assertEquals(MicrophoneSignalCalculator.MIN_DB, MicrophoneSignalCalculator.amplitudeToDb(0f), 0.01f)
        assertEquals(MicrophoneSignalCalculator.MIN_DB, MicrophoneSignalCalculator.amplitudeToDb(Float.NaN), 0.01f)
        assertTrue(MicrophoneSignalCalculator.checkSilence(-96f))
        assertTrue(MicrophoneSignalCalculator.checkSilence(Float.NaN))
        assertFalse(MicrophoneSignalCalculator.checkSilence(-20f))

        // Empty / invalid buffers do not crash
        assertEquals(0f, MicrophoneSignalCalculator.calculateRms(ShortArray(0)), 0.001f)
        assertEquals(0f, MicrophoneSignalCalculator.calculatePeak(ShortArray(10), length = 0), 0.001f)
        assertFalse(MicrophoneSignalCalculator.checkClipping(ShortArray(0)))

        // Little-endian PCM conversion with odd byte count (5 bytes -> 2 shorts safely)
        val pcmBytes = byteArrayOf(0x00, 0x40, 0xFF.toByte(), 0x7F, 0x2A) // 16384, 32767, stray byte
        val outShorts = ShortArray(4)
        val count = MicrophoneSignalCalculator.bytesToShorts(pcmBytes, bytesRead = 5, destination = outShorts)
        assertEquals(2, count)
        assertEquals(16384.toShort(), outShorts[0])
        assertEquals(32767.toShort(), outShorts[1])
    }

    @Test
    fun `MicrophoneMonitor tracks prolonged silence window and sticky clipping accurately`() {
        val monitor = MicrophoneMonitor(
            MicrophoneMonitoringConfig(
                clipThresholdSample = 32760,
                silenceThresholdDb = -55.0f,
                silenceDurationMs = 2000L,
                clipHoldMs = 1500L
            )
        )
        monitor.reset(nowMs = 1000L)

        val quietBuffer = ShortArray(256) { 0 }
        // At t=1500ms (only 500ms silent) -> still IDLE, not prolonged silence
        val earlyQuiet = monitor.analyzeWindow(quietBuffer, nowMs = 1500L)
        assertFalse(earlyQuiet.isProlongedSilence)
        assertEquals(SignalHealthStatus.IDLE, earlyQuiet.signalStatus)

        // At t=3100ms (>= 2000ms continuous silence) -> NO_SIGNAL_SILENCE
        val prolongedQuiet = monitor.analyzeWindow(quietBuffer, nowMs = 3100L)
        assertTrue(prolongedQuiet.isProlongedSilence)
        assertEquals(SignalHealthStatus.NO_SIGNAL_SILENCE, prolongedQuiet.signalStatus)

        // Normal speech signal clears silence warning immediately
        val speechBuffer = ShortArray(256) { 5000 }
        val speech = monitor.analyzeWindow(speechBuffer, nowMs = 3500L)
        assertFalse(speech.isProlongedSilence)
        assertTrue(speech.hasReceivedSignal)
        assertEquals(SignalHealthStatus.VALID_SIGNAL, speech.signalStatus)

        // Clipped transient triggers sticky clip hold for 1500ms
        val clipBuffer = shortArrayOf(32765, 100, -100, 0)
        val clipped = monitor.analyzeWindow(clipBuffer, nowMs = 4000L)
        assertTrue(clipped.isInstantClipping)
        assertTrue(clipped.isStickyClipping)
        assertEquals(SignalHealthStatus.CLIPPING, clipped.signalStatus)

        val stillHolding = monitor.analyzeWindow(speechBuffer, nowMs = 4800L)
        assertFalse(stillHolding.isInstantClipping)
        assertTrue(stillHolding.isStickyClipping)
        assertEquals(SignalHealthStatus.CLIPPING, stillHolding.signalStatus)

        // After hold expires (>= 5500ms), returns to VALID_SIGNAL
        val holdExpired = monitor.analyzeWindow(speechBuffer, nowMs = 5600L)
        assertFalse(holdExpired.isStickyClipping)
        assertEquals(SignalHealthStatus.VALID_SIGNAL, holdExpired.signalStatus)
    }

    @Test
    fun `AudioRecordingEngine builds accurate 48kHz mono and 44_1kHz stereo WAV headers and cleans up safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = AudioRecordingEngine(context)
        assertEquals(RecordingState.IDLE, engine.state)

        // Test 48 kHz Mono 16-bit WAV Header
        val header48Mono = AudioRecordingEngine.buildWavHeader(
            pcmSize = 96000L,
            sampleRate = 48000,
            channels = 1,
            bitDepth = 16
        )
        assertEquals(44, header48Mono.size)
        assertEquals("RIFF", String(header48Mono, 0, 4))
        assertEquals("WAVE", String(header48Mono, 8, 4))
        assertEquals("fmt ", String(header48Mono, 12, 4))
        assertEquals("data", String(header48Mono, 36, 4))
        assertEquals(1, readLittleEndianInt16(header48Mono, 22)) // 1 channel
        assertEquals(48000, readLittleEndianInt32(header48Mono, 24)) // 48kHz
        assertEquals(96000, readLittleEndianInt32(header48Mono, 28)) // ByteRate: 48000 * 1 * 2
        assertEquals(2, readLittleEndianInt16(header48Mono, 32)) // BlockAlign
        assertEquals(16, readLittleEndianInt16(header48Mono, 34)) // 16-bit
        assertEquals(96000, readLittleEndianInt32(header48Mono, 40)) // Data chunk size

        // Test 44.1 kHz Stereo 16-bit WAV Header
        val header44Stereo = AudioRecordingEngine.buildWavHeader(
            pcmSize = 176400L,
            sampleRate = 44100,
            channels = 2,
            bitDepth = 16
        )
        assertEquals(2, readLittleEndianInt16(header44Stereo, 22))
        assertEquals(44100, readLittleEndianInt32(header44Stereo, 24))
        assertEquals(176400, readLittleEndianInt32(header44Stereo, 28))
        assertEquals(4, readLittleEndianInt16(header44Stereo, 32))
        assertEquals(176400, readLittleEndianInt32(header44Stereo, 40))

        // Cancel when idle is safe no-op
        engine.cancelRecording()
        assertEquals(RecordingState.IDLE, engine.state)
    }

    @Test
    fun `AudioHardwareRepository shares synchronized state and confirmed device across consumers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo1 = AudioHardwareRepository.getInstance(context)
        val repo2 = AudioHardwareRepository.getInstance(context)
        assertTrue(repo1 === repo2)

        val usbMic = MicrophoneDeviceInfo(
            id = 42,
            name = "USB Mic (Studio Condenser)",
            type = MicrophoneDeviceType.USB_MICROPHONE,
            isSource = true,
            channelCounts = listOf(1),
            sampleRates = listOf(48000, 44100)
        )
        repo1.deviceManager.selectDevice(usbMic)
        assertEquals(42, repo2.deviceManager.selectedDevice.value?.id)
        assertEquals(InputRouteStatus.DEVICE_SELECTED, repo2.deviceManager.routeStatus.value)

        repo1.markDeviceConfirmed(usbMic)
        assertEquals(42, repo2.confirmedDeviceId.value)
        assertEquals("USB Mic (Studio Condenser)", repo2.confirmedDeviceName.value)

        // Disconnect warning dismissal resets state cleanly
        repo1.deviceManager.notifyDisconnectDuringCapture("USB Mic (Studio Condenser)")
        assertEquals(InputRouteStatus.DISCONNECTED, repo2.deviceManager.routeStatus.value)
        repo2.deviceManager.dismissDisconnectWarning()
        assertNull(repo1.deviceManager.disconnectWarning.value)

        // Settings update honors 48kHz preferred + 16-bit PCM config
        repo1.updatePreferredSettings(sampleRate = 48000, channelCount = 1)
        val recConfig = AudioRecordingSettings(preferredSampleRate = 48000, preferredChannelCount = 1)
            .toRecordingConfig(resolvedSampleRate = 48000, resolvedChannels = 1)
        assertEquals(48000, recConfig.sampleRate)
        assertEquals(1, recConfig.channelCount)
        assertEquals(16, recConfig.bitDepth)
    }

    @Test
    fun `MicrophoneTestController confirm and cancel remove temporary soundcheck files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AudioHardwareRepository.getInstance(context)
        val controller = MicrophoneTestController(context, repo)

        // Create temporary soundcheck WAV file
        val soundcheckDir = File(context.cacheDir, "soundcheck").apply { mkdirs() }
        val tempWav = File(soundcheckDir, "test_take_verify.wav")
        tempWav.writeBytes(AudioRecordingEngine.buildWavHeader(100L, 48000, 1, 16) + ByteArray(100))
        assertTrue(tempWav.exists())

        // Inject via reflection only to verify cleanup methods discard temp artifacts reliably
        val field = MicrophoneTestController::class.java.getDeclaredField("_testFile")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val stateFlow = field.get(controller) as kotlinx.coroutines.flow.MutableStateFlow<File?>
        stateFlow.value = tempWav

        controller.confirmTestRecording()
        assertTrue(controller.isTestConfirmed.value)
        assertNull(controller.testFile.value)
        assertFalse(tempWav.exists())

        // Verify cancel cleans up as well
        val tempWav2 = File(soundcheckDir, "test_take_cancel.wav")
        tempWav2.writeBytes(ByteArray(64))
        stateFlow.value = tempWav2
        controller.cancelTestRecording()
        assertFalse(controller.isTestConfirmed.value)
        assertNull(controller.testFile.value)
        assertFalse(tempWav2.exists())

        controller.release()
    }

    @Test
    fun `AudioStudioState includes accurate Phase 04_5 hardware telemetry defaults`() {
        val state = AudioStudioState(projectId = "proj_1", projectName = "Phase 04.5")
        assertEquals(48000, state.activeSampleRate)
        assertEquals(1, state.activeChannelCount)
        assertEquals(InputRouteStatus.DEVICE_DETECTED, state.inputRouteStatus)
        assertNull(state.disconnectWarning)
        assertFalse(state.isExternalMicConnected)
        assertEquals(0f, state.inputRmsAmplitude, 0.0001f)
        assertEquals(-96f, state.inputRmsDb, 0.01f)
        assertFalse(state.isInputClipping)
        assertFalse(state.isInputSilent)
    }

    @Test
    fun `Phase 04_5 strings are localized across all 5 languages without fallback keys`() {
        val phase45Keys = listOf(
            "mic_test_title",
            "mic_test_subtitle",
            "mic_selector_label",
            "mic_route_verified",
            "mic_route_unverified",
            "live_meters_label",
            "rms_label",
            "peak_label",
            "clipping_alert",
            "silence_warning",
            "soundcheck_start",
            "soundcheck_stop",
            "soundcheck_test_record",
            "soundcheck_recording",
            "soundcheck_play_test",
            "soundcheck_stop_test",
            "soundcheck_discard_test",
            "soundcheck_ready",
            "boya_guide_title",
            "boya_step1",
            "boya_step2",
            "boya_step3",
            "boya_step4",
            "boya_step5",
            "hardware_specs_label",
            "sample_rate_label",
            "channels_label",
            "encoding_label",
            "quick_action_mic_test",
            "mic_type_builtin",
            "mic_type_wired_35mm",
            "mic_type_usb_mic",
            "mic_type_usb_interface",
            "mic_type_bluetooth",
            "mic_type_unknown_external",
            "mic_external_detected",
            "mic_builtin_input_badge",
            "mic_no_input_badge",
            "route_status_no_device",
            "route_status_detected",
            "route_status_selected",
            "route_status_initializing",
            "route_status_init_failed",
            "route_status_unverified",
            "route_status_verified",
            "route_status_mismatch",
            "route_status_disconnected",
            "init_status_label",
            "init_status_idle",
            "init_status_initialized",
            "init_status_failed",
            "signal_status_idle",
            "signal_status_valid",
            "signal_status_silence",
            "signal_status_clipping",
            "signal_status_disconnected",
            "mic_disconnect_banner_title",
            "mic_disconnect_banner_desc",
            "mic_disconnect_dismiss",
            "soundcheck_live_badge",
            "soundcheck_take_title",
            "soundcheck_take_desc",
            "soundcheck_confirm_test",
            "soundcheck_cancel_test",
            "soundcheck_confirmed_badge",
            "mic_permission_required_toast",
            "soundcheck_take_ready_toast",
            "pipeline_mono_16bit",
            "pipeline_stereo_16bit",
            "pipeline_pcm_encoding",
            "pipeline_sample_rate_studio",
            "silence_check_cable_hint"
        )

        for (lang in AppLanguage.entries) {
            for (key in phase45Keys) {
                val value = Strings.get(lang, key)
                assertTrue("Blank string for $lang/$key", value.isNotBlank())
                assertNotEquals("Fallback key returned for $lang/$key", key, value)
            }
        }
    }

    private fun readLittleEndianInt16(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readLittleEndianInt32(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }
}
