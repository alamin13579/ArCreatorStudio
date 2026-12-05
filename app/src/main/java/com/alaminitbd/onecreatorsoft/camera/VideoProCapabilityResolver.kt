package com.alaminitbd.onecreatorsoft.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.util.Log
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import com.alaminitbd.onecreatorsoft.ui.camera.Camera2HardwareLevel
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoProCapabilityResolver
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class VideoIsoValidation(
    val resolvedIso: Int?,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class VideoShutterValidation(
    val resolvedShutterNs: Long?,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class VideoFocusValidation(
    val resolvedDiopters: Float?,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class VideoWhiteBalanceValidation(
    val resolvedMode: VideoProWhiteBalanceMode,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class VideoEffectiveExposurePair(
    val iso: Int,
    val shutterNs: Long,
    val isIsoAutoAssisted: Boolean,
    val isShutterAutoAssisted: Boolean
)

data class VideoProRevalidationResult(
    val validatedSettings: VideoProSettings,
    val notices: List<String>,
    val hadAdjustment: Boolean
)

/**
 * Hardware-truthful Video Pro capability detector, FPS-bounded shutter resolver,
 * range clamp/validator, and formatting utilities.
 */
object VideoProCapabilityResolver {
    private const val TAG = "VideoProCapResolver"

    const val REASON_KELVIN_WB_UNAVAILABLE =
        "Manual Kelvin white balance is unavailable in this recording pipeline."

    /**
     * Standard cinema / video shutter steps in nanoseconds (1/8000s up to 1/15s).
     * Always filtered strictly to hardware SENSOR_INFO_EXPOSURE_TIME_RANGE AND active FPS ceiling.
     */
    val STANDARD_VIDEO_SHUTTER_PRESETS_NS: List<Long> = listOf(
        125_000L,       // 1/8000s
        250_000L,       // 1/4000s
        500_000L,       // 1/2000s
        1_000_000L,     // 1/1000s
        2_000_000L,     // 1/500s
        4_000_000L,     // 1/250s
        8_000_000L,     // 1/125s
        10_000_000L,    // 1/100s
        16_666_666L,    // 1/60s
        20_000_000L,    // 1/50s
        33_333_333L,    // 1/30s
        40_000_000L,    // 1/25s
        41_666_666L,    // 1/24s
        66_666_667L     // 1/15s (excluded unless activeFps <= 15)
    )

    /**
     * Maximum safe video shutter duration for [activeFrameRateFps] so exposure never exceeds frame interval.
     */
    fun maximumExposureTimeNs(activeFrameRateFps: Int): Long {
        val safeFps = activeFrameRateFps.coerceAtLeast(1)
        return 1_000_000_000L / safeFps.toLong()
    }

    /**
     * Pure-JVM builder for Video Pro capabilities — safe in unit tests without Camera2 HAL.
     */
    fun buildFromInputs(
        cameraId: String? = null,
        lensFacing: CameraLensFacing = CameraLensFacing.BACK,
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
        focalLengthsMm: FloatArray? = null,
        activeFrameRateFps: Int = 30,
        probeSucceeded: Boolean = true
    ): VideoProCapabilities {
        val safeFps = activeFrameRateFps.coerceAtLeast(1)
        val fpsMaxNs = maximumExposureTimeNs(safeFps)

        if (!probeSucceeded) {
            return VideoProCapabilities(
                lensFacing = lensFacing,
                cameraId = cameraId?.takeIf { it.isNotBlank() },
                hardwareLevel = Camera2HardwareLevel.UNKNOWN,
                probeSucceeded = false,
                hasManualSensorCapability = false,
                isoSupport = VideoProSupportStatus.UNKNOWN,
                isoRange = null,
                shutterSupport = VideoProSupportStatus.UNKNOWN,
                hardwareExposureTimeRangeNs = null,
                activeFrameRateFps = safeFps,
                maxExposureTimeForFpsNs = fpsMaxNs,
                effectiveExposureTimeRangeNs = null,
                supportedShutterPresetsNs = emptyList(),
                manualFocusSupport = VideoProSupportStatus.UNKNOWN,
                isFixedFocus = false,
                minFocusDistanceDiopters = 0f,
                hyperfocalDistanceDiopters = 0f,
                whiteBalanceSupport = VideoProSupportStatus.UNKNOWN,
                availableAwbModes = emptySet(),
                supportedWhiteBalanceModes = listOf(VideoProWhiteBalanceMode.AUTO),
                isKelvinManualWbSupported = false,
                kelvinManualWbUnavailableReason = REASON_KELVIN_WB_UNAVAILABLE,
                aeLockSupport = VideoProSupportStatus.UNKNOWN,
                afLockSupport = VideoProSupportStatus.UNKNOWN,
                availableAeModes = emptySet(),
                availableAfModes = emptySet(),
                preferredAutoAfMode = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
                limitationCodes = listOf("VIDEO_PRO_PROBE_UNAVAILABLE", "VIDEO_PRO_KELVIN_WB_UNAVAILABLE"),
                focalLengthsMm = emptyList()
            )
        }

        val hwLevel = PhotoProCapabilityResolver.mapHardwareLevel(hardwareLevelRaw)
        val capSet = availableCapabilities?.toSet() ?: emptySet()
        val afSet = availableAfModes?.toSet() ?: emptySet()
        val aeSet = availableAeModes?.toSet() ?: emptySet()
        val awbSet = availableAwbModes?.toSet() ?: emptySet()

        val hasManualSensor =
            capSet.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val aeOffSupported = aeSet.contains(CaptureRequest.CONTROL_AE_MODE_OFF)
        val afOffSupported = afSet.contains(CaptureRequest.CONTROL_AF_MODE_OFF)

        val isoRange = if (isoLower != null && isoUpper != null && isoLower > 0 && isoUpper > isoLower) {
            isoLower..isoUpper
        } else {
            null
        }
        val isoSupport = when {
            availableCapabilities == null || availableAeModes == null -> VideoProSupportStatus.UNKNOWN
            hasManualSensor && aeOffSupported && isoRange != null -> VideoProSupportStatus.SUPPORTED
            else -> VideoProSupportStatus.UNSUPPORTED
        }

        val hwExposureRange =
            if (exposureNsLower != null && exposureNsUpper != null &&
                exposureNsLower > 0L && exposureNsUpper > exposureNsLower
            ) {
                exposureNsLower..exposureNsUpper
            } else {
                null
            }

        val effectiveExposureRange = if (
            hwExposureRange != null &&
            hwExposureRange.first < fpsMaxNs
        ) {
            val cappedUpper = min(hwExposureRange.last, fpsMaxNs)
            if (cappedUpper > hwExposureRange.first) {
                hwExposureRange.first..cappedUpper
            } else {
                null
            }
        } else {
            null
        }

        val shutterSupport = when {
            availableCapabilities == null || availableAeModes == null -> VideoProSupportStatus.UNKNOWN
            hasManualSensor && aeOffSupported && effectiveExposureRange != null -> VideoProSupportStatus.SUPPORTED
            else -> VideoProSupportStatus.UNSUPPORTED
        }

        val shutterPresets = if (shutterSupport == VideoProSupportStatus.SUPPORTED && effectiveExposureRange != null) {
            buildShutterPresets(effectiveExposureRange)
        } else {
            emptyList()
        }

        val fixedFocus = minFocusDistanceDiopters != null && minFocusDistanceDiopters <= 0f
        val minFocus = minFocusDistanceDiopters?.takeIf { it > 0f } ?: 0f
        val hyperfocal = hyperfocalDistanceDiopters?.takeIf { it > 0f } ?: 0f
        val manualFocusSupport = when {
            minFocusDistanceDiopters == null || availableAfModes == null -> VideoProSupportStatus.UNKNOWN
            minFocus > 0f && afOffSupported -> VideoProSupportStatus.SUPPORTED
            else -> VideoProSupportStatus.UNSUPPORTED
        }

        val supportedWb = detectSupportedWhiteBalanceModes(availableAwbModes)
        val wbSupport = when {
            availableAwbModes == null -> VideoProSupportStatus.UNKNOWN
            supportedWb.size > 1 -> VideoProSupportStatus.SUPPORTED
            else -> VideoProSupportStatus.UNSUPPORTED
        }

        val aeLockSupport = when (aeLockAvailable) {
            null -> VideoProSupportStatus.UNKNOWN
            true -> VideoProSupportStatus.SUPPORTED
            false -> VideoProSupportStatus.UNSUPPORTED
        }

        val afLockSupport = when {
            availableAfModes == null -> VideoProSupportStatus.UNKNOWN
            afSet.contains(CaptureRequest.CONTROL_AF_MODE_AUTO) ||
                afSet.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO) ||
                afSet.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) ->
                VideoProSupportStatus.SUPPORTED
            else -> VideoProSupportStatus.UNSUPPORTED
        }

        val preferredAutoAfMode = resolvePreferredVideoAutoAfMode(afSet)

        val limitations = buildLimitationCodes(
            hardwareLevel = hwLevel,
            hasManualSensor = hasManualSensor,
            isoSupport = isoSupport,
            shutterSupport = shutterSupport,
            manualFocusSupport = manualFocusSupport,
            isFixedFocus = fixedFocus,
            wbSupport = wbSupport,
            aeLockSupport = aeLockSupport,
            afLockSupport = afLockSupport
        )

        return VideoProCapabilities(
            lensFacing = lensFacing,
            cameraId = cameraId?.takeIf { it.isNotBlank() },
            hardwareLevel = hwLevel,
            probeSucceeded = true,
            hasManualSensorCapability = hasManualSensor,
            isoSupport = isoSupport,
            isoRange = isoRange,
            shutterSupport = shutterSupport,
            hardwareExposureTimeRangeNs = hwExposureRange,
            activeFrameRateFps = safeFps,
            maxExposureTimeForFpsNs = fpsMaxNs,
            effectiveExposureTimeRangeNs = effectiveExposureRange,
            supportedShutterPresetsNs = shutterPresets,
            manualFocusSupport = manualFocusSupport,
            isFixedFocus = fixedFocus,
            minFocusDistanceDiopters = minFocus,
            hyperfocalDistanceDiopters = hyperfocal,
            whiteBalanceSupport = wbSupport,
            availableAwbModes = awbSet,
            supportedWhiteBalanceModes = supportedWb,
            isKelvinManualWbSupported = false,
            kelvinManualWbUnavailableReason = REASON_KELVIN_WB_UNAVAILABLE,
            aeLockSupport = aeLockSupport,
            afLockSupport = afLockSupport,
            availableAeModes = aeSet,
            availableAfModes = afSet,
            preferredAutoAfMode = preferredAutoAfMode,
            limitationCodes = limitations,
            focalLengthsMm = focalLengthsMm?.filter { it > 0f }?.distinct() ?: emptyList()
        )
    }

    /**
     * Recomputes FPS-bounded exposure ceiling and supported shutter presets cleanly when video FPS changes.
     */
    fun withActiveFrameRate(
        capabilities: VideoProCapabilities,
        activeFrameRateFps: Int
    ): VideoProCapabilities {
        val safeFps = activeFrameRateFps.coerceAtLeast(1)
        val fpsMaxNs = maximumExposureTimeNs(safeFps)
        if (!capabilities.probeSucceeded) {
            return capabilities.copy(
                activeFrameRateFps = safeFps,
                maxExposureTimeForFpsNs = fpsMaxNs
            )
        }
        val hwRange = capabilities.hardwareExposureTimeRangeNs
        val aeOffSupported = capabilities.availableAeModes.contains(CaptureRequest.CONTROL_AE_MODE_OFF)
        val effectiveRange = if (hwRange != null && hwRange.first < fpsMaxNs) {
            val upper = min(hwRange.last, fpsMaxNs)
            if (upper > hwRange.first) hwRange.first..upper else null
        } else {
            null
        }
        val newShutterSupport = when {
            capabilities.shutterSupport == VideoProSupportStatus.UNKNOWN -> VideoProSupportStatus.UNKNOWN
            capabilities.hasManualSensorCapability && aeOffSupported && effectiveRange != null ->
                VideoProSupportStatus.SUPPORTED
            else -> VideoProSupportStatus.UNSUPPORTED
        }
        val presets = if (newShutterSupport == VideoProSupportStatus.SUPPORTED && effectiveRange != null) {
            buildShutterPresets(effectiveRange)
        } else {
            emptyList()
        }
        return capabilities.copy(
            activeFrameRateFps = safeFps,
            maxExposureTimeForFpsNs = fpsMaxNs,
            effectiveExposureTimeRangeNs = effectiveRange,
            shutterSupport = newShutterSupport,
            supportedShutterPresetsNs = presets
        )
    }

    /**
     * Android Camera2 probe for the active CameraX CameraInfo lens. Must run off main thread or safely caught.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    fun probeCameraProCapabilities(
        cameraInfo: CameraInfo,
        lensFacing: CameraLensFacing,
        activeFrameRateFps: Int = 30
    ): VideoProCapabilities {
        return try {
            val c2Info = Camera2CameraInfo.from(cameraInfo)
            val cameraId = runCatching { c2Info.cameraId }.getOrNull()
            val hwLevel = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
            }.getOrNull()
            val capabilities = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            }.getOrNull()
            val isoRange = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            }.getOrNull()
            val expRange = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
            }.getOrNull()
            val minFocusDist = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
            }.getOrNull()
            val hyperfocalDist = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_HYPERFOCAL_DISTANCE)
            }.getOrNull()
            val afModes = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
            }.getOrNull()
            val aeModes = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)
            }.getOrNull()
            val awbModes = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
            }.getOrNull()
            val aeLockAvailable = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE)
            }.getOrNull()
            val focalLengths = runCatching {
                c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            }.getOrNull()

            buildFromInputs(
                cameraId = cameraId,
                lensFacing = lensFacing,
                hardwareLevelRaw = hwLevel,
                availableCapabilities = capabilities,
                isoLower = isoRange?.lower,
                isoUpper = isoRange?.upper,
                exposureNsLower = expRange?.lower,
                exposureNsUpper = expRange?.upper,
                minFocusDistanceDiopters = minFocusDist,
                hyperfocalDistanceDiopters = hyperfocalDist,
                availableAfModes = afModes,
                availableAeModes = aeModes,
                availableAwbModes = awbModes,
                aeLockAvailable = aeLockAvailable,
                focalLengthsMm = focalLengths,
                activeFrameRateFps = activeFrameRateFps,
                probeSucceeded = true
            )
        } catch (e: Exception) {
            Log.w(TAG, "Camera2 Video Pro capability probe failed for $lensFacing", e)
            buildFromInputs(
                cameraId = null,
                lensFacing = lensFacing,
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
                focalLengthsMm = null,
                activeFrameRateFps = activeFrameRateFps,
                probeSucceeded = false
            )
        }
    }

    fun resolvePreferredVideoAutoAfMode(availableAfModes: Set<Int>): Int {
        return when {
            availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO) ->
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) ->
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_AUTO) ->
                CaptureRequest.CONTROL_AF_MODE_AUTO
            availableAfModes.contains(CaptureRequest.CONTROL_AF_MODE_OFF) ->
                CaptureRequest.CONTROL_AF_MODE_OFF
            else -> CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
        }
    }

    fun detectSupportedWhiteBalanceModes(availableAwbModes: IntArray?): List<VideoProWhiteBalanceMode> {
        if (availableAwbModes == null || availableAwbModes.isEmpty()) {
            return listOf(VideoProWhiteBalanceMode.AUTO)
        }
        val modeSet = availableAwbModes.toSet()
        val supported = VideoProWhiteBalanceMode.entries.filter { modeSet.contains(it.camera2AwbMode) }
        return when {
            supported.contains(VideoProWhiteBalanceMode.AUTO) -> supported
            supported.isNotEmpty() -> listOf(VideoProWhiteBalanceMode.AUTO) + supported
            else -> listOf(VideoProWhiteBalanceMode.AUTO)
        }
    }

    fun validateIso(desiredIso: Int?, capabilities: VideoProCapabilities): VideoIsoValidation {
        if (desiredIso == null) {
            return VideoIsoValidation(resolvedIso = null, didFallback = false)
        }
        val range = capabilities.isoRange
        if (!capabilities.isManualIsoSupported || range == null) {
            return VideoIsoValidation(
                resolvedIso = null,
                didFallback = true,
                noticeMessage = "Manual ISO is unsupported on this camera sensor. Using Auto ISO."
            )
        }
        val clamped = desiredIso.coerceIn(range.first, range.last)
        return VideoIsoValidation(
            resolvedIso = clamped,
            didFallback = clamped != desiredIso,
            noticeMessage = if (clamped != desiredIso) {
                "ISO $desiredIso clamped to sensor range (${range.first}-${range.last})."
            } else {
                null
            }
        )
    }

    fun validateShutterNs(desiredNs: Long?, capabilities: VideoProCapabilities): VideoShutterValidation {
        if (desiredNs == null) {
            return VideoShutterValidation(resolvedShutterNs = null, didFallback = false)
        }
        val range = capabilities.effectiveExposureTimeRangeNs
        if (!capabilities.isManualShutterSupported || range == null) {
            return VideoShutterValidation(
                resolvedShutterNs = null,
                didFallback = true,
                noticeMessage = "Manual Shutter Speed is unsupported on this camera sensor. Using Auto Exposure."
            )
        }
        val clamped = desiredNs.coerceIn(range.first, range.last)
        val wasFpsCapped = desiredNs > capabilities.maxExposureTimeForFpsNs &&
            (capabilities.hardwareExposureTimeRangeNs?.contains(desiredNs) == true)
        return VideoShutterValidation(
            resolvedShutterNs = clamped,
            didFallback = clamped != desiredNs,
            noticeMessage = when {
                wasFpsCapped ->
                    "Shutter ${formatShutterSpeed(desiredNs)} capped to ${formatShutterSpeed(clamped)} for ${capabilities.activeFrameRateFps} FPS."
                clamped != desiredNs ->
                    "Shutter ${formatShutterSpeed(desiredNs)} clamped to range (${formatShutterSpeed(range.first)}-${formatShutterSpeed(range.last)})."
                else -> null
            }
        )
    }

    fun validateFocusDiopters(desiredDiopters: Float?, capabilities: VideoProCapabilities): VideoFocusValidation {
        if (desiredDiopters == null) {
            return VideoFocusValidation(resolvedDiopters = null, didFallback = false)
        }
        if (!capabilities.isManualFocusSupported || capabilities.minFocusDistanceDiopters <= 0f) {
            return VideoFocusValidation(
                resolvedDiopters = null,
                didFallback = true,
                noticeMessage = if (capabilities.isFixedFocus) {
                    "Manual Focus is unavailable on a fixed-focus lens. Using Auto Focus."
                } else {
                    "Manual Focus is unsupported on this lens. Using Auto Focus."
                }
            )
        }
        val clamped = desiredDiopters.coerceIn(0f, capabilities.minFocusDistanceDiopters)
        val changed = abs(clamped - desiredDiopters) > 0.0001f
        return VideoFocusValidation(
            resolvedDiopters = clamped,
            didFallback = changed,
            noticeMessage = if (changed) {
                "Focus clamped to lens range (0.0-${String.format(Locale.US, "%.2f", capabilities.minFocusDistanceDiopters)} D)."
            } else {
                null
            }
        )
    }

    fun validateWhiteBalance(
        desired: VideoProWhiteBalanceMode,
        capabilities: VideoProCapabilities
    ): VideoWhiteBalanceValidation {
        val supported = capabilities.supportedWhiteBalanceModes.ifEmpty {
            listOf(VideoProWhiteBalanceMode.AUTO)
        }
        return if (supported.contains(desired)) {
            VideoWhiteBalanceValidation(resolvedMode = desired, didFallback = false)
        } else {
            VideoWhiteBalanceValidation(
                resolvedMode = VideoProWhiteBalanceMode.AUTO,
                didFallback = true,
                noticeMessage = "${desired.fallbackLabel} white balance is unsupported on this lens. Reset to Auto."
            )
        }
    }

    /**
     * Revalidates requested Video Pro settings against active lens/FPS capabilities.
     * Mutually exclusive AE Lock / Manual Exposure and AF Lock / Manual Focus conflicts are resolved safely.
     */
    fun revalidateSettings(
        settings: VideoProSettings,
        capabilities: VideoProCapabilities
    ): VideoProRevalidationResult {
        val notices = mutableListOf<String>()

        val wbValidation = validateWhiteBalance(settings.whiteBalance, capabilities)
        wbValidation.noticeMessage?.let { notices.add(it) }

        if (settings.controlMode == VideoControlMode.AUTO) {
            val cleaned = settings.copy(
                controlMode = VideoControlMode.AUTO,
                manualIso = null,
                manualShutterNs = null,
                manualFocusDiopters = null,
                whiteBalance = wbValidation.resolvedMode,
                aeLocked = false,
                afLocked = false
            )
            return VideoProRevalidationResult(
                validatedSettings = cleaned,
                notices = notices.distinct(),
                hadAdjustment = cleaned != settings
            )
        }

        val isoValidation = validateIso(settings.manualIso, capabilities)
        isoValidation.noticeMessage?.let { notices.add(it) }

        val shutterValidation = validateShutterNs(settings.manualShutterNs, capabilities)
        shutterValidation.noticeMessage?.let { notices.add(it) }

        val focusValidation = validateFocusDiopters(settings.manualFocusDiopters, capabilities)
        focusValidation.noticeMessage?.let { notices.add(it) }

        val manualExposureActive = isoValidation.resolvedIso != null || shutterValidation.resolvedShutterNs != null
        val manualFocusActive = focusValidation.resolvedDiopters != null

        val resolvedAeLock = when {
            !settings.aeLocked -> false
            manualExposureActive -> {
                notices.add("AE Lock cleared while manual exposure is active.")
                false
            }
            !capabilities.isAeLockSupported -> {
                notices.add("AE Lock is unsupported on this lens.")
                false
            }
            else -> true
        }

        val resolvedAfLock = when {
            !settings.afLocked -> false
            manualFocusActive -> {
                notices.add("AF Lock cleared while manual focus is active.")
                false
            }
            !capabilities.isAfLockSupported -> {
                notices.add("AF Lock is unsupported on this lens.")
                false
            }
            else -> true
        }

        val validated = VideoProSettings(
            controlMode = VideoControlMode.PRO,
            manualIso = isoValidation.resolvedIso,
            manualShutterNs = shutterValidation.resolvedShutterNs,
            manualFocusDiopters = focusValidation.resolvedDiopters,
            whiteBalance = wbValidation.resolvedMode,
            aeLocked = resolvedAeLock,
            afLocked = resolvedAfLock
        )

        return VideoProRevalidationResult(
            validatedSettings = validated,
            notices = notices.distinct(),
            hadAdjustment = validated != settings
        )
    }

    /**
     * Camera2 requires BOTH SENSOR_SENSITIVITY and SENSOR_EXPOSURE_TIME when CONTROL_AE_MODE_OFF is active.
     * Computes the FPS-bounded companion value from the latest metered exposure when only one axis is manual.
     */
    fun computeEffectiveManualExposurePair(
        manualIso: Int?,
        manualShutterNs: Long?,
        meteredIso: Int?,
        meteredShutterNs: Long?,
        capabilities: VideoProCapabilities
    ): VideoEffectiveExposurePair? {
        if (manualIso == null && manualShutterNs == null) return null
        val isoRange = capabilities.isoRange ?: return null
        val expRange = capabilities.effectiveExposureTimeRangeNs ?: return null
        if (!capabilities.isManualIsoSupported && !capabilities.isManualShutterSupported) return null

        val defaultRefShutter = min(16_666_666L, capabilities.maxExposureTimeForFpsNs)
            .coerceIn(expRange.first, expRange.last)
        val refIso = (meteredIso ?: 200).coerceIn(isoRange.first, isoRange.last)
        val refExp = (meteredShutterNs ?: defaultRefShutter).coerceIn(expRange.first, expRange.last)
        val refEvProduct = refIso.toDouble() * refExp.toDouble()

        return when {
            manualIso != null && manualShutterNs != null -> {
                VideoEffectiveExposurePair(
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
                VideoEffectiveExposurePair(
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
                VideoEffectiveExposurePair(
                    iso = targetIso,
                    shutterNs = clampedShutter,
                    isIsoAutoAssisted = true,
                    isShutterAutoAssisted = false
                )
            }
        }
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

    private fun buildShutterPresets(effectiveRange: LongRange): List<Long> {
        val inRange = STANDARD_VIDEO_SHUTTER_PRESETS_NS
            .filter { it in effectiveRange.first..effectiveRange.last }
            .toMutableList()
        if (inRange.none { abs(it - effectiveRange.first) <= (effectiveRange.first * 0.08) }) {
            inRange.add(0, effectiveRange.first)
        }
        if (inRange.none { abs(it - effectiveRange.last) <= (effectiveRange.last * 0.08) }) {
            inRange.add(effectiveRange.last)
        }
        return inRange.distinct().sorted()
    }

    private fun buildLimitationCodes(
        hardwareLevel: Camera2HardwareLevel,
        hasManualSensor: Boolean,
        isoSupport: VideoProSupportStatus,
        shutterSupport: VideoProSupportStatus,
        manualFocusSupport: VideoProSupportStatus,
        isFixedFocus: Boolean,
        wbSupport: VideoProSupportStatus,
        aeLockSupport: VideoProSupportStatus,
        afLockSupport: VideoProSupportStatus
    ): List<String> = buildList {
        if (hardwareLevel == Camera2HardwareLevel.LEGACY) {
            add("VIDEO_PRO_LEGACY_LIMITED")
        }
        if (!hasManualSensor) {
            add("VIDEO_PRO_NO_MANUAL_SENSOR")
        }
        if (isoSupport == VideoProSupportStatus.UNSUPPORTED) {
            add("VIDEO_PRO_NO_MANUAL_ISO")
        }
        if (shutterSupport == VideoProSupportStatus.UNSUPPORTED) {
            add("VIDEO_PRO_NO_MANUAL_SHUTTER")
        }
        if (manualFocusSupport == VideoProSupportStatus.UNSUPPORTED) {
            add(if (isFixedFocus) "VIDEO_PRO_FIXED_FOCUS" else "VIDEO_PRO_NO_MANUAL_FOCUS")
        }
        if (wbSupport == VideoProSupportStatus.UNSUPPORTED) {
            add("VIDEO_PRO_ONLY_AUTO_WB")
        }
        if (aeLockSupport == VideoProSupportStatus.UNSUPPORTED) {
            add("VIDEO_PRO_NO_AE_LOCK")
        }
        if (afLockSupport == VideoProSupportStatus.UNSUPPORTED) {
            add("VIDEO_PRO_NO_AF_LOCK")
        }
        add("VIDEO_PRO_KELVIN_WB_UNAVAILABLE")
    }
}
