package com.alaminitbd.onecreatorsoft.camera

import com.alaminitbd.onecreatorsoft.ui.camera.CameraQuality
import com.alaminitbd.onecreatorsoft.ui.camera.FrameRate
import kotlin.math.min

enum class CompatibilitySupportStatus {
    SUPPORTED,
    UNSUPPORTED,
    UNKNOWN
}

data class VideoCompatibilityCell(
    val quality: CameraQuality,
    val frameRate: FrameRate,
    val status: CompatibilitySupportStatus,
    val maxObservedFpsForQuality: Int? = null,
    val stabilizationCompatibility: CompatibilitySupportStatus = CompatibilitySupportStatus.UNKNOWN,
    val reasonCode: String
)

/**
 * Combined compatibility matrix for Quality × FrameRate × Stabilization × DynamicRange (SDR active).
 * Never fabricates combined support (such as 4K@60) without combined hardware/EncoderProfile evidence,
 * and never silently downgrades user selections.
 */
data class VideoCompatibilityMatrix(
    val entries: List<VideoCompatibilityCell> = emptyList(),
    val activeQuality: CameraQuality = CameraQuality.FHD_1080P,
    val activeFrameRate: FrameRate = FrameRate.FPS_30,
    val activeStabilization: VideoStabilizationType = VideoStabilizationType.OFF,
    val activeDynamicRange: String = "SDR",
    val activeCellStatus: CompatibilitySupportStatus = CompatibilitySupportStatus.UNKNOWN
) {
    fun cellFor(quality: CameraQuality, frameRate: FrameRate): VideoCompatibilityCell? =
        entries.firstOrNull { it.quality == quality && it.frameRate == frameRate }

    fun statusFor(quality: CameraQuality, frameRate: FrameRate): CompatibilitySupportStatus =
        cellFor(quality, frameRate)?.status ?: CompatibilitySupportStatus.UNKNOWN

    fun supportedFrameRatesFor(quality: CameraQuality): List<FrameRate> =
        entries.filter { it.quality == quality && it.status == CompatibilitySupportStatus.SUPPORTED }
            .map { it.frameRate }

    fun supportedQualitiesFor(frameRate: FrameRate): List<CameraQuality> =
        entries.filter { it.frameRate == frameRate && it.status == CompatibilitySupportStatus.SUPPORTED }
            .map { it.quality }
}

object VideoCaptureCompatibilityResolver {

    /**
     * Builds a truthful combined matrix from hardware probe results.
     * Rules:
     * 1) If quality is absent from CameraX VideoCapabilities(SDR), all FPS cells for it are UNSUPPORTED.
     * 2) If sensor AE FPS ranges do not cover a requested FPS, it is UNSUPPORTED (unless probe data is missing -> UNKNOWN).
     * 3) For 60 FPS (especially 4K@60), require combined resolution evidence:
     *    - EncoderProfiles defaultVideoProfile frameRate >= 60, OR
     *    - StreamConfigurationMap output size minFrameDuration yielding >= 59 FPS (with matching 60 FPS AE range), OR
     *    - High-speed FPS range explicitly including >= 60 FPS for that resolution.
     *    Without combined evidence, report UNKNOWN rather than guessing SUPPORTED.
     */
    fun buildMatrix(
        capabilities: VideoHardwareCapabilities,
        selectedQuality: CameraQuality,
        selectedFrameRate: FrameRate,
        selectedStabilization: VideoStabilizationType
    ): VideoCompatibilityMatrix {
        if (!capabilities.capabilityProbeSucceeded) {
            val unknownEntries = buildAllUnknownEntries(selectedStabilization)
            return VideoCompatibilityMatrix(
                entries = unknownEntries,
                activeQuality = selectedQuality,
                activeFrameRate = selectedFrameRate,
                activeStabilization = selectedStabilization,
                activeDynamicRange = "SDR",
                activeCellStatus = CompatibilitySupportStatus.UNKNOWN
            )
        }

        val entries = mutableListOf<VideoCompatibilityCell>()
        for (quality in CameraQuality.entries) {
            for (fps in FrameRate.entries) {
                entries.add(
                    evaluateCell(
                        capabilities = capabilities,
                        quality = quality,
                        frameRate = fps,
                        stabilization = selectedStabilization
                    )
                )
            }
        }

        val activeCell = entries.firstOrNull {
            it.quality == selectedQuality && it.frameRate == selectedFrameRate
        }

        return VideoCompatibilityMatrix(
            entries = entries,
            activeQuality = selectedQuality,
            activeFrameRate = selectedFrameRate,
            activeStabilization = selectedStabilization,
            activeDynamicRange = capabilities.dynamicRangeCapabilities.activeRecordingProfile,
            activeCellStatus = activeCell?.status ?: CompatibilitySupportStatus.UNKNOWN
        )
    }

