package com.alaminitbd.onecreatorsoft.ui.editor

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ExportPipelineMode(val label: String) {
    MEDIA3_TRANSFORMER("Media3 Transformer"),
    LEGACY_MUXER_FALLBACK("Legacy MediaMuxer Copy")
}

enum class ExportResolutionPreset(val label: String, val shortSidePx: Int, val defaultVideoBitrateBps: Int) {
    ORIGINAL("Original", 0, 8_000_000),
    P480("480p", 480, 1_500_000),
    P720("720p", 720, 3_500_000),
    P1080("1080p", 1080, 6_500_000),
    P4K("4K", 2160, 18_000_000);

    companion object {
        fun fromLabel(label: String): ExportResolutionPreset {
            return when (label.trim().lowercase()) {
                "480p" -> P480
                "720p" -> P720
                "1080p" -> P1080
                "4k", "2160p" -> P4K
                else -> ORIGINAL
            }
        }
    }
}

enum class CompressionQualityPreset(
    val id: String,
    val label: String,
    val bitrateMultiplier: Float,
    val audioBitrateBps: Int
) {
    LOW("low", "Low (Smallest Size)", 0.55f, 96_000),
    BALANCED("balanced", "Balanced (Recommended)", 1.0f, 128_000),
    HIGH("high", "High Quality", 1.55f, 192_000);

    companion object {
        fun fromId(id: String): CompressionQualityPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BALANCED
    }
}

data class MediaInspectionResult(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val bitrateBps: Long,
    val frameRate: Float,
    val fileSizeBytes: Long,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val videoMime: String?,
    val audioMime: String?,
    val audioSampleRate: Int,
    val audioChannelCount: Int
) {
    val orientedWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) height else width

    val orientedHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) width else height
}

data class NormalizedCropBounds(
    val left: Float,
    val right: Float,
    val bottom: Float,
    val top: Float
) {
    val isFullFrame: Boolean
        get() = abs(left + 1f) < 0.001f &&
            abs(right - 1f) < 0.001f &&
            abs(bottom + 1f) < 0.001f &&
            abs(top - 1f) < 0.001f
}

data class TimelineParityReport(
    val isValid: Boolean,
    val canUseLegacyMuxerFallback: Boolean,
    val blockingErrors: List<String>,
    val warnings: List<String>,
    val targetCanvasWidth: Int,
    val targetCanvasHeight: Int,
    val canvasAspectRatio: String,
    val estimatedOutputBytes: Long
)

data class VideoExportRequest(
    val projectId: String,
    val clips: List<TimelineClip>,
    val textOverlays: List<TextOverlay> = emptyList(),
    val imageOverlays: List<ImageOverlayItem> = emptyList(),
    val subtitles: List<SubtitleSegment> = emptyList(),
    val audioTracks: List<AudioTrackItem> = emptyList(),
    val resolutionLabel: String = "1080p",
    val qualityPreset: CompressionQualityPreset = CompressionQualityPreset.BALANCED,
    val allowLegacyFallbackIfSimple: Boolean = true
)

data class VideoExportOutcome(
    val outputFile: File?,
    val pipelineUsed: ExportPipelineMode,
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val warnings: List<String> = emptyList(),
    val errorMessage: String? = null,
    val wasCancelled: Boolean = false
)

object MediaSizeEstimator {

    fun resolveCanvasAspectFloat(ratioLabel: String, fallbackWidth: Int = 16, fallbackHeight: Int = 9): Float {
        return when (ratioLabel.trim()) {
            "9:16" -> 9f / 16f
            "1:1" -> 1f
            "4:5" -> 4f / 5f
            "16:9" -> 16f / 9f
            else -> if (fallbackWidth > 0 && fallbackHeight > 0) fallbackWidth.toFloat() / fallbackHeight else 16f / 9f
        }
    }

    fun resolveOutputDimensions(
        preset: ExportResolutionPreset,
        aspectRatioLabel: String,
        sourceWidth: Int = 1920,
        sourceHeight: Int = 1080
    ): Pair<Int, Int> {
        if (preset == ExportResolutionPreset.ORIGINAL && sourceWidth > 0 && sourceHeight > 0) {
            return alignEven(sourceWidth) to alignEven(sourceHeight)
        }
        val shortSide = if (preset.shortSidePx > 0) preset.shortSidePx else 1080
        val aspect = resolveCanvasAspectFloat(aspectRatioLabel, sourceWidth, sourceHeight)
        val (rawW, rawH) = if (aspect >= 1f) {
            // Landscape or square: height is short side
            (((shortSide * aspect) / 2.0).roundToInt() * 2) to alignEven(shortSide)
        } else {
            // Portrait: width is short side
            alignEven(shortSide) to (((shortSide / aspect) / 2.0).roundToInt() * 2)
        }
        return rawW.coerceAtLeast(128) to rawH.coerceAtLeast(128)
    }

