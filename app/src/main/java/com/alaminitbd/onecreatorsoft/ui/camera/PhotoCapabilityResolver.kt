package com.alaminitbd.onecreatorsoft.ui.camera

import android.hardware.camera2.CameraCharacteristics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class PhotoResolutionMatch(
    val resolvedOption: PhotoResolutionOption?,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class PhotoFlashResolution(
    val resolvedMode: PhotoFlashMode,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

data class PhotoFormatResolution(
    val resolvedFormat: PhotoOutputFormat,
    val didFallback: Boolean,
    val noticeMessage: String? = null
)

/**
 * Pure JVM-testable capability probing and fallback resolver for Photo Mode.
 * Never fabricates unsupported hardware resolutions, flash units, or RAW/HEIC pipelines.
 */
object PhotoCapabilityResolver {

    private const val MIN_PHOTO_LONG_EDGE = 640
    private const val MIN_PHOTO_SHORT_EDGE = 480

    fun parseSupportedJpegResolutions(rawSizes: List<Pair<Int, Int>>): List<PhotoResolutionOption> {
        if (rawSizes.isEmpty()) return emptyList()

        return rawSizes
            .asSequence()
            .filter { (w, h) ->
                val longEdge = max(w, h)
                val shortEdge = min(w, h)
                longEdge >= MIN_PHOTO_LONG_EDGE && shortEdge >= MIN_PHOTO_SHORT_EDGE
            }
            .distinctBy { (w, h) -> "${w}x${h}" }
            .sortedByDescending { (w, h) -> w.toLong() * h.toLong() }
            .map { (w, h) ->
                val mp = (w.toDouble() * h.toDouble()) / 1_000_000.0
                val mpLabel = if (mp >= 1.0) {
                    String.format(Locale.US, "%.1f MP", mp)
                } else {
                    String.format(Locale.US, "%.2f MP", mp)
                }
                val aspect = classifyNativeAspectRatio(w, h)
                PhotoResolutionOption(
                    width = w,
                    height = h,
                    megapixelsLabel = mpLabel,
                    nativeAspectRatio = aspect
                )
            }
            .toList()
    }

    fun classifyNativeAspectRatio(width: Int, height: Int): PhotoAspectRatio? {
        if (width <= 0 || height <= 0) return null
        val longEdge = max(width, height).toFloat()
        val shortEdge = min(width, height).toFloat()
        val ratio = longEdge / shortEdge
        return when {
            abs(ratio - (4f / 3f)) <= 0.04f -> PhotoAspectRatio.RATIO_4_3
            abs(ratio - (16f / 9f)) <= 0.04f -> PhotoAspectRatio.RATIO_16_9
            abs(ratio - 1f) <= 0.03f -> PhotoAspectRatio.RATIO_1_1
            else -> null
        }
    }

    fun resolvePhotoResolution(
        desiredKey: String,
        supportedOptions: List<PhotoResolutionOption>,
        targetAspect: PhotoAspectRatio
    ): PhotoResolutionMatch {
        if (supportedOptions.isEmpty()) {
            return PhotoResolutionMatch(
                resolvedOption = null,
                didFallback = desiredKey.isNotBlank(),
                noticeMessage = null
            )
        }

        val matchingDesired = if (desiredKey.isNotBlank()) {
            supportedOptions.firstOrNull { it.key == desiredKey }
        } else null

        if (matchingDesired != null) {
            return PhotoResolutionMatch(
                resolvedOption = matchingDesired,
                didFallback = false,
                noticeMessage = null
            )
        }

        // For 1:1 or 4:5 (cropped from highest 4:3 sensor capture), prefer highest 4:3 resolution
        val preferredNativeRatio = when (targetAspect) {
            PhotoAspectRatio.RATIO_4_3 -> PhotoAspectRatio.RATIO_4_3
            PhotoAspectRatio.RATIO_16_9 -> PhotoAspectRatio.RATIO_16_9
            PhotoAspectRatio.RATIO_1_1,
            PhotoAspectRatio.RATIO_4_5 -> PhotoAspectRatio.RATIO_4_3
        }

        val bestForAspect = supportedOptions.firstOrNull { it.nativeAspectRatio == preferredNativeRatio }
            ?: supportedOptions.first()

        val didFallback = desiredKey.isNotBlank()
        val notice = if (didFallback) {
            "Selected photo resolution ($desiredKey) is unsupported on this lens. Using ${bestForAspect.displayLabel}."
        } else null

        return PhotoResolutionMatch(
            resolvedOption = bestForAspect,
            didFallback = didFallback,
            noticeMessage = notice
        )
    }

    fun resolveSupportedAspectRatios(supportedOptions: List<PhotoResolutionOption>): List<PhotoAspectRatio> {
        if (supportedOptions.isEmpty()) {
            return listOf(PhotoAspectRatio.RATIO_4_3)
        }
        val nativeSet = supportedOptions.mapNotNull { it.nativeAspectRatio }.toSet()
        val result = mutableListOf<PhotoAspectRatio>()
        if (nativeSet.contains(PhotoAspectRatio.RATIO_4_3) || supportedOptions.isNotEmpty()) {
            result.add(PhotoAspectRatio.RATIO_4_3)
        }
        if (nativeSet.contains(PhotoAspectRatio.RATIO_16_9)) {
            result.add(PhotoAspectRatio.RATIO_16_9)
        }
        // 1:1 and 4:5 are produced by high-resolution center crop of real CameraX ImageCapture output
        result.add(PhotoAspectRatio.RATIO_1_1)
        result.add(PhotoAspectRatio.RATIO_4_5)
        return result
    }

    fun resolveFlashMode(
        desired: PhotoFlashMode,
        hasFlashUnit: Boolean
    ): PhotoFlashResolution {
        if (!hasFlashUnit) {
            val didFallback = desired != PhotoFlashMode.OFF
            return PhotoFlashResolution(
                resolvedMode = PhotoFlashMode.OFF,
                didFallback = didFallback,
                noticeMessage = if (didFallback) "Flash is unavailable on this camera. Flash set to Off." else null
            )
        }
        return PhotoFlashResolution(
            resolvedMode = desired,
            didFallback = false,
            noticeMessage = null
        )
    }

    fun resolveOutputFormat(
        desired: PhotoOutputFormat,
        supportedFormats: Set<PhotoOutputFormat> = setOf(PhotoOutputFormat.JPEG)
    ): PhotoFormatResolution {
        val safeSupported = if (supportedFormats.isEmpty()) setOf(PhotoOutputFormat.JPEG) else supportedFormats
        return if (safeSupported.contains(desired) && desired.isPipelineSupported) {
            PhotoFormatResolution(
                resolvedFormat = desired,
                didFallback = false,
                noticeMessage = null
            )
        } else {
            PhotoFormatResolution(
                resolvedFormat = PhotoOutputFormat.JPEG,
                didFallback = desired != PhotoOutputFormat.JPEG,
                noticeMessage = if (desired != PhotoOutputFormat.JPEG) {
                    "${desired.label} capture is unsupported in the current CameraX pipeline. Using JPEG."
                } else null
            )
        }
    }

    fun isCamera2RawSupported(capabilities: IntArray?): Boolean {
        if (capabilities == null) return false
        return capabilities.any { it == CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW }
    }
}
