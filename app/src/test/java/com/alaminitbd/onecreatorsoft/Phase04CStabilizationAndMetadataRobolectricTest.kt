package com.alaminitbd.onecreatorsoft

import android.content.Context
import androidx.camera.core.DynamicRange
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.camera.CameraXDynamicRangeType
import com.alaminitbd.onecreatorsoft.camera.VideoCaptureMetadata
import com.alaminitbd.onecreatorsoft.camera.VideoDynamicRangeResolver
import com.alaminitbd.onecreatorsoft.camera.VideoMetadataSerializer
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.ui.camera.CameraPhotoSettings
import com.alaminitbd.onecreatorsoft.ui.camera.CameraVideoSettings
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoFlashMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase04CStabilizationAndMetadataRobolectricTest {

    @Test
    fun `preferences manager defaults stabilization to OFF and persists modes without touching photo settings`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PreferencesManager(context)

        val initial = prefs.cameraVideoSettingsFlow.first()
        assertEquals(VideoStabilizationType.OFF, initial.stabilizationType)

        prefs.updateCameraPhotoSettings(CameraPhotoSettings(flashMode = PhotoFlashMode.ON))
        prefs.updateCameraVideoSettings(
            CameraVideoSettings(stabilizationType = VideoStabilizationType.ELECTRONIC)
        )

        val updated = prefs.cameraVideoSettingsFlow.first()
        assertEquals(VideoStabilizationType.ELECTRONIC, updated.stabilizationType)
        assertEquals(PhotoFlashMode.ON, prefs.cameraPhotoSettingsFlow.first().flashMode)

        prefs.updateCameraVideoSettings(CameraVideoSettings(stabilizationType = VideoStabilizationType.AUTO))
        assertEquals(VideoStabilizationType.AUTO, prefs.cameraVideoSettingsFlow.first().stabilizationType)

        // Reset clean defaults
        prefs.updateCameraVideoSettings(CameraVideoSettings())
        prefs.updateCameraPhotoSettings(CameraPhotoSettings())
    }

    @Test
    fun `maps real CameraX DynamicRange instances and preserves v3 metadata round-trip`() {
        val mapped = VideoDynamicRangeResolver.mapCameraXDynamicRanges(
            setOf(
                DynamicRange.SDR,
                DynamicRange.HLG_10_BIT,
                DynamicRange.HDR10_10_BIT,
                DynamicRange.HDR10_PLUS_10_BIT,
                DynamicRange.DOLBY_VISION_10_BIT
            )
        )
        assertNotNull(mapped)
        assertTrue(mapped!!.contains(CameraXDynamicRangeType.SDR))
        assertTrue(mapped.contains(CameraXDynamicRangeType.HLG10))
        assertTrue(mapped.contains(CameraXDynamicRangeType.HDR10))
        assertTrue(mapped.contains(CameraXDynamicRangeType.HDR10_PLUS))
        assertTrue(mapped.contains(CameraXDynamicRangeType.DOLBY_VISION))

        val meta = VideoCaptureMetadata(
            captureTimestampMs = 1_765_000_000_000L,
            width = 1920,
            height = 1080,
            requestedQuality = "FHD_1080P",
            requestedFrameRate = 30,
            hardwareLevel = "FULL",
            oisCapability = "SUPPORTED",
            eisCapability = "SUPPORTED",
            hdrHardwareCapabilities = "SDR+HLG10",
            compatibilityStatus = "SUPPORTED",
            requestedStabilization = "ELECTRONIC",
            confirmedDynamicRange = "SDR",
            configuredStabilization = "CONFIGURED",
            confirmedStabilization = "ELECTRONIC_CONFIRMED",
            confirmedStabilizationDetail = "vcEnabled=true,crVideoMode=1"
        )
        val parsed = VideoMetadataSerializer.fromJsonString(VideoMetadataSerializer.toJsonString(meta))
        assertNotNull(parsed)
        assertEquals(3, parsed!!.schemaVersion)
        assertEquals("FULL", parsed.hardwareLevel)
        assertEquals("SUPPORTED", parsed.oisCapability)
        assertEquals("SUPPORTED", parsed.eisCapability)
        assertEquals("SDR+HLG10", parsed.hdrHardwareCapabilities)
        assertEquals("SUPPORTED", parsed.compatibilityStatus)
        assertEquals("SDR", parsed.confirmedDynamicRange)
        assertEquals("ELECTRONIC", parsed.requestedStabilization)
        assertEquals("CONFIGURED", parsed.configuredStabilization)
        assertEquals("ELECTRONIC_CONFIRMED", parsed.confirmedStabilization)
        assertEquals("vcEnabled=true,crVideoMode=1", parsed.confirmedStabilizationDetail)

        val legacyV2Json = """{"schemaVersion":2,"captureTimestampMs":999,"requested":{"quality":"HD_720P"},"confirmed":{"dynamicRange":"SDR","stabilization":"UNKNOWN"}}"""
        val parsedV2 = VideoMetadataSerializer.fromJsonString(legacyV2Json)
        assertNotNull(parsedV2)
        assertEquals(2, parsedV2!!.schemaVersion)
        assertEquals(VideoCaptureMetadata.VALUE_UNKNOWN, parsedV2.hardwareLevel)
        assertEquals(VideoCaptureMetadata.VALUE_UNKNOWN, parsedV2.configuredStabilization)
        assertEquals(null, parsedV2.requestedStabilization)
    }
}
