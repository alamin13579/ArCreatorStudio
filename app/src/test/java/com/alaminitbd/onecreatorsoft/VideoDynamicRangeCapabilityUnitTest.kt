package com.alaminitbd.onecreatorsoft

import com.alaminitbd.onecreatorsoft.camera.Camera2TenBitProfile
import com.alaminitbd.onecreatorsoft.camera.CameraXDynamicRangeType
import com.alaminitbd.onecreatorsoft.camera.VideoDynamicRangeResolver
import com.alaminitbd.onecreatorsoft.camera.VideoDynamicRangeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDynamicRangeCapabilityUnitTest {

    @Test
    fun `SDR-only device reports SDR supported HDR unsupported and keeps SDR active`() {
        val caps = VideoDynamicRangeResolver.resolve(
            sdkInt = 31,
            cameraXSupportedTypes = setOf(CameraXDynamicRangeType.SDR),
            camera2HasTenBitCapability = false,
            camera2TenBitProfiles = emptySet(),
            probeSucceeded = true
        )

        assertEquals("SDR", caps.activeRecordingProfile)
        assertFalse(caps.isHdrRecordingImplemented)
        assertEquals(VideoDynamicRangeStatus.SDR_SUPPORTED, caps.sdrStatus)
        assertEquals(VideoDynamicRangeStatus.UNSUPPORTED, caps.hlg10Status)
        assertEquals(VideoDynamicRangeStatus.UNSUPPORTED, caps.hdr10Status)
        assertEquals(VideoDynamicRangeStatus.UNSUPPORTED, caps.hdr10PlusStatus)
        assertFalse(caps.hasAnyHdrCapability)
        assertEquals("SDR_ONLY", caps.metadataCapabilitySummary)
    }

    @Test
    fun `API 33+ device with HLG10 HDR10 HDR10+ profiles profiles capabilities without enabling HDR recording`() {
        val caps = VideoDynamicRangeResolver.resolve(
            sdkInt = 34,
            cameraXSupportedTypes = setOf(CameraXDynamicRangeType.SDR, CameraXDynamicRangeType.HLG10),
            camera2HasTenBitCapability = true,
            camera2TenBitProfiles = setOf(
                Camera2TenBitProfile.HLG10,
                Camera2TenBitProfile.HDR10,
                Camera2TenBitProfile.HDR10_PLUS
            ),
            probeSucceeded = true
        )

        assertEquals("SDR", caps.activeRecordingProfile)
        assertFalse(caps.isHdrRecordingImplemented)
        assertEquals(VideoDynamicRangeStatus.SDR_SUPPORTED, caps.sdrStatus)
        assertEquals(VideoDynamicRangeStatus.HLG10_SUPPORTED, caps.hlg10Status)
        assertEquals(VideoDynamicRangeStatus.HDR10_SUPPORTED, caps.hdr10Status)
        assertEquals(VideoDynamicRangeStatus.HDR10_PLUS_SUPPORTED, caps.hdr10PlusStatus)
        assertTrue(caps.isTenBitHardwareCapable)
        assertTrue(caps.hasAnyHdrCapability)
        assertEquals(listOf("HLG10", "HDR10", "HDR10+"), caps.supportedHdrLabels)
        assertEquals("SDR+HLG10,HDR10,HDR10+", caps.metadataCapabilitySummary)
    }

    @Test
    fun `failed probe reports UNKNOWN for HDR dynamic range statuses`() {
        val caps = VideoDynamicRangeResolver.resolve(
            sdkInt = 35,
            cameraXSupportedTypes = null,
            camera2HasTenBitCapability = null,
            camera2TenBitProfiles = null,
            probeSucceeded = false
        )

        assertEquals("SDR", caps.activeRecordingProfile)
        assertFalse(caps.isHdrRecordingImplemented)
        assertEquals(VideoDynamicRangeStatus.UNKNOWN, caps.sdrStatus)
        assertEquals(VideoDynamicRangeStatus.UNKNOWN, caps.hlg10Status)
        assertEquals(VideoDynamicRangeStatus.UNKNOWN, caps.hdr10Status)
        assertEquals(VideoDynamicRangeStatus.UNKNOWN, caps.hdr10PlusStatus)
        assertEquals("UNKNOWN", caps.metadataCapabilitySummary)
    }
}
