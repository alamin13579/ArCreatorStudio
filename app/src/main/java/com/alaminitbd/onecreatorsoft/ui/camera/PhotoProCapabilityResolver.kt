package com.alaminitbd.onecreatorsoft.ui.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class ProIsoValidation(
    val resolvedIso: Int?,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class ProShutterValidation(
    val resolvedShutterNs: Long?,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class ProFocusValidation(
    val resolvedDiopters: Float?,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class ProWhiteBalanceValidation(
    val resolvedMode: PhotoWhiteBalanceMode,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class EffectiveManualExposurePair(
    val iso: Int,
    val shutterNs: Long,
    val isIsoAutoAssisted: Boolean,
    val isShutterAutoAssisted: Boolean
)

data class ProSettingsRevalidationResult(
    val validatedSettings: PhotoProSettings,
    val notices: List<String>
)

/**
 * Pure-JVM capability detection, range clamping, shutter speed formatting,
 * Auto/Pro state transitions, and Camera2 request confirmation helpers.
 */
object PhotoProCapabilityResolver {

    /**
     * Standard DSLR shutter steps in nanoseconds (1/4000s to 30s).
     * Only steps strictly inside the hardware SENSOR_INFO_EXPOSURE_TIME_RANGE are exposed.
     */
    val STANDARD_SHUTTER_PRESETS_NS: List<Long> = listOf(
        250_000L,           // 1/4000s
        500_000L,           // 1/2000s
        1_000_000L,         // 1/1000s
        2_000_000L,         // 1/500s
        4_000_000L,         // 1/250s
        8_000_000L,         // 1/125s
        16_666_667L,        // 1/60s
        33_333_333L,        // 1/30s
        66_666_667L,        // 1/15s
        125_000_000L,       // 1/8s
        250_000_000L,       // 1/4s
        500_000_000L,       // 1/2s
        1_000_000_000L,     // 1s
        2_000_000_000L,     // 2s
        4_000_000_000L,     // 4s
        8_000_000_000L,     // 8s
        15_000_000_000L,    // 15s
        30_000_000_000L     // 30s
    )

    fun mapHardwareLevel(rawLevel: Int?): Camera2HardwareLevel = when (rawLevel) {
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> Camera2HardwareLevel.LEGACY
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> Camera2HardwareLevel.LIMITED
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> Camera2HardwareLevel.FULL
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> Camera2HardwareLevel.LEVEL_3
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> Camera2HardwareLevel.EXTERNAL
        else -> Camera2HardwareLevel.UNKNOWN
    }

    fun buildCapabilities(
        lensFacing: CameraLensFacing,
        hardwareLevelRaw: Int?,
        availableCapabilities: IntArray?,
        isoLower: Int?,
        isoUpper: Int?,
        exposureNsLower: Long?,
        exposureNsUpper: Long?,
        minFocusDistanceDiopters: Float?,
        hyperfocalDistanceDiopters: Float?,
        availableAfModes: IntArray?,
        availableAeModes: IntArray?,
        availableAwbModes: IntArray?,
        aeLockAvailable: Boolean?,
        focalLengthsMm: FloatArray?,
        maxDigitalZoom: Float?
    ): PhotoProCapabilities {
        val level = mapHardwareLevel(hardwareLevelRaw)
        val capSet = availableCapabilities?.toSet() ?: emptySet()
        val afSet = availableAfModes?.toSet() ?: emptySet()
        val aeSet = availableAeModes?.toSet() ?: emptySet()
        val awbSet = availableAwbModes?.toSet() ?: emptySet()

        val hasManualSensor = capSet.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val hasManualPost = capSet.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING)
        val hasRaw = capSet.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)

        val isoRange = if (isoLower != null && isoUpper != null && isoLower > 0 && isoUpper >= isoLower) {
            isoLower..isoUpper
        } else null

        val exposureRange = if (exposureNsLower != null && exposureNsUpper != null && exposureNsLower > 0L && exposureNsUpper >= exposureNsLower) {
            exposureNsLower..exposureNsUpper
        } else null

        val minFocus = minFocusDistanceDiopters?.takeIf { it > 0f } ?: 0f
        val hyperfocal = hyperfocalDistanceDiopters?.takeIf { it > 0f } ?: 0f

        val aeOffSupported = aeSet.isEmpty() || aeSet.contains(CaptureRequest.CONTROL_AE_MODE_OFF)
        val afOffSupported = afSet.contains(CaptureRequest.CONTROL_AF_MODE_OFF)

        val isManualIsoSupported = hasManualSensor && aeOffSupported && isoRange != null && isoRange.last > isoRange.first
        val isManualShutterSupported = hasManualSensor && aeOffSupported && exposureRange != null && exposureRange.last > exposureRange.first
        val isManualFocusSupported = minFocus > 0f && afOffSupported

        val isAeLockSupported = aeLockAvailable == true
        val isAfLockSupported = afSet.contains(CaptureRequest.CONTROL_AF_MODE_AUTO) ||
            afSet.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)

        val supportedWb = detectSupportedWhiteBalanceModes(availableAwbModes)

        return PhotoProCapabilities(
            lensFacing = lensFacing,
            hardwareLevel = level,
            hasManualSensorCapability = hasManualSensor,
            hasManualPostProcessingCapability = hasManualPost,
            hasRawCapability = hasRaw,
            isoRange = isoRange,
            exposureTimeRangeNs = exposureRange,
            minFocusDistanceDiopters = minFocus,
            hyperfocalDistanceDiopters = hyperfocal,
            availableAfModes = afSet,
            availableAeModes = aeSet,
            availableAwbModes = awbSet,
            supportedWhiteBalanceModes = supportedWb,
            isAeLockSupported = isAeLockSupported,
            isAfLockSupported = isAfLockSupported,
            isManualIsoSupported = isManualIsoSupported,
            isManualShutterSupported = isManualShutterSupported,
            isManualFocusSupported = isManualFocusSupported,
            // Android Camera2 has no standardized Kelvin color temperature request key
            isKelvinManualWbSupported = false,
            focalLengthsMm = focalLengthsMm?.toList() ?: emptyList(),
            maxDigitalZoom = maxDigitalZoom?.takeIf { it >= 1.0f } ?: 1.0f
        )
    }

    fun detectSupportedWhiteBalanceModes(availableAwbModes: IntArray?): List<PhotoWhiteBalanceMode> {
        if (availableAwbModes == null || availableAwbModes.isEmpty()) {
            return listOf(PhotoWhiteBalanceMode.AUTO)
        }
        val modeSet = availableAwbModes.toSet()
        val supported = PhotoWhiteBalanceMode.entries.filter { modeSet.contains(it.camera2AwbMode) }
        return if (supported.contains(PhotoWhiteBalanceMode.AUTO)) {
            supported
        } else if (supported.isNotEmpty()) {
            listOf(PhotoWhiteBalanceMode.AUTO) + supported
        } else {
            listOf(PhotoWhiteBalanceMode.AUTO)
        }
    }

    fun supportedShutterPresets(capabilities: PhotoProCapabilities): List<Long> {
        val range = capabilities.exposureTimeRangeNs ?: return emptyList()
        if (!capabilities.isManualShutterSupported) return emptyList()
        val inRange = STANDARD_SHUTTER_PRESETS_NS.filter { it in range.first..range.last }.toMutableList()
        // Include exact hardware bounds if not closely covered so user can reach true min/max shutter
        if (inRange.none { abs(it - range.first) <= range.first * 0.08 }) {
            inRange.add(0, range.first)
        }
        if (inRange.none { abs(it - range.last) <= range.last * 0.08 }) {
            inRange.add(range.last)
        }
        return inRange.distinct().sorted()
    }

    fun validateIso(desiredIso: Int?, capabilities: PhotoProCapabilities): ProIsoValidation {
        if (desiredIso == null) {
            return ProIsoValidation(resolvedIso = null, didFallback = false)
        }
        val range = capabilities.isoRange
        if (!capabilities.isManualIsoSupported || range == null) {
            return ProIsoValidation(
                resolvedIso = null,
                didFallback = true,
                noticeMessage = "Manual ISO is unsupported on this camera sensor. Using Auto ISO."
            )
        }
        val clamped = desiredIso.coerceIn(range.first, range.last)
        return ProIsoValidation(
            resolvedIso = clamped,
            didFallback = clamped != desiredIso,
            noticeMessage = if (clamped != desiredIso) {
                "ISO $desiredIso clamped to hardware range (${range.first}–${range.last})."
            } else null
        )
    }

    fun validateShutterNs(desiredNs: Long?, capabilities: PhotoProCapabilities): ProShutterValidation {
        if (desiredNs == null) {
            return ProShutterValidation(resolvedShutterNs = null, didFallback = false)
        }
        val range = capabilities.exposureTimeRangeNs
        if (!capabilities.isManualShutterSupported || range == null) {
            return ProShutterValidation(
                resolvedShutterNs = null,
                didFallback = true,
                noticeMessage = "Manual Shutter Speed is unsupported on this camera sensor. Using Auto Exposure."
            )
        }
        val clamped = desiredNs.coerceIn(range.first, range.last)
        return ProShutterValidation(
            resolvedShutterNs = clamped,
            didFallback = clamped != desiredNs,
            noticeMessage = if (clamped != desiredNs) {
                "Shutter ${formatShutterSpeed(desiredNs)} clamped to hardware range (${formatShutterSpeed(range.first)}–${formatShutterSpeed(range.last)})."
            } else null
        )
    }

    fun validateFocusDiopters(desiredDiopters: Float?, capabilities: PhotoProCapabilities): ProFocusValidation {
        if (desiredDiopters == null) {
            return ProFocusValidation(resolvedDiopters = null, didFallback = false)
        }
        if (!capabilities.isManualFocusSupported || capabilities.minFocusDistanceDiopters <= 0f) {
            return ProFocusValidation(
                resolvedDiopters = null,
                didFallback = true,
                noticeMessage = "Manual Focus is unsupported on this lens (fixed focus or AF-only). Using Auto Focus."
            )
        }
        val clamped = desiredDiopters.coerceIn(0f, capabilities.minFocusDistanceDiopters)
        return ProFocusValidation(
            resolvedDiopters = clamped,
            didFallback = abs(clamped - desiredDiopters) > 0.0001f,
            noticeMessage = null
        )
    }

    fun validateWhiteBalance(
        desired: PhotoWhiteBalanceMode,
        capabilities: PhotoProCapabilities
    ): ProWhiteBalanceValidation {
        val supported = capabilities.supportedWhiteBalanceModes.ifEmpty { listOf(PhotoWhiteBalanceMode.AUTO) }
        return if (supported.contains(desired)) {
            ProWhiteBalanceValidation(resolvedMode = desired, didFallback = false)
        } else {
            ProWhiteBalanceValidation(
                resolvedMode = PhotoWhiteBalanceMode.AUTO,
                didFallback = true,
                noticeMessage = "${desired.fallbackLabel} white balance is unsupported on this lens. Reset to Auto."
            )
        }
    }

    /**
     * Re-validates persisted or active Pro settings when capabilities change (e.g., lens flip).
     */
    fun validateProSettingsForCamera(
        settings: PhotoProSettings,
        capabilities: PhotoProCapabilities
    ): ProSettingsRevalidationResult {
        val notices = mutableListOf<String>()

        val isoRes = validateIso(settings.manualIso, capabilities)
        isoRes.noticeMessage?.let { notices.add(it) }

        val shutterRes = validateShutterNs(settings.manualShutterNs, capabilities)
        shutterRes.noticeMessage?.let { notices.add(it) }

        val focusRes = validateFocusDiopters(settings.manualFocusDiopters, capabilities)
        focusRes.noticeMessage?.let { notices.add(it) }

        val wbRes = validateWhiteBalance(settings.whiteBalance, capabilities)
        wbRes.noticeMessage?.let { notices.add(it) }

        val validAeLock = settings.aeLocked && capabilities.isAeLockSupported &&
            isoRes.resolvedIso == null && shutterRes.resolvedShutterNs == null
        val validAfLock = settings.afLocked && capabilities.isAfLockSupported &&
            focusRes.resolvedDiopters == null

        return ProSettingsRevalidationResult(
            validatedSettings = settings.copy(
                manualIso = isoRes.resolvedIso,
                manualShutterNs = shutterRes.resolvedShutterNs,
                manualFocusDiopters = focusRes.resolvedDiopters,
                whiteBalance = wbRes.resolvedMode,
                aeLocked = validAeLock,
                afLocked = validAfLock
            ),
            notices = notices
        )
    }

    /**
     * Camera2 requires BOTH SENSOR_SENSITIVITY and SENSOR_EXPOSURE_TIME when CONTROL_AE_MODE_OFF
     * is active. If only ISO or only Shutter is manual, computes an EV-assisted companion value
     * from the latest metered auto exposure within hardware bounds.
     */
    fun computeEffectiveManualExposurePair(
        manualIso: Int?,
        manualShutterNs: Long?,
        meteredIso: Int?,
        meteredShutterNs: Long?,
        capabilities: PhotoProCapabilities
    ): EffectiveManualExposurePair? {
        if (manualIso == null && manualShutterNs == null) return null
        val isoRange = capabilities.isoRange ?: return null
        val expRange = capabilities.exposureTimeRangeNs ?: return null
        if (!capabilities.isManualIsoSupported && !capabilities.isManualShutterSupported) return null

        val refIso = (meteredIso ?: 200).coerceIn(isoRange.first, isoRange.last)
        val refExp = (meteredShutterNs ?: 16_666_667L).coerceIn(expRange.first, expRange.last)
        val refEvProduct = refIso.toDouble() * refExp.toDouble()

        return when {
            manualIso != null && manualShutterNs != null -> {
                EffectiveManualExposurePair(
                    iso = manualIso.coerceIn(isoRange.first, isoRange.last),
                    shutterNs = manualShutterNs.coerceIn(expRange.first, expRange.last),
                    isIsoAutoAssisted = false,
                    isShutterAutoAssisted = false
                )
            }
            manualIso != null -> {
                val clampedIso = manualIso.coerceIn(isoRange.first, isoRange.last)
                val targetShutter = (refEvProduct / clampedIso.toDouble()).roundToLong()
                    .coerceIn(expRange.first, expRange.last)
                EffectiveManualExposurePair(
                    iso = clampedIso,
                    shutterNs = targetShutter,
                    isIsoAutoAssisted = false,
                    isShutterAutoAssisted = true
                )
            }
            else -> {
                val clampedShutter = manualShutterNs!!.coerceIn(expRange.first, expRange.last)
                val targetIso = (refEvProduct / clampedShutter.toDouble()).roundToInt()
                    .coerceIn(isoRange.first, isoRange.last)
                EffectiveManualExposurePair(
                    iso = targetIso,
                    shutterNs = clampedShutter,
                    isIsoAutoAssisted = true,
                    isShutterAutoAssisted = false
                )
            }
        }
    }

    /**
     * Confirms whether Camera2 CaptureResult genuinely applied requested manual AE settings.
     */
    fun verifyManualExposureConfirmed(
        requestedManualAe: Boolean,
        requestedIso: Int?,
        requestedShutterNs: Long?,
        observedAeMode: Int?,
        observedIso: Int?,
        observedShutterNs: Long?
    ): Boolean {
        if (!requestedManualAe) return false
        if (observedAeMode != CaptureRequest.CONTROL_AE_MODE_OFF) return false

        val isoMatches = if (requestedIso != null && observedIso != null) {
            abs(observedIso - requestedIso) <= (requestedIso * 0.2f).coerceAtLeast(25f)
        } else requestedIso == null

        val shutterMatches = if (requestedShutterNs != null && observedShutterNs != null) {
            abs(observedShutterNs - requestedShutterNs) <= (requestedShutterNs * 0.25).coerceAtLeast(100_000.0)
        } else requestedShutterNs == null

        return isoMatches && shutterMatches
    }

    fun verifyManualFocusConfirmed(
        requestedManualFocus: Boolean,
        requestedDiopters: Float?,
        observedAfMode: Int?,
        observedFocusDiopters: Float?
    ): Boolean {
        if (!requestedManualFocus) return false
        if (observedAfMode != CaptureRequest.CONTROL_AF_MODE_OFF) return false
        if (requestedDiopters != null && observedFocusDiopters != null) {
            return abs(observedFocusDiopters - requestedDiopters) <= 0.35f
        }
        return true
    }

    fun formatShutterSpeed(ns: Long?): String {
        if (ns == null || ns <= 0L) return "Auto"
        val seconds = ns / 1_000_000_000.0
        return if (seconds >= 0.45) {
            if (abs(seconds - seconds.roundToInt()) < 0.08 && seconds >= 1.0) {
                "${seconds.roundToInt()}s"
            } else {
                String.format(Locale.US, "%.1fs", seconds)
            }
        } else {
            val denom = (1_000_000_000.0 / ns.toDouble()).roundToInt().coerceAtLeast(2)
            "1/${denom}s"
        }
    }

    fun formatFocusDistance(diopters: Float?): String {
        if (diopters == null) return "AF"
        if (diopters <= 0.05f) return "∞"
        val meters = 1.0f / diopters
        return if (meters >= 1.0f) {
            String.format(Locale.US, "%.2fm", meters)
        } else {
            val cm = (meters * 100f).roundToInt().coerceAtLeast(1)
            "${cm}cm"
        }
    }
}
