package com.alaminitbd.onecreatorsoft.ui.camera

import android.hardware.camera2.CaptureRequest
import android.util.Range

data class FpsResolution(
    val resolvedFrameRate: FrameRate,
    val appliedRange: Range<Int>?,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class WhiteBalanceResolution(
    val resolvedMode: WhiteBalanceMode,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

/**
 * Pure, JVM-unit-testable capability resolver for Camera2/CameraX FPS ranges
 * and AWB white balance modes. Never invents unsupported hardware capabilities.
 */
object CameraCapabilityResolver {

    fun detectSupportedFrameRates(availableFpsRanges: List<Range<Int>>): List<FrameRate> {
        if (availableFpsRanges.isEmpty()) {
            return listOf(FrameRate.FPS_30)
        }

        val detected = mutableListOf<FrameRate>()
        val has60 = availableFpsRanges.any { it.upper >= 60 }
        val has30 = availableFpsRanges.any { it.lower <= 30 && it.upper >= 30 }
        val has24 = availableFpsRanges.any { it.lower <= 24 && it.upper >= 24 }

        if (has60) detected.add(FrameRate.FPS_60)
        if (has30) detected.add(FrameRate.FPS_30)
        if (has24) detected.add(FrameRate.FPS_24)

        return if (detected.isNotEmpty()) detected else listOf(FrameRate.FPS_30)
    }

    fun resolveTargetFpsRange(
        desired: FrameRate,
        availableFpsRanges: List<Range<Int>>
    ): FpsResolution {
        val supported = detectSupportedFrameRates(availableFpsRanges)
        val fallbackRate = supported.firstOrNull { it == FrameRate.FPS_30 }
            ?: supported.firstOrNull()
            ?: FrameRate.FPS_30

        val didFallback = !supported.contains(desired)
        val resolvedRate = if (didFallback) fallbackRate else desired

        val selectedRange = findBestMatchingRange(resolvedRate.fps, availableFpsRanges)
        val notice = if (didFallback) {
            "${desired.label} is unsupported on this camera sensor. Using ${resolvedRate.label}."
        } else null

        return FpsResolution(
            resolvedFrameRate = resolvedRate,
            appliedRange = selectedRange,
            didFallback = didFallback,
            noticeMessage = notice
        )
    }

    /**
     * Picks the tightest hardware-advertised AE FPS range matching [targetFps]:
     * 1) Exact fixed range [fps, fps]
     * 2) Variable range whose upper bound equals [fps] and lower <= fps (highest lower bound wins)
     * 3) Any spanning range (lower <= fps <= upper), lowest upper bound first
     */
    fun findBestMatchingRange(
        targetFps: Int,
        availableFpsRanges: List<Range<Int>>
    ): Range<Int>? {
        if (availableFpsRanges.isEmpty()) return null

        availableFpsRanges.firstOrNull { it.lower == targetFps && it.upper == targetFps }?.let {
            return it
        }

        availableFpsRanges
            .filter { it.upper == targetFps && it.lower <= targetFps }
            .maxByOrNull { it.lower }
            ?.let { return it }

        return availableFpsRanges
            .filter { it.lower <= targetFps && it.upper >= targetFps }
            .minWithOrNull(compareBy<Range<Int>> { it.upper }.thenByDescending { it.lower })
    }

    fun detectSupportedWhiteBalanceModes(availableAwbModes: IntArray?): List<WhiteBalanceMode> {
        if (availableAwbModes == null || availableAwbModes.isEmpty()) {
            return listOf(WhiteBalanceMode.AUTO)
        }

        val modeSet = availableAwbModes.toSet()
        val supported = WhiteBalanceMode.entries.filter { modeSet.contains(it.camera2AwbMode) }
        return if (supported.contains(WhiteBalanceMode.AUTO)) {
            supported
        } else if (supported.isNotEmpty()) {
            listOf(WhiteBalanceMode.AUTO) + supported
        } else {
            listOf(WhiteBalanceMode.AUTO)
        }
    }

    fun resolveWhiteBalanceSelection(
        desired: WhiteBalanceMode,
        supportedModes: List<WhiteBalanceMode>
    ): WhiteBalanceResolution {
        val safeSupported = if (supportedModes.isEmpty()) listOf(WhiteBalanceMode.AUTO) else supportedModes
        return if (safeSupported.contains(desired)) {
            WhiteBalanceResolution(
                resolvedMode = desired,
                didFallback = false,
                noticeMessage = null
            )
        } else {
            WhiteBalanceResolution(
                resolvedMode = WhiteBalanceMode.AUTO,
                didFallback = true,
                noticeMessage = "${desired.fallbackLabel} white balance is unsupported on this camera. Reset to Auto."
            )
        }
    }

    /**
     * Camera2 has no standardized Kelvin integer key without sensor-calibrated CCM/gains matrices;
     * false if reliable hardware color temperature cannot be guaranteed.
     */
    fun isReliableKelvinControlSupported(): Boolean = false

    fun camera2AwbModeValue(mode: WhiteBalanceMode): Int = when (mode) {
        WhiteBalanceMode.AUTO -> CaptureRequest.CONTROL_AWB_MODE_AUTO
        WhiteBalanceMode.DAYLIGHT -> CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT
        WhiteBalanceMode.CLOUDY -> CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
        WhiteBalanceMode.TUNGSTEN -> CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
        WhiteBalanceMode.FLUORESCENT -> CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT
    }
}