    fun computeCompressorDimensions(
        preset: ExportResolutionPreset,
        sourceWidth: Int,
        sourceHeight: Int
    ): Pair<Int, Int> {
        val safeW = sourceWidth.coerceAtLeast(2)
        val safeH = sourceHeight.coerceAtLeast(2)
        if (preset == ExportResolutionPreset.ORIGINAL) {
            return alignEven(safeW) to alignEven(safeH)
        }
        val srcShort = minOf(safeW, safeH)
        val targetShort = preset.shortSidePx.coerceAtMost(srcShort)
        val scale = targetShort.toFloat() / srcShort.toFloat()
        val outW = alignEven((safeW * scale).roundToInt()).coerceAtLeast(64)
        val outH = alignEven((safeH * scale).roundToInt()).coerceAtLeast(64)
        return outW to outH
    }

    fun computeTargetVideoBitrateBps(
        preset: ExportResolutionPreset,
        quality: CompressionQualityPreset,
        sourceBitrateBps: Long = 0L
    ): Int {
        val base = when (preset) {
            ExportResolutionPreset.ORIGINAL -> if (sourceBitrateBps > 500_000L) (sourceBitrateBps * 0.65).toInt() else preset.defaultVideoBitrateBps
            else -> preset.defaultVideoBitrateBps
        }
        val scaled = (base * quality.bitrateMultiplier).roundToInt().coerceIn(350_000, 35_000_000)
        return if (preset != ExportResolutionPreset.ORIGINAL && sourceBitrateBps in 400_000L until scaled.toLong()) {
            // Avoid bloating a low-bitrate source when downscaling unless high quality requested
            if (quality == CompressionQualityPreset.HIGH) scaled else (sourceBitrateBps * 0.85).toInt().coerceAtLeast(350_000)
        } else {
            scaled
        }
    }

    fun estimateCompressedVideoSizeBytes(
        durationMs: Long,
        targetVideoBitrateBps: Int,
        targetAudioBitrateBps: Int,
        hasAudio: Boolean
    ): Long {
        if (durationMs <= 0L) return 0L
        val seconds = durationMs / 1000.0
        val audioBps = if (hasAudio) targetAudioBitrateBps.toLong() else 0L
        val payloadBytes = ((targetVideoBitrateBps.toLong() + audioBps) / 8.0) * seconds
        // ~2% MP4 container & moov atom overhead estimate
        return (payloadBytes * 1.02).toLong() + 4096L
    }

    fun estimateExtractedAudioSizeBytes(durationMs: Long, bitrateKbps: Int): Long {
        if (durationMs <= 0L) return 0L
        val seconds = durationMs / 1000.0
        val payload = seconds * (bitrateKbps.coerceIn(64, 320) * 1000.0 / 8.0)
        return (payload * 1.02).toLong() + 2048L
    }

    /**
     * Computes Media3 Crop(left, right, bottom, top) bounds in normalized device coordinates [-1, 1]
     * so center-cropping converts source aspect ratio to targetCropRatio without stretching.
     */
    fun computeCenterCropBounds(
        sourceWidth: Int,
        sourceHeight: Int,
        targetCropRatio: String
    ): NormalizedCropBounds {
        if (sourceWidth <= 0 || sourceHeight <= 0 || targetCropRatio.equals("Original", ignoreCase = true)) {
            return NormalizedCropBounds(-1f, 1f, -1f, 1f)
        }
        val sourceAspect = sourceWidth.toFloat() / sourceHeight.toFloat()
        val targetAspect = resolveCanvasAspectFloat(targetCropRatio, sourceWidth, sourceHeight)
        if (abs(sourceAspect - targetAspect) < 0.02f) {
            return NormalizedCropBounds(-1f, 1f, -1f, 1f)
        }
        return if (sourceAspect > targetAspect) {
            // Source is wider than target -> crop horizontally
            val fraction = (targetAspect / sourceAspect).coerceIn(0.1f, 1f)
            NormalizedCropBounds(-fraction, fraction, -1f, 1f)
        } else {
            // Source is taller than target -> crop vertically
            val fraction = (sourceAspect / targetAspect).coerceIn(0.1f, 1f)
            NormalizedCropBounds(-1f, 1f, -fraction, fraction)
        }
    }