    private fun evaluateCell(
        capabilities: VideoHardwareCapabilities,
        quality: CameraQuality,
        frameRate: FrameRate,
        stabilization: VideoStabilizationType
    ): VideoCompatibilityCell {
        val stabCompat = evaluateStabilizationCompatibility(
            capabilities = capabilities,
            quality = quality,
            frameRate = frameRate,
            stabilization = stabilization
        )

        if (!capabilities.supportedQualities.contains(quality)) {
            return VideoCompatibilityCell(
                quality = quality,
                frameRate = frameRate,
                status = CompatibilitySupportStatus.UNSUPPORTED,
                maxObservedFpsForQuality = null,
                stabilizationCompatibility = stabCompat,
                reasonCode = "QUALITY_UNSUPPORTED"
            )
        }

        val hasFpsRangeProbe = capabilities.supportedFpsRanges.isNotEmpty()
        val sensorSupportsFps = hasFpsRangeProbe && when (frameRate) {
            FrameRate.FPS_60 -> capabilities.supportedFpsRanges.any { it.upper >= 60 }
            FrameRate.FPS_30 -> capabilities.supportedFpsRanges.any { it.lower <= 30 && it.upper >= 30 }
            FrameRate.FPS_24 -> capabilities.supportedFpsRanges.any { it.lower <= 24 && it.upper >= 24 }
        }

        val matchingSize = findBestSizeForQuality(quality, capabilities.supportedOutputSizes)
        val streamMaxFps = matchingSize?.maxFrameRate
        val profileFps = capabilities.qualityProfiles[quality]?.defaultFrameRate
        val hsRangesForSize = matchingSize?.let { sz ->
            capabilities.highSpeedFpsRangesBySize["${sz.width}x${sz.height}"]
        }.orEmpty()
        val hsSupportsFps = hsRangesForSize.any { it.upper >= frameRate.fps }

        val maxObservedFps = listOfNotNull(streamMaxFps, profileFps, hsRangesForSize.maxOfOrNull { it.upper })
            .maxOrNull()

        if (hasFpsRangeProbe && !sensorSupportsFps && !hsSupportsFps) {
            return VideoCompatibilityCell(
                quality = quality,
                frameRate = frameRate,
                status = CompatibilitySupportStatus.UNSUPPORTED,
                maxObservedFpsForQuality = maxObservedFps,
                stabilizationCompatibility = stabCompat,
                reasonCode = "FPS_UNSUPPORTED_BY_SENSOR"
            )
        }

        // Check hard per-resolution minFrameDuration upper bound from StreamConfigurationMap
        if (streamMaxFps != null && streamMaxFps < frameRate.fps - 1 && !hsSupportsFps) {
            return VideoCompatibilityCell(
                quality = quality,
                frameRate = frameRate,
                status = CompatibilitySupportStatus.UNSUPPORTED,
                maxObservedFpsForQuality = maxObservedFps,
                stabilizationCompatibility = stabCompat,
                reasonCode = "RESOLUTION_FPS_DURATION_LIMIT"
            )
        }

        // For 60 FPS (especially UHD 4K@60), never infer from independent lists without combined proof
        if (frameRate == FrameRate.FPS_60) {
            val combined60FpsConfirmed = (profileFps != null && profileFps >= 59) ||
                (streamMaxFps != null && streamMaxFps >= 59 && sensorSupportsFps) ||
                hsSupportsFps

            return if (combined60FpsConfirmed) {
                VideoCompatibilityCell(
                    quality = quality,
                    frameRate = frameRate,
                    status = CompatibilitySupportStatus.SUPPORTED,
                    maxObservedFpsForQuality = maxObservedFps ?: 60,
                    stabilizationCompatibility = stabCompat,
                    reasonCode = "COMBINED_60FPS_SUPPORTED"
                )
            } else {
                VideoCompatibilityCell(
                    quality = quality,
                    frameRate = frameRate,
                    status = CompatibilitySupportStatus.UNKNOWN,
                    maxObservedFpsForQuality = maxObservedFps,
                    stabilizationCompatibility = stabCompat,
                    reasonCode = if (quality == CameraQuality.UHD_4K) {
                        "COMBINED_4K_60FPS_UNVERIFIED"
                    } else {
                        "COMBINED_60FPS_UNVERIFIED"
                    }
                )
            }
        }

        // 24 FPS and 30 FPS checks
        if (!hasFpsRangeProbe && streamMaxFps == null && profileFps == null) {
            return VideoCompatibilityCell(
                quality = quality,
                frameRate = frameRate,
                status = CompatibilitySupportStatus.UNKNOWN,
                maxObservedFpsForQuality = null,
                stabilizationCompatibility = stabCompat,
                reasonCode = "COMBINED_FPS_METADATA_MISSING"
            )
        }

        val combinedStandardFpsSupported =
            (profileFps != null && profileFps >= frameRate.fps - 1 && (!hasFpsRangeProbe || sensorSupportsFps)) ||
                (streamMaxFps != null && streamMaxFps >= frameRate.fps - 1 && (!hasFpsRangeProbe || sensorSupportsFps)) ||
                (frameRate == FrameRate.FPS_30 && capabilities.supportedQualities.contains(quality) && (!hasFpsRangeProbe || sensorSupportsFps)) ||
                (sensorSupportsFps && capabilities.supportedQualities.contains(quality))

        return if (combinedStandardFpsSupported) {
            VideoCompatibilityCell(
                quality = quality,
                frameRate = frameRate,
                status = CompatibilitySupportStatus.SUPPORTED,
                maxObservedFpsForQuality = maxObservedFps,
                stabilizationCompatibility = stabCompat,
                reasonCode = "COMBINED_SUPPORTED"
            )
        } else {
            VideoCompatibilityCell(
                quality = quality,
                frameRate = frameRate,
                status = CompatibilitySupportStatus.UNKNOWN,
                maxObservedFpsForQuality = maxObservedFps,
                stabilizationCompatibility = stabCompat,
                reasonCode = "COMBINED_UNVERIFIED"
            )
        }
    }

