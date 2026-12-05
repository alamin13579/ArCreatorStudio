package com.alaminitbd.onecreatorsoft.screenrecord

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import kotlin.math.roundToInt

data class DeviceEncoderCapabilities(
    val maxWidth: Int = 1920,
    val maxHeight: Int = 1920,
    val maxFrameRate: Int = 60,
    val maxBitrateBps: Int = 20_000_000,
    val supports1440p: Boolean = false,
    val hasAvcEncoder: Boolean = true,
    val hasAacEncoder: Boolean = true,
    val aacMaxBitrateBps: Int = 192_000
)

data class ResolvedRecordingConfig(
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrateBps: Int,
    val orientation: ScreenRecordOrientation,
    val audioMode: ScreenRecordAudioMode,
    val requestedResolution: ScreenRecordResolution,
    val effectiveResolutionLabel: String,
    val fallbackWarnings: List<String> = emptyList()
) {
    val summaryLabel: String
        get() {
            val mbps = (bitrateBps / 1_000_000f)
            val mbpsStr = if (mbps >= 1f && mbps == mbps.roundToInt().toFloat()) {
                "${mbps.roundToInt()}Mbps"
            } else {
                "%.1fMbps".format(mbps)
            }
            return "${width}x${height} • ${fps}fps • $mbpsStr"
        }
}

object ScreenRecorderCapabilityHelper {

