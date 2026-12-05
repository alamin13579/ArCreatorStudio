package com.alaminitbd.onecreatorsoft.camera

import android.hardware.camera2.params.DynamicRangeProfiles
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.camera.core.DynamicRange

/**
 * Dynamic range & HDR capability status for video capability profiling.
 * Phase 04C strictly profiles capabilities and keeps active recording on SDR only.
 */
enum class VideoDynamicRangeStatus {
    SDR_SUPPORTED,
    HLG10_SUPPORTED,
    HDR10_SUPPORTED,
    HDR10_PLUS_SUPPORTED,
    UNSUPPORTED,
    UNKNOWN
}

/**
 * Pure-JVM representation of CameraX DynamicRange encoding categories.
 */
enum class CameraXDynamicRangeType(val label: String) {
    SDR("SDR"),
    HLG10("HLG10"),
    HDR10("HDR10"),
    HDR10_PLUS("HDR10+"),
    DOLBY_VISION("Dolby Vision"),
    HDR_UNSPECIFIED("HDR (10-bit)")
}

/**
 * Pure-JVM representation of Camera2 API 33+ DynamicRangeProfiles flags.
 */
enum class Camera2TenBitProfile(val label: String) {
    HLG10("HLG10"),
    HDR10("HDR10"),
    HDR10_PLUS("HDR10+"),
    DOLBY_VISION_10B("Dolby Vision 10-bit")
}

/**
 * Separates active recording dynamic range ("SDR" in Phase 04C) from hardware / CameraX HDR capability profiling.
 */
data class VideoDynamicRangeCapabilities(
    val activeRecordingProfile: String = "SDR",
    val isHdrRecordingImplemented: Boolean = false,
    val sdrStatus: VideoDynamicRangeStatus = VideoDynamicRangeStatus.SDR_SUPPORTED,
    val hlg10Status: VideoDynamicRangeStatus = VideoDynamicRangeStatus.UNKNOWN,
    val hdr10Status: VideoDynamicRangeStatus = VideoDynamicRangeStatus.UNKNOWN,
    val hdr10PlusStatus: VideoDynamicRangeStatus = VideoDynamicRangeStatus.UNKNOWN,
    val isDolbyVisionSupported: Boolean = false,
    val isTenBitHardwareCapable: Boolean = false,
    val cameraXSupportedProfiles: List<String> = listOf("SDR"),
    val hardwareTenBitProfiles: List<String> = emptyList(),
    val detectionSucceeded: Boolean = false
) {
    val hasAnyHdrCapability: Boolean
        get() = hlg10Status == VideoDynamicRangeStatus.HLG10_SUPPORTED ||
            hdr10Status == VideoDynamicRangeStatus.HDR10_SUPPORTED ||
            hdr10PlusStatus == VideoDynamicRangeStatus.HDR10_PLUS_SUPPORTED ||
            isDolbyVisionSupported

    val supportedHdrLabels: List<String>
        get() = buildList {
            if (hlg10Status == VideoDynamicRangeStatus.HLG10_SUPPORTED) add("HLG10")
            if (hdr10Status == VideoDynamicRangeStatus.HDR10_SUPPORTED) add("HDR10")
            if (hdr10PlusStatus == VideoDynamicRangeStatus.HDR10_PLUS_SUPPORTED) add("HDR10+")
            if (isDolbyVisionSupported) add("Dolby Vision")
        }

    val metadataCapabilitySummary: String
        get() = when {
            !detectionSucceeded -> "UNKNOWN"
            hasAnyHdrCapability -> "SDR+${supportedHdrLabels.joinToString(",")}"
            else -> "SDR_ONLY"
        }
}

object VideoDynamicRangeResolver {