    private fun evaluateStabilizationCompatibility(
        capabilities: VideoHardwareCapabilities,
        quality: CameraQuality,
        frameRate: FrameRate,
        stabilization: VideoStabilizationType
    ): CompatibilitySupportStatus {
        if (stabilization == VideoStabilizationType.OFF) {
            return if (capabilities.supportedQualities.contains(quality)) {
                CompatibilitySupportStatus.SUPPORTED
            } else {
                CompatibilitySupportStatus.UNSUPPORTED
            }
        }
        if (stabilization == VideoStabilizationType.OPTICAL) {
            return CompatibilitySupportStatus.UNSUPPORTED
        }
        if (!capabilities.stabilizationCapabilities.isUserControlSupported) {
            return CompatibilitySupportStatus.UNSUPPORTED
        }
        // Camera2 does not universally expose whether EIS disables itself at 60fps or 4K;
        // mark high-throughput modes honestly as UNKNOWN unless confirmed at runtime.
        return if (frameRate == FrameRate.FPS_60 || quality == CameraQuality.UHD_4K) {
            CompatibilitySupportStatus.UNKNOWN
        } else {
            CompatibilitySupportStatus.SUPPORTED
        }
    }

    private fun findBestSizeForQuality(
        quality: CameraQuality,
        sizes: List<VideoOutputSize>
    ): VideoOutputSize? {
        if (sizes.isEmpty()) return null
        val targetShortEdge = quality.height
        val exactShortEdge = sizes.filter { min(it.width, it.height) == targetShortEdge }
        if (exactShortEdge.isNotEmpty()) {
            return exactShortEdge.maxByOrNull { size ->
                val aspectScore = if (size.width * 9 == size.height * 16) 1 else 0
                aspectScore * 1_000_000_000L + (size.width.toLong() * size.height.toLong())
            }
        }
        return null
    }

    private fun buildAllUnknownEntries(stabilization: VideoStabilizationType): List<VideoCompatibilityCell> {
        return buildList {
            for (q in CameraQuality.entries) {
                for (f in FrameRate.entries) {
                    add(
                        VideoCompatibilityCell(
                            quality = q,
                            frameRate = f,
                            status = CompatibilitySupportStatus.UNKNOWN,
                            maxObservedFpsForQuality = null,
                            stabilizationCompatibility = CompatibilitySupportStatus.UNKNOWN,
                            reasonCode = "PROBE_UNAVAILABLE"
                        )
                    )
                }
            }
        }
    }
}