    fun probeDeviceAvcCapabilities(
        displayWidth: Int,
        displayHeight: Int
    ): DeviceEncoderCapabilities {
        return try {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            var bestMaxW = 0
            var bestMaxH = 0
            var bestFps = 0
            var bestBitrate = 0

            var hasAacEncoder = false
            var bestAacBitrate = 128_000

            for (info in codecList.codecInfos) {
                if (!info.isEncoder) continue
                if (info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }) {
                    val caps = runCatching { info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC) }.getOrNull()
                    val videoCaps = caps?.videoCapabilities
                    if (videoCaps != null) {
                        val wUpper = videoCaps.supportedWidths.upper
                        val hUpper = videoCaps.supportedHeights.upper
                        val fpsUpper = videoCaps.supportedFrameRates.upper.coerceAtLeast(30)
                        val brUpper = videoCaps.bitrateRange.upper.coerceAtLeast(6_000_000)
                        if (wUpper * hUpper >= bestMaxW * bestMaxH) {
                            bestMaxW = wUpper
                            bestMaxH = hUpper
                        }
                        if (fpsUpper > bestFps) bestFps = fpsUpper
                        if (brUpper > bestBitrate) bestBitrate = brUpper
                    }
                }
                if (info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true) }) {
                    hasAacEncoder = true
                    val audioCaps = runCatching { info.getCapabilitiesForType(MediaFormat.MIMETYPE_AUDIO_AAC) }
                        .getOrNull()?.audioCapabilities
                    val br = audioCaps?.bitrateRange?.upper ?: 128_000
                    if (br > bestAacBitrate) bestAacBitrate = br
                }
            }

            if (bestMaxW <= 0 || bestMaxH <= 0) {
                return safeDefaultCapabilities(displayWidth, displayHeight)
            }

            val maxScreenLong = maxOf(displayWidth, displayHeight)
            val maxScreenShort = minOf(displayWidth, displayHeight)
            val encoderSupports1440p = (maxOf(bestMaxW, bestMaxH) >= 2560 && minOf(bestMaxW, bestMaxH) >= 1440)
            val displaySupports1440p = maxScreenLong >= 2400 && maxScreenShort >= 1200

            DeviceEncoderCapabilities(
                maxWidth = bestMaxW,
                maxHeight = bestMaxH,
                maxFrameRate = bestFps.coerceIn(24, 60),
                maxBitrateBps = bestBitrate.coerceIn(3_000_000, 20_000_000),
                supports1440p = encoderSupports1440p && displaySupports1440p,
                hasAvcEncoder = true,
                hasAacEncoder = hasAacEncoder,
                aacMaxBitrateBps = bestAacBitrate.coerceIn(64_000, 320_000)
            )
        } catch (_: Throwable) {
            safeDefaultCapabilities(displayWidth, displayHeight)
        }
    }

    private fun safeDefaultCapabilities(displayWidth: Int, displayHeight: Int): DeviceEncoderCapabilities {
        val longSide = maxOf(displayWidth, displayHeight).coerceAtLeast(1920)
        val shortSide = minOf(displayWidth, displayHeight).coerceAtLeast(1080)
        val supports1440 = longSide >= 2560 && shortSide >= 1440
        return DeviceEncoderCapabilities(
            maxWidth = longSide,
            maxHeight = longSide,
            maxFrameRate = 60,
            maxBitrateBps = 20_000_000,
            supports1440p = supports1440,
            hasAvcEncoder = true,
            hasAacEncoder = true,
            aacMaxBitrateBps = 192_000
        )
    }

    fun evaluateAudioModeAvailability(
        mode: ScreenRecordAudioMode,
        sdkInt: Int = Build.VERSION.SDK_INT,
        hasRecordAudioPermission: Boolean,
        hasAacEncoder: Boolean = true
    ): AudioModeAvailability {
        val apiSupported = !mode.requiresApi29 || sdkInt >= Build.VERSION_CODES.Q
        val aacOk = !mode.usesCustomMuxerPipeline || hasAacEncoder
        val permOk = !mode.requiresRecordAudioPermission || hasRecordAudioPermission
        val reasonKey = when {
            !apiSupported -> "screen_rec_internal_api29_required"
            !aacOk -> "screen_rec_audio_encoder_unavailable"
            !permOk -> "screen_rec_mic_permission_required"
            else -> null
        }
        return AudioModeAvailability(
            mode = mode,
            isSupportedOnDevice = apiSupported,
            hasRequiredPermission = permOk,
            hasAacEncoder = aacOk,
            unavailabilityReasonKey = reasonKey
        )
    }

    fun resolveEffectiveAudioMode(
        requested: ScreenRecordAudioMode,
        sdkInt: Int = Build.VERSION.SDK_INT,
        hasRecordAudioPermission: Boolean,
        hasAacEncoder: Boolean = true
    ): Pair<ScreenRecordAudioMode, String?> {
        val availability = evaluateAudioModeAvailability(
            mode = requested,
            sdkInt = sdkInt,
            hasRecordAudioPermission = hasRecordAudioPermission,
            hasAacEncoder = hasAacEncoder
        )
        if (availability.isReadyToRecord && availability.hasRequiredPermission) {
            return requested to null
        }
        if (requested.usesInternalAudio && (!availability.isSupportedOnDevice || !availability.hasAacEncoder)) {
            val fallback = if (hasRecordAudioPermission) {
                ScreenRecordAudioMode.MICROPHONE
            } else {
                ScreenRecordAudioMode.VIDEO_ONLY
            }
            return fallback to availability.unavailabilityReasonKey
        }
        if (requested.requiresRecordAudioPermission && !hasRecordAudioPermission) {
            return ScreenRecordAudioMode.VIDEO_ONLY to "screen_rec_mic_permission_required"
        }
        return ScreenRecordAudioMode.VIDEO_ONLY to availability.unavailabilityReasonKey
    }

    fun availableResolutions(capabilities: DeviceEncoderCapabilities): List<ScreenRecordResolution> {
        return ScreenRecordResolution.entries.filter { res ->
            res != ScreenRecordResolution.QHD_1440P || capabilities.supports1440p
        }
    }

    fun resolveAndValidate(
        settings: ScreenRecordSettings,
        displayWidth: Int,
        displayHeight: Int,
        capabilities: DeviceEncoderCapabilities
    ): ResolvedRecordingConfig {
        val warnings = mutableListOf<String>()

        var requestedRes = settings.resolution
        if (requestedRes == ScreenRecordResolution.QHD_1440P && !capabilities.supports1440p) {
            requestedRes = ScreenRecordResolution.FHD_1080P
            warnings += "1440p unsupported on this display/encoder; adjusted to 1080p."
        }

        var (w, h) = ScreenRecorderDimensionHelper.computeAlignedSize(
            displayWidth = displayWidth,
            displayHeight = displayHeight,
            resolution = requestedRes,
            orientation = settings.orientation
        )

        // Clamp against hardware encoder maximum envelope (preserving orientation & 16px alignment)
        val encLongMax = maxOf(capabilities.maxWidth, capabilities.maxHeight).coerceAtLeast(480)
        val encShortMax = minOf(capabilities.maxWidth, capabilities.maxHeight).coerceAtLeast(320)
        val curLong = maxOf(w, h)
        val curShort = minOf(w, h)
        if (curLong > encLongMax || curShort > encShortMax) {
            val scale = minOf(
                encLongMax.toFloat() / curLong.toFloat(),
                encShortMax.toFloat() / curShort.toFloat(),
                1.0f
            )
            w = (((w * scale).toInt() / 16) * 16).coerceAtLeast(16)
            h = (((h * scale).toInt() / 16) * 16).coerceAtLeast(16)
            warnings += "Resolution capped to hardware encoder limit (${w}x${h})."
        }

        // Resolve FPS
        val desiredFps = if (settings.fps == ScreenRecordFps.AUTO) {
            30.coerceAtMost(capabilities.maxFrameRate)
        } else {
            settings.fps.fps
        }
        val effectiveFps = if (desiredFps > capabilities.maxFrameRate) {
            warnings += "${desiredFps} FPS exceeds encoder limit; adjusted to ${capabilities.maxFrameRate} FPS."
            capabilities.maxFrameRate
        } else {
            desiredFps.coerceIn(15, 60)
        }

        // Resolve Bitrate
        val desiredBitrate = if (settings.bitrate == ScreenRecordBitrate.AUTO) {
            recommendBitrateBps(w, h, effectiveFps)
        } else {
            settings.bitrate.bitrateBps
        }
        val effectiveBitrate = if (desiredBitrate > capabilities.maxBitrateBps) {
            warnings += "Bitrate exceeds encoder limit; adjusted to ${capabilities.maxBitrateBps / 1_000_000} Mbps."
            capabilities.maxBitrateBps
        } else {
            desiredBitrate.coerceIn(500_000, 20_000_000)
        }

        val resLabel = "${minOf(w, h)}p"
        return ResolvedRecordingConfig(
            width = w,
            height = h,
            fps = effectiveFps,
            bitrateBps = effectiveBitrate,
            orientation = settings.orientation,
            audioMode = settings.audioMode,
            requestedResolution = requestedRes,
            effectiveResolutionLabel = resLabel,
            fallbackWarnings = warnings
        )
    }

    fun recommendBitrateBps(width: Int, height: Int, fps: Int): Int {
        val shortEdge = minOf(width, height)
        val base = when {
            shortEdge >= 1440 -> 16_000_000
            shortEdge >= 1080 -> 10_000_000
            shortEdge >= 720 -> 6_000_000
            shortEdge >= 540 -> 4_000_000
            shortEdge >= 480 -> 3_000_000
            shortEdge >= 360 -> 2_000_000
            else -> 1_000_000
        }
        val scaled = if (fps >= 48) (base * 1.35f).roundToInt() else base
        return scaled.coerceIn(1_000_000, 20_000_000)
    }
}
