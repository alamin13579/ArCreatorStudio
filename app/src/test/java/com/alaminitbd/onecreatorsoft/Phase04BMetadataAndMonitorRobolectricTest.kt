package com.alaminitbd.onecreatorsoft

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.camera.VideoCaptureMetadata
import com.alaminitbd.onecreatorsoft.camera.VideoMetadataSerializer
import com.alaminitbd.onecreatorsoft.camera.VideoStopReason
import com.alaminitbd.onecreatorsoft.camera.VideoThermalLevel
import com.alaminitbd.onecreatorsoft.camera.VideoThermalMonitor
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.ui.camera.CameraVideoSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase04BMetadataAndMonitorRobolectricTest {

    @Test
    fun `metadata json round-trip preserves requested vs confirmed vs extracted and unknown defaults`() {
        val original = VideoCaptureMetadata(
            captureTimestampMs = 1_750_000_000_000L,
            width = 1920,
            height = 1080,
            durationMs = 42_500L,
            fileSizeBytes = 28_500_000L,
            extractedFrameRate = 29.97f,
            codecMimeType = "video/avc",
            requestedQuality = "FHD_1080P",
            requestedFrameRate = 30,
            requestedWhiteBalance = "DAYLIGHT",
            requestedMirrorFront = true,
            requestedAudioEnabled = true,
            confirmedFrameRateRange = "[30, 30]",
            confirmedCameraFacing = "FRONT",
            confirmedLensInfo = "Back/Front camera metadata",
            confirmedDynamicRange = VideoCaptureMetadata.VALUE_UNKNOWN,
            confirmedStabilization = VideoCaptureMetadata.VALUE_UNKNOWN,
            confirmedFrontMirrored = true,
            confirmedAudioEnabled = true,
            confirmedAudioState = "ACTIVE",
            stoppedReason = VideoStopReason.USER.name
        )

        val json = VideoMetadataSerializer.toJsonString(original)
        val parsed = VideoMetadataSerializer.fromJsonString(json)

        assertNotNull(parsed)
        assertEquals(VideoCaptureMetadata.CURRENT_SCHEMA_VERSION, parsed!!.schemaVersion)
        assertEquals("camera_studio_video", parsed.source)
        assertEquals(1_750_000_000_000L, parsed.captureTimestampMs)
        assertEquals(1920, parsed.width)
        assertEquals(1080, parsed.height)
        assertEquals(42_500L, parsed.durationMs)
        assertEquals(28_500_000L, parsed.fileSizeBytes)
        assertEquals(29.97f, parsed.extractedFrameRate!!, 0.01f)
        assertEquals("video/avc", parsed.codecMimeType)
        assertEquals("FHD_1080P", parsed.requestedQuality)
        assertEquals(30, parsed.requestedFrameRate)
        assertEquals("DAYLIGHT", parsed.requestedWhiteBalance)
        assertEquals(true, parsed.requestedMirrorFront)
        assertEquals(true, parsed.requestedAudioEnabled)
        assertEquals("[30, 30]", parsed.confirmedFrameRateRange)
        assertEquals("FRONT", parsed.confirmedCameraFacing)
        assertEquals(VideoCaptureMetadata.VALUE_UNKNOWN, parsed.confirmedDynamicRange)
        assertEquals(VideoCaptureMetadata.VALUE_UNKNOWN, parsed.confirmedStabilization)
        assertEquals(true, parsed.confirmedFrontMirrored)
        assertEquals(true, parsed.confirmedAudioEnabled)
        assertEquals("ACTIVE", parsed.confirmedAudioState)
        assertEquals("USER", parsed.stoppedReason)
    }

    @Test
    fun `metadata parser handles legacy empty and malformed json safely without throwing`() {
        assertNull(VideoMetadataSerializer.fromJsonString(null))
        assertNull(VideoMetadataSerializer.fromJsonString(""))
        assertNull(VideoMetadataSerializer.fromJsonString("{}"))
        assertNull(VideoMetadataSerializer.fromJsonString("{not valid json"))
        assertNull(VideoMetadataSerializer.fromJsonString("{\"unrelated\": 123}"))

        val partial = VideoMetadataSerializer.fromJsonString(
            """{"captureTimestampMs":12345,"extracted":{"width":1280,"height":720}}"""
        )
        assertNotNull(partial)
        assertEquals(1280, partial!!.width)
        assertEquals(720, partial.height)
        assertNull(partial.codecMimeType)
        assertEquals(VideoCaptureMetadata.VALUE_UNKNOWN, partial.confirmedDynamicRange)
        assertEquals(VideoStopReason.UNKNOWN.name, partial.stoppedReason)
    }

    @Test
    fun `thermal monitor registers cleanly and repeated stop or release is safe`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val monitor = VideoThermalMonitor(context)

        var stopTriggerCount = 0
        monitor.startMonitoring { stopTriggerCount++ }
        assertTrue(monitor.thermalState.value.isMonitoringActive)
        assertEquals(VideoThermalLevel.NONE, monitor.thermalState.value.level)
        assertEquals(0, stopTriggerCount)

        monitor.stopMonitoring()
        assertFalse(monitor.thermalState.value.isMonitoringActive)

        // Repeated stop / release calls must never throw or leak
        monitor.stopMonitoring()
        monitor.release()
        assertFalse(monitor.thermalState.value.isMonitoringActive)
    }

    @Test
    fun `preferences manager preserves false defaults and persists mirror and auto gallery export`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferencesManager(context)

        val initial = prefs.cameraVideoSettingsFlow.first()
        assertFalse(initial.mirrorFrontCamera)
        assertFalse(initial.autoExportToGallery)

        prefs.updateCameraVideoSettings(
            CameraVideoSettings(
                mirrorFrontCamera = true,
                autoExportToGallery = true
            )
        )
        val updated = prefs.cameraVideoSettingsFlow.first()
        assertTrue(updated.mirrorFrontCamera)
        assertTrue(updated.autoExportToGallery)

        // Reset back to default false
        prefs.updateCameraVideoSettings(CameraVideoSettings())
        val restored = prefs.cameraVideoSettingsFlow.first()
        assertFalse(restored.mirrorFrontCamera)
        assertFalse(restored.autoExportToGallery)
    }
}