    /**
     * Pure-JVM capability profiler combining CameraX VideoCapabilities dynamic ranges
     * with Camera2 10-bit capability / DynamicRangeProfiles metadata.
     */
    fun resolve(
        sdkInt: Int,
        cameraXSupportedTypes: Set<CameraXDynamicRangeType>?,
        camera2HasTenBitCapability: Boolean?,
        camera2TenBitProfiles: Set<Camera2TenBitProfile>?,
        probeSucceeded: Boolean
    ): VideoDynamicRangeCapabilities {
        if (!probeSucceeded) {
            return VideoDynamicRangeCapabilities(
                activeRecordingProfile = "SDR",
                isHdrRecordingImplemented = false,
                sdrStatus = VideoDynamicRangeStatus.UNKNOWN,
                hlg10Status = VideoDynamicRangeStatus.UNKNOWN,
                hdr10Status = VideoDynamicRangeStatus.UNKNOWN,
                hdr10PlusStatus = VideoDynamicRangeStatus.UNKNOWN,
                isDolbyVisionSupported = false,
                isTenBitHardwareCapable = false,
                cameraXSupportedProfiles = emptyList(),
                hardwareTenBitProfiles = emptyList(),
                detectionSucceeded = false
            )
        }

        val cxSet = cameraXSupportedTypes ?: emptySet()
        val c2Set = camera2TenBitProfiles ?: emptySet()

        val sdrSupported = cxSet.isEmpty() || cxSet.contains(CameraXDynamicRangeType.SDR)

        val hlg10Supported = cxSet.contains(CameraXDynamicRangeType.HLG10) ||
            c2Set.contains(Camera2TenBitProfile.HLG10)

        val hdr10Supported = cxSet.contains(CameraXDynamicRangeType.HDR10) ||
            c2Set.contains(Camera2TenBitProfile.HDR10)

        val hdr10PlusSupported = cxSet.contains(CameraXDynamicRangeType.HDR10_PLUS) ||
            c2Set.contains(Camera2TenBitProfile.HDR10_PLUS)

        val dolbySupported = cxSet.contains(CameraXDynamicRangeType.DOLBY_VISION) ||
            c2Set.contains(Camera2TenBitProfile.DOLBY_VISION_10B)

        val hdrUnknownBecauseMissingProbeData = sdkInt >= 33 &&
            cameraXSupportedTypes == null &&
            camera2TenBitProfiles == null &&
            camera2HasTenBitCapability == null

        val hlg10Status = when {
            hdrUnknownBecauseMissingProbeData -> VideoDynamicRangeStatus.UNKNOWN
            hlg10Supported -> VideoDynamicRangeStatus.HLG10_SUPPORTED
            else -> VideoDynamicRangeStatus.UNSUPPORTED
        }
        val hdr10Status = when {
            hdrUnknownBecauseMissingProbeData -> VideoDynamicRangeStatus.UNKNOWN
            hdr10Supported -> VideoDynamicRangeStatus.HDR10_SUPPORTED
            else -> VideoDynamicRangeStatus.UNSUPPORTED
        }
        val hdr10PlusStatus = when {
            hdrUnknownBecauseMissingProbeData -> VideoDynamicRangeStatus.UNKNOWN
            hdr10PlusSupported -> VideoDynamicRangeStatus.HDR10_PLUS_SUPPORTED
            else -> VideoDynamicRangeStatus.UNSUPPORTED
        }

        val tenBitCapable = (camera2HasTenBitCapability == true) ||
            c2Set.isNotEmpty() ||
            cxSet.any { it != CameraXDynamicRangeType.SDR }

        val cameraXLabels = cxSet.map { it.label }.distinct().ifEmpty {
            if (sdrSupported) listOf("SDR") else emptyList()
        }
        val hardwareLabels = c2Set.map { it.label }.distinct()

        return VideoDynamicRangeCapabilities(
            activeRecordingProfile = "SDR",
            isHdrRecordingImplemented = false,
            sdrStatus = if (sdrSupported) VideoDynamicRangeStatus.SDR_SUPPORTED else VideoDynamicRangeStatus.UNSUPPORTED,
            hlg10Status = hlg10Status,
            hdr10Status = hdr10Status,
            hdr10PlusStatus = hdr10PlusStatus,
            isDolbyVisionSupported = dolbySupported,
            isTenBitHardwareCapable = tenBitCapable,
            cameraXSupportedProfiles = cameraXLabels,
            hardwareTenBitProfiles = hardwareLabels,
            detectionSucceeded = true
        )
    }

    fun mapCameraXDynamicRanges(ranges: Set<DynamicRange>?): Set<CameraXDynamicRangeType>? {
        if (ranges == null) return null
        val mapped = linkedSetOf<CameraXDynamicRangeType>()
        ranges.forEach { range ->
            when (range.encoding) {
                DynamicRange.ENCODING_SDR -> mapped.add(CameraXDynamicRangeType.SDR)
                DynamicRange.ENCODING_HLG -> mapped.add(CameraXDynamicRangeType.HLG10)
                DynamicRange.ENCODING_HDR10 -> mapped.add(CameraXDynamicRangeType.HDR10)
                DynamicRange.ENCODING_HDR10_PLUS -> mapped.add(CameraXDynamicRangeType.HDR10_PLUS)
                DynamicRange.ENCODING_DOLBY_VISION -> mapped.add(CameraXDynamicRangeType.DOLBY_VISION)
                DynamicRange.ENCODING_HDR_UNSPECIFIED -> mapped.add(CameraXDynamicRangeType.HDR_UNSPECIFIED)
            }
        }
        return mapped
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun mapCamera2ProfileFlags(rawProfiles: Set<Long>?): Set<Camera2TenBitProfile>? {
        if (rawProfiles == null) return null
        val mapped = linkedSetOf<Camera2TenBitProfile>()
        rawProfiles.forEach { flag ->
            when (flag) {
                DynamicRangeProfiles.HLG10 -> mapped.add(Camera2TenBitProfile.HLG10)
                DynamicRangeProfiles.HDR10 -> mapped.add(Camera2TenBitProfile.HDR10)
                DynamicRangeProfiles.HDR10_PLUS -> mapped.add(Camera2TenBitProfile.HDR10_PLUS)
                DynamicRangeProfiles.DOLBY_VISION_10B_HDR_REF,
                DynamicRangeProfiles.DOLBY_VISION_10B_HDR_REF_PO,
                DynamicRangeProfiles.DOLBY_VISION_10B_HDR_OEM,
                DynamicRangeProfiles.DOLBY_VISION_10B_HDR_OEM_PO ->
                    mapped.add(Camera2TenBitProfile.DOLBY_VISION_10B)
            }
        }
        return mapped
    }
}