    fun alignEven(value: Int): Int {
        val clamped = value.coerceAtLeast(2)
        return if (clamped % 2 == 0) clamped else clamped - 1
    }
}

object TimelinePlanValidator {

    fun recalculateTimelineOffsets(clips: List<TimelineClip>): List<TimelineClip> {
        var cursorMs = 0L
        return clips.map { clip ->
            val updated = clip.copy(timelineStartMs = cursorMs)
            cursorMs += clip.durationMs.coerceAtLeast(100L)
            updated
        }
    }

    fun hasTranscodeOnlyEdits(request: VideoExportRequest): Boolean {
        if (request.clips.size > 1) return true
        if (request.textOverlays.isNotEmpty() || request.imageOverlays.isNotEmpty() || request.subtitles.isNotEmpty()) return true
        if (request.audioTracks.any { !it.isMuted && it.volume > 0f }) return true
        return request.clips.any { clip ->
            abs(clip.speed - 1.0f) > 0.01f ||
                clip.rotation != 0 ||
                !clip.cropRatio.equals("16:9", ignoreCase = true) ||
                abs(clip.volume - 1.0f) > 0.02f ||
                clip.isMuted ||
                abs(clip.brightness) > 0.01f ||
                abs(clip.contrast) > 0.01f ||
                abs(clip.saturation) > 0.5f ||
                !clip.colorFilter.equals("None", ignoreCase = true) ||
                ClipTransitionType.fromValue(clip.transition) != ClipTransitionType.CUT
        }
    }

    fun validateExportRequest(
        request: VideoExportRequest,
        availableBytes: Long,
        isUriAccessible: (String) -> Boolean
    ): TimelineParityReport {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (request.clips.isEmpty()) {
            errors.add("Timeline has no clips to export.")
        }

        request.clips.forEachIndexed { index, clip ->
            if (clip.mediaUri.isBlank() || !isUriAccessible(clip.mediaUri)) {
                errors.add("Clip ${index + 1} (${clip.displayName}) is missing or unreadable.")
            }
            if (clip.endTimeMs <= clip.startTimeMs) {
                errors.add("Clip ${index + 1} (${clip.displayName}) has invalid trim range.")
            }
            if (clip.speed < 0.25f || clip.speed > 4.0f) {
                errors.add("Clip ${index + 1} (${clip.displayName}) speed ${clip.speed}x is out of supported range.")
            }
            val rawTr = clip.transition.trim().lowercase()
            val supportedTransitions = setOf("", "cut", "fade", "fade_in", "fade in", "fade_out", "fade out", "dip", "dip_to_black", "dip to black", "fade_both", "fade both")
            if (rawTr !in supportedTransitions) {
                warnings.add("Clip ${index + 1} transition '${clip.transition}' is not supported by Media3 Composition and will export as Cut.")
            }
        }

        request.imageOverlays.forEach { overlay ->
            if (overlay.imageUri.isBlank() || !isUriAccessible(overlay.imageUri)) {
                warnings.add("Image overlay '${overlay.displayName}' could not be accessed and will be skipped.")
            }
        }

        request.audioTracks.forEach { bgm ->
            if (!bgm.isMuted && (bgm.mediaUri.isBlank() || !isUriAccessible(bgm.mediaUri))) {
                warnings.add("Background audio '${bgm.displayName}' could not be accessed and will be skipped.")
            }
        }

        val activeBgmCount = request.audioTracks.count { !it.isMuted && it.volume > 0f && isUriAccessible(it.mediaUri) }
        if (activeBgmCount > 1) {
            warnings.add("Multiple unmuted BGM tracks detected; Media3 mixes the primary BGM track cleanly onto the timeline.")
        }

        val primaryCropRatio = request.clips.firstOrNull()?.cropRatio ?: "16:9"
        val resPreset = ExportResolutionPreset.fromLabel(request.resolutionLabel)
        val (outW, outH) = MediaSizeEstimator.resolveOutputDimensions(resPreset, primaryCropRatio)
        val totalDurationMs = request.clips.sumOf { it.durationMs.coerceAtLeast(100L) }
        val targetBitrate = MediaSizeEstimator.computeTargetVideoBitrateBps(resPreset, request.qualityPreset)
        val estBytes = MediaSizeEstimator.estimateCompressedVideoSizeBytes(
            durationMs = totalDurationMs,
            targetVideoBitrateBps = targetBitrate,
            targetAudioBitrateBps = request.qualityPreset.audioBitrateBps,
            hasAudio = request.clips.any { !it.isMuted } || activeBgmCount > 0
        )

        val requiredSafetyBytes = maxOf(25L * 1024 * 1024, estBytes + 10L * 1024 * 1024)
        if (availableBytes < requiredSafetyBytes) {
            errors.add("Insufficient storage space (${availableBytes / (1024 * 1024)} MB free; need at least ${requiredSafetyBytes / (1024 * 1024)} MB).")
        }

        return TimelineParityReport(
            isValid = errors.isEmpty(),
            canUseLegacyMuxerFallback = !hasTranscodeOnlyEdits(request),
            blockingErrors = errors,
            warnings = warnings,
            targetCanvasWidth = outW,
            targetCanvasHeight = outH,
            canvasAspectRatio = primaryCropRatio,
            estimatedOutputBytes = estBytes
        )
    }
}

object MediaInspector {

    fun inspect(context: Context, uriString: String): MediaInspectionResult? {
        if (uriString.isBlank()) return null
        val uri = Uri.parse(uriString)
        val displayName = resolveDisplayName(context, uri)
        val fileSize = resolveFileSize(context, uri)

        var durationMs = 0L
        var width = 0
        var height = 0
        var rotation = 0
        var bitrate = 0L

        val retriever = MediaMetadataRetriever()
        try {
            if (uri.scheme == "file") {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
        } finally {
            try { retriever.release() } catch (_: Throwable) {}
        }

        var hasVideo = false
        var hasAudio = false
        var videoMime: String? = null
        var audioMime: String? = null
        var frameRate = 0f
        var sampleRate = 0
        var channelCount = 0

        val extractor = MediaExtractor()
        try {
            if (uri.scheme == "file") {
                extractor.setDataSource(uri.path ?: return null)
            } else {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    extractor.setDataSource(pfd.fileDescriptor)
                }
            }
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && !hasVideo) {
                    hasVideo = true
                    videoMime = mime
                    if (width <= 0 && format.containsKey(MediaFormat.KEY_WIDTH)) {
                        width = format.getInteger(MediaFormat.KEY_WIDTH)
                    }
                    if (height <= 0 && format.containsKey(MediaFormat.KEY_HEIGHT)) {
                        height = format.getInteger(MediaFormat.KEY_HEIGHT)
                    }
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        frameRate = runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                            .getOrElse { runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }.getOrDefault(0f) }
                    }
                    if (durationMs <= 0L && format.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                } else if (mime.startsWith("audio/") && !hasAudio) {
                    hasAudio = true
                    audioMime = mime
                    if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    if (durationMs <= 0L && format.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            try { extractor.release() } catch (_: Throwable) {}
        }

        if (bitrate <= 0L && fileSize > 0L && durationMs > 0L) {
            bitrate = ((fileSize * 8.0) / (durationMs / 1000.0)).toLong()
        }

        return MediaInspectionResult(
            uriString = uriString,
            displayName = displayName,
            durationMs = durationMs,
            width = width,
            height = height,
            rotationDegrees = rotation,
            bitrateBps = bitrate,
            frameRate = frameRate,
            fileSizeBytes = fileSize,
            hasVideo = hasVideo || (width > 0 && height > 0),
            hasAudio = hasAudio,
            videoMime = videoMime,
            audioMime = audioMime,
            audioSampleRate = sampleRate,
            audioChannelCount = channelCount
        )
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") {
            return File(uri.path ?: "media.mp4").name
        }
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: uri.lastPathSegment ?: "media.mp4"
        } catch (_: Throwable) {
            uri.lastPathSegment ?: "media.mp4"
        }
    }

    private fun resolveFileSize(context: Context, uri: Uri): Long {
        if (uri.scheme == "file") {
            return File(uri.path ?: return 0L).length()
        }
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
            } ?: context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        } catch (_: Throwable) {
            0L
        }
    }
}
