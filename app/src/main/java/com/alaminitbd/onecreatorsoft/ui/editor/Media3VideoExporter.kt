package com.alaminitbd.onecreatorsoft.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Spannable
import android.text.SpannableString
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.OverlaySettings
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.TextOverlay as Media3TextOverlay
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.abs

@OptIn(UnstableApi::class)
class Media3VideoExporter(private val context: Context) {

    private val tag = "Media3VideoExporter"
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isCancelled = AtomicBoolean(false)

    @Volatile
    private var activeTransformer: Transformer? = null

    fun cancel() {
        isCancelled.set(true)
        mainHandler.post {
            try {
                activeTransformer?.cancel()
            } catch (t: Throwable) {
                Log.w(tag, "Error cancelling active transformer: ${t.message}")
            }
        }
    }

    suspend fun exportTimeline(
        request: VideoExportRequest,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): VideoExportOutcome {
        isCancelled.set(false)
        val normalizedClips = TimelinePlanValidator.recalculateTimelineOffsets(request.clips)
        val normalizedRequest = request.copy(clips = normalizedClips)

        val availableBytes = ProjectStorageManager.getAvailableStorageBytes(context)
        val parityReport = TimelinePlanValidator.validateExportRequest(
            request = normalizedRequest,
            availableBytes = availableBytes,
            isUriAccessible = { ProjectStorageManager.isMediaAccessible(context, it) }
        )
        if (!parityReport.isValid) {
            return VideoExportOutcome(
                outputFile = null,
                pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
                warnings = parityReport.warnings,
                errorMessage = parityReport.blockingErrors.firstOrNull() ?: "Invalid export configuration"
            )
        }

        val inspectedSources = withContext(Dispatchers.IO) {
            normalizedClips.associate { it.mediaUri to MediaInspector.inspect(context, it.mediaUri) }
        }

        onProgress(0.05f, "Building Media3 transcode pipeline...")

        val composition = try {
            buildTimelineComposition(normalizedRequest, parityReport, inspectedSources)
        } catch (t: Throwable) {
            Log.e(tag, "Failed to build Media3 composition", t)
            return VideoExportOutcome(
                outputFile = null,
                pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
                warnings = parityReport.warnings,
                errorMessage = "Pipeline setup error: ${t.message ?: t.javaClass.simpleName}"
            )
        }

        val resPreset = ExportResolutionPreset.fromLabel(normalizedRequest.resolutionLabel)
        val targetVideoBitrate = MediaSizeEstimator.computeTargetVideoBitrateBps(
            preset = resPreset,
            quality = normalizedRequest.qualityPreset
        )

        val result = runTransformerExport(
            outputFile = outputFile,
            videoBitrateBps = targetVideoBitrate,
            audioBitrateBps = normalizedRequest.qualityPreset.audioBitrateBps,
            audioOnly = false,
            onProgress = onProgress
        ) { transformer ->
            transformer.start(composition, outputFile.absolutePath)
        }

        return result.copy(
            warnings = parityReport.warnings + result.warnings,
            width = if (result.width > 0) result.width else parityReport.targetCanvasWidth,
            height = if (result.height > 0) result.height else parityReport.targetCanvasHeight
        )
    }

    suspend fun compressVideo(
        sourceUriString: String,
        outputFile: File,
        resolutionPreset: ExportResolutionPreset,
        qualityPreset: CompressionQualityPreset,
        stripAudio: Boolean = false,
        onProgress: (Float, String) -> Unit
    ): VideoExportOutcome {
        isCancelled.set(false)
        val inspection = withContext(Dispatchers.IO) {
            MediaInspector.inspect(context, sourceUriString)
        } ?: return VideoExportOutcome(
            outputFile = null,
            pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
            errorMessage = "Unable to inspect source video."
        )

        if (!inspection.hasVideo) {
            return VideoExportOutcome(
                outputFile = null,
                pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
                errorMessage = "Selected file does not contain a valid video track."
            )
        }

        val srcW = inspection.orientedWidth.takeIf { it > 0 } ?: 1280
        val srcH = inspection.orientedHeight.takeIf { it > 0 } ?: 720
        val (targetW, targetH) = MediaSizeEstimator.computeCompressorDimensions(resolutionPreset, srcW, srcH)
        val targetVideoBitrate = MediaSizeEstimator.computeTargetVideoBitrateBps(
            preset = resolutionPreset,
            quality = qualityPreset,
            sourceBitrateBps = inspection.bitrateBps
        )

        val mediaItem = MediaItem.fromUri(Uri.parse(sourceUriString))
        val videoEffects = buildList<Effect> {
            if (resolutionPreset != ExportResolutionPreset.ORIGINAL) {
                add(Presentation.createForWidthAndHeight(targetW, targetH, Presentation.LAYOUT_SCALE_TO_FIT))
            }
        }
        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(stripAudio || !inspection.hasAudio)
            .setEffects(Effects(emptyList(), videoEffects))
            .build()

        onProgress(0.05f, "Starting video compression...")
        val outcome = runTransformerExport(
            outputFile = outputFile,
            videoBitrateBps = targetVideoBitrate,
            audioBitrateBps = qualityPreset.audioBitrateBps,
            audioOnly = false,
            onProgress = onProgress
        ) { transformer ->
            transformer.start(editedItem, outputFile.absolutePath)
        }

        return outcome.copy(
            width = if (outcome.width > 0) outcome.width else targetW,
            height = if (outcome.height > 0) outcome.height else targetH,
            durationMs = if (outcome.durationMs > 0L) outcome.durationMs else inspection.durationMs
        )
    }

    suspend fun extractAudio(
        sourceUriString: String,
        outputFile: File,
        audioBitrateKbps: Int = 192,
        onProgress: (Float, String) -> Unit
    ): VideoExportOutcome {
        isCancelled.set(false)
        val inspection = withContext(Dispatchers.IO) {
            MediaInspector.inspect(context, sourceUriString)
        } ?: return VideoExportOutcome(
            outputFile = null,
            pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
            errorMessage = "Unable to inspect source media."
        )

        if (!inspection.hasAudio) {
            return VideoExportOutcome(
                outputFile = null,
                pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
                errorMessage = "Selected video does not contain an audio track."
            )
        }

        val mediaItem = MediaItem.fromUri(Uri.parse(sourceUriString))
        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setRemoveVideo(true)
            .build()

        onProgress(0.05f, "Extracting audio track (AAC M4A)...")
        val outcome = runTransformerExport(
            outputFile = outputFile,
            videoBitrateBps = 0,
            audioBitrateBps = audioBitrateKbps.coerceIn(64, 320) * 1000,
            audioOnly = true,
            onProgress = onProgress
        ) { transformer ->
            transformer.start(editedItem, outputFile.absolutePath)
        }

        return outcome.copy(
            durationMs = if (outcome.durationMs > 0L) outcome.durationMs else inspection.durationMs
        )
    }

    private suspend fun runTransformerExport(
        outputFile: File,
        videoBitrateBps: Int,
        audioBitrateBps: Int,
        audioOnly: Boolean,
        onProgress: (Float, String) -> Unit,
        startBlock: (Transformer) -> Unit
    ): VideoExportOutcome = withContext(Dispatchers.Main) {
        if (outputFile.exists()) {
            outputFile.delete()
        }
        outputFile.parentFile?.mkdirs()

        suspendCancellableCoroutine { continuation: CancellableContinuation<VideoExportOutcome> ->
            val finished = AtomicBoolean(false)
            val progressHolder = ProgressHolder()
            var transformerRef: Transformer? = null

            val progressRunnable = object : Runnable {
                override fun run() {
                    if (finished.get()) return
                    val t = transformerRef ?: return
                    try {
                        val state = t.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            val pct = (progressHolder.progress / 100f).coerceIn(0.05f, 0.99f)
                            val label = if (audioOnly) "Extracting audio... ${progressHolder.progress}%"
                            else "Encoding video... ${progressHolder.progress}%"
                            onProgress(pct, label)
                        }
                    } catch (_: Throwable) {}
                    if (!finished.get()) {
                        mainHandler.postDelayed(this, 250L)
                    }
                }
            }

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (!finished.compareAndSet(false, true)) return
                    mainHandler.removeCallbacks(progressRunnable)
                    activeTransformer = null

                    if (isCancelled.get()) {
                        runCatching { outputFile.delete() }
                        if (continuation.isActive) {
                            continuation.resume(
                                VideoExportOutcome(
                                    outputFile = null,
                                    pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
                                    wasCancelled = true,
                                    errorMessage = "Export cancelled"
                                )
                            )
                        }
                        return
                    }

                    if (outputFile.exists() && outputFile.length() > 0L) {
                        onProgress(1.0f, "Export complete")
                        if (continuation.isActive) {
                            continuation.resume(
                                VideoExportOutcome(
                                    outputFile = outputFile,
                                    pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
                                    fileSizeBytes = outputFile.length(),
                                    durationMs = exportResult.durationMs.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L,
                                    width = exportResult.width.takeIf { it != C.LENGTH_UNSET && it > 0 } ?: 0,
                                    height = exportResult.height.takeIf { it != C.LENGTH_UNSET && it > 0 } ?: 0
                                )
                            )
                        }
                    } else {
                        runCatching { outputFile.delete() }
                        if (continuation.isActive) {
                            continuation.resume(
                                VideoExportOutcome(
                                    outputFile = null,
                                    pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
                                    errorMessage = "Export finished but output file is empty."
                                )
                            )
                        }
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    if (!finished.compareAndSet(false, true)) return
                    mainHandler.removeCallbacks(progressRunnable)
                    activeTransformer = null
                    runCatching { outputFile.delete() }

                    val wasCancelled = isCancelled.get()
                    val msg = if (wasCancelled) "Export cancelled by user"
                    else exportException.localizedMessage ?: "Transcoding failed (${exportException.errorCodeName})"

                    Log.e(tag, "Transformer onError: $msg", exportException)
                    if (continuation.isActive) {
                        continuation.resume(
                            VideoExportOutcome(
                                outputFile = null,
                                pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
                                wasCancelled = wasCancelled,
                                errorMessage = msg
                            )
                        )
                    }
                }
            }

            val encoderFactoryBuilder = DefaultEncoderFactory.Builder(context)
                .setEnableFallback(true)
            if (!audioOnly && videoBitrateBps > 0) {
                encoderFactoryBuilder.setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder()
                        .setBitrate(videoBitrateBps)
                        .build()
                )
            }
            if (audioBitrateBps > 0) {
                encoderFactoryBuilder.setRequestedAudioEncoderSettings(
                    AudioEncoderSettings.Builder()
                        .setBitrate(audioBitrateBps)
                        .build()
                )
            }

            val transformerBuilder = Transformer.Builder(context)
                .setLooper(Looper.getMainLooper())
                .setEncoderFactory(encoderFactoryBuilder.build())
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(listener)

            if (!audioOnly) {
                transformerBuilder.setVideoMimeType(MimeTypes.VIDEO_H264)
            }

            val transformer = transformerBuilder.build()
            transformerRef = transformer
            activeTransformer = transformer

            continuation.invokeOnCancellation {
                isCancelled.set(true)
                mainHandler.post {
                    mainHandler.removeCallbacks(progressRunnable)
                    try { transformer.cancel() } catch (_: Throwable) {}
                    activeTransformer = null
                    runCatching { outputFile.delete() }
                }
            }

            try {
                startBlock(transformer)
                mainHandler.postDelayed(progressRunnable, 250L)
            } catch (t: Throwable) {
                if (finished.compareAndSet(false, true)) {
                    mainHandler.removeCallbacks(progressRunnable)
                    activeTransformer = null
                    runCatching { outputFile.delete() }
                    if (continuation.isActive) {
                        continuation.resume(
                            VideoExportOutcome(
                                outputFile = null,
                                pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
                                errorMessage = t.localizedMessage ?: "Failed to start Media3 Transformer"
                            )
                        )
                    }
                }
            }
        }
    }

    private fun buildTimelineComposition(
        request: VideoExportRequest,
        parityReport: TimelineParityReport,
        inspectedSources: Map<String, MediaInspectionResult?>
    ): Composition {
        val videoItems = request.clips.map { clip ->
            buildEditedClipItem(clip, inspectedSources[clip.mediaUri])
        }

        val activeBgm = request.audioTracks.firstOrNull {
            !it.isMuted && it.volume > 0.01f && ProjectStorageManager.isMediaAccessible(context, it.mediaUri)
        }

        val videoSequenceBuilder = EditedMediaItemSequence.Builder(videoItems)
        if (activeBgm != null) {
            // Force a silent PCM track if clips are muted/video-only so Composition mixes BGM reliably
            videoSequenceBuilder.experimentalSetForceAudioTrack(true)
        }
        val videoSequence = videoSequenceBuilder.build()

        val sequences = mutableListOf(videoSequence)
        if (activeBgm != null) {
            val bgmSequence = buildBgmSequence(activeBgm)
            sequences.add(bgmSequence)
        }

        val compositionVideoEffects = mutableListOf<Effect>()
        compositionVideoEffects.add(
            Presentation.createForWidthAndHeight(
                parityReport.targetCanvasWidth,
                parityReport.targetCanvasHeight,
                Presentation.LAYOUT_SCALE_TO_FIT
            )
        )

        val overlays = mutableListOf<TextureOverlay>()
        request.textOverlays.forEach { textOverlay ->
            if (textOverlay.text.isNotBlank()) {
                overlays.add(TimedTextOverlay(textOverlay))
            }
        }
        request.subtitles.forEach { sub ->
            if (sub.text.isNotBlank()) {
                overlays.add(
                    TimedTextOverlay(
                        TextOverlay(
                            id = sub.id,
                            text = sub.text,
                            startMs = sub.startMs,
                            endMs = sub.endMs,
                            xPos = 0.5f,
                            yPos = 0.88f,
                            fontSize = 18f,
                            textColor = 0xFFFFEB3B,
                            backgroundColor = 0xCC000000
                        )
                    )
                )
            }
        }
        request.imageOverlays.forEach { imageOverlay ->
            if (ProjectStorageManager.isMediaAccessible(context, imageOverlay.imageUri)) {
                overlays.add(TimedBitmapOverlay(context, imageOverlay))
            }
        }

        if (overlays.isNotEmpty()) {
            compositionVideoEffects.add(OverlayEffect(overlays))
        }

        return Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), compositionVideoEffects))
            .build()
    }

    private fun buildEditedClipItem(
        clip: TimelineClip,
        inspection: MediaInspectionResult?
    ): EditedMediaItem {
        val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(clip.mediaUri))
        val sourceDurationMs = inspection?.durationMs?.takeIf { it > 0L } ?: clip.endTimeMs
        val safeStartMs = clip.startTimeMs.coerceAtLeast(0L)
        val safeEndMs = clip.endTimeMs.coerceAtMost(sourceDurationMs).coerceAtLeast(safeStartMs + 100L)

        mediaItemBuilder.setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(safeStartMs)
                .setEndPositionMs(safeEndMs)
                .build()
        )

        val videoEffects = mutableListOf<Effect>()

        // 1. Rotation (Compose Modifier.rotate is clockwise; Media3 ScaleAndRotateTransformation is counter-clockwise)
        val normalizedRotation = ((clip.rotation % 360) + 360) % 360
        if (normalizedRotation != 0) {
            videoEffects.add(
                ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(-normalizedRotation.toFloat())
                    .build()
            )
        }

        // 2. Center crop for target aspect ratio (taking clip rotation into account)
        val rawW = inspection?.orientedWidth ?: 1920
        val rawH = inspection?.orientedHeight ?: 1080
        val (rotatedW, rotatedH) = if (normalizedRotation == 90 || normalizedRotation == 270) rawH to rawW else rawW to rawH
        val cropBounds = MediaSizeEstimator.computeCenterCropBounds(rotatedW, rotatedH, clip.cropRatio)
        if (!cropBounds.isFullFrame) {
            videoEffects.add(Crop(cropBounds.left, cropBounds.right, cropBounds.bottom, cropBounds.top))
        }

        // 3. Brightness, Contrast, Saturation
        if (abs(clip.brightness) > 0.01f) {
            videoEffects.add(Brightness(clip.brightness.coerceIn(-0.8f, 0.8f)))
        }
        if (abs(clip.contrast) > 0.01f) {
            videoEffects.add(Contrast(clip.contrast.coerceIn(-0.8f, 0.8f)))
        }
        if (abs(clip.saturation) > 0.5f) {
            videoEffects.add(
                HslAdjustment.Builder()
                    .adjustSaturation(clip.saturation.coerceIn(-100f, 100f))
                    .build()
            )
        }

        // 4. Filter presets
        when (VideoFilterPreset.fromValue(clip.colorFilter)) {
            VideoFilterPreset.NONE -> Unit
            VideoFilterPreset.GRAYSCALE -> videoEffects.add(RgbFilter.createGrayscaleFilter())
            VideoFilterPreset.INVERT -> videoEffects.add(RgbFilter.createInvertedFilter())
            VideoFilterPreset.WARM -> videoEffects.add(ColorTintRgbMatrix(1.12f, 1.02f, 0.86f))
            VideoFilterPreset.COOL -> videoEffects.add(ColorTintRgbMatrix(0.88f, 1.00f, 1.14f))
            VideoFilterPreset.VIBRANT -> videoEffects.add(
                HslAdjustment.Builder().adjustSaturation(38f).build()
            )
            VideoFilterPreset.MUTED -> videoEffects.add(
                HslAdjustment.Builder().adjustSaturation(-45f).build()
            )
        }

        // 5. Supported clip transitions (Fade In / Fade Out / Dip to Black)
        val transitionType = ClipTransitionType.fromValue(clip.transition)
        if (transitionType != ClipTransitionType.CUT) {
            val expectedDurationUs = ((safeEndMs - safeStartMs) * 1000L / clip.speed.coerceIn(0.25f, 4f)).toLong()
            val fadeUs = (clip.transitionDurationMs * 1000L).coerceIn(150_000L, (expectedDurationUs / 2L).coerceAtLeast(150_000L))
            videoEffects.add(
                FadeTransitionRgbMatrix(
                    transitionType = transitionType,
                    clipDurationUs = expectedDurationUs,
                    fadeDurationUs = fadeUs
                )
            )
        }

        // 6. Audio volume scaling (when not muted)
        val audioProcessors = mutableListOf<AudioProcessor>()
        val effectiveVolume = if (clip.isMuted) 0f else clip.volume.coerceIn(0f, 1.5f)
        if (!clip.isMuted && abs(effectiveVolume - 1.0f) > 0.02f) {
            audioProcessors.add(buildVolumeAudioProcessor(effectiveVolume))
        }

        val itemBuilder = EditedMediaItem.Builder(mediaItemBuilder.build())
            .setRemoveAudio(clip.isMuted || effectiveVolume <= 0.005f)
            .setEffects(Effects(audioProcessors, videoEffects))

        if (abs(clip.speed - 1.0f) > 0.01f) {
            val clampedSpeed = clip.speed.coerceIn(0.25f, 4.0f)
            itemBuilder.setSpeed(ConstantSpeedProvider(clampedSpeed))
        }

        return itemBuilder.build()
    }

    private fun buildBgmSequence(bgm: AudioTrackItem): EditedMediaItemSequence {
        val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(bgm.mediaUri))
        if (bgm.trimEndMs > bgm.trimStartMs && bgm.trimStartMs >= 0L) {
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(bgm.trimStartMs)
                    .setEndPositionMs(bgm.trimEndMs)
                    .build()
            )
        }
        val audioProcessors = mutableListOf<AudioProcessor>()
        val vol = bgm.volume.coerceIn(0f, 1.5f)
        if (abs(vol - 1.0f) > 0.02f) {
            audioProcessors.add(buildVolumeAudioProcessor(vol))
        }
        val editedBgm = EditedMediaItem.Builder(mediaItemBuilder.build())
            .setRemoveVideo(true)
            .setEffects(Effects(audioProcessors, emptyList()))
            .build()

        val seqBuilder = EditedMediaItemSequence.Builder(listOf(editedBgm))
            .setIsLooping(bgm.loopToMatchTimeline)

        if (bgm.timelineStartMs > 0L) {
            // Prepend silence gap if BGM enters after 0ms
            return EditedMediaItemSequence.Builder(emptyList())
                .addGap(bgm.timelineStartMs * 1000L)
                .addItem(editedBgm)
                .setIsLooping(bgm.loopToMatchTimeline)
                .build()
        }
        return seqBuilder.build()
    }

    private fun buildVolumeAudioProcessor(volume: Float): ChannelMixingAudioProcessor {
        return ChannelMixingAudioProcessor().apply {
            for (ch in 1..8) {
                putChannelMixingMatrix(ChannelMixingMatrix.createForConstantGain(ch, ch).scaleBy(volume))
            }
        }
    }

    private class ConstantSpeedProvider(private val speed: Float) : SpeedProvider {
        override fun getSpeed(presentationTimeUs: Long): Float = speed
        override fun getNextSpeedChangeTimeUs(presentationTimeUs: Long): Long = C.TIME_UNSET
    }

    private class ColorTintRgbMatrix(
        private val rScale: Float,
        private val gScale: Float,
        private val bScale: Float
    ) : RgbMatrix {
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
            return floatArrayOf(
                rScale, 0f, 0f, 0f,
                0f, gScale, 0f, 0f,
                0f, 0f, bScale, 0f,
                0f, 0f, 0f, 1f
            )
        }
    }

    private class FadeTransitionRgbMatrix(
        private val transitionType: ClipTransitionType,
        private val clipDurationUs: Long,
        private val fadeDurationUs: Long
    ) : RgbMatrix {
        override fun getMatrix(presentationTimeUs: Long, useHdr: Boolean): FloatArray {
            val gain = when (transitionType) {
                ClipTransitionType.CUT -> 1f
                ClipTransitionType.FADE_IN -> {
                    if (presentationTimeUs < fadeDurationUs) {
                        (presentationTimeUs.toFloat() / fadeDurationUs.toFloat()).coerceIn(0f, 1f)
                    } else 1f
                }
                ClipTransitionType.FADE_OUT -> {
                    val remaining = clipDurationUs - presentationTimeUs
                    if (remaining < fadeDurationUs) {
                        (remaining.toFloat() / fadeDurationUs.toFloat()).coerceIn(0f, 1f)
                    } else 1f
                }
                ClipTransitionType.DIP_TO_BLACK -> {
                    val inGain = if (presentationTimeUs < fadeDurationUs) {
                        (presentationTimeUs.toFloat() / fadeDurationUs.toFloat()).coerceIn(0f, 1f)
                    } else 1f
                    val remaining = clipDurationUs - presentationTimeUs
                    val outGain = if (remaining < fadeDurationUs) {
                        (remaining.toFloat() / fadeDurationUs.toFloat()).coerceIn(0f, 1f)
                    } else 1f
                    minOf(inGain, outGain)
                }
            }
            return floatArrayOf(
                gain, 0f, 0f, 0f,
                0f, gain, 0f, 0f,
                0f, 0f, gain, 0f,
                0f, 0f, 0f, 1f
            )
        }
    }

    private class TimedTextOverlay(private val model: TextOverlay) : Media3TextOverlay() {
        private val startUs = model.startMs * 1000L
        private val endUs = model.endMs * 1000L
        private val ndcX = (model.xPos.coerceIn(0.08f, 0.92f) * 2f) - 1f
        private val ndcY = 1f - (model.yPos.coerceIn(0.08f, 0.92f) * 2f)

        private val visibleSettings: OverlaySettings = StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor(ndcX, ndcY)
            .setOverlayFrameAnchor(0f, 0f)
            .setAlphaScale(1f)
            .build()

        private val hiddenSettings: OverlaySettings = StaticOverlaySettings.Builder()
            .setAlphaScale(0f)
            .build()

        private val styledText: SpannableString by lazy {
            val content = " ${model.text} "
            SpannableString(content).apply {
                val fg = AndroidColor.argb(
                    ((model.textColor shr 24) and 0xFF).toInt(),
                    ((model.textColor shr 16) and 0xFF).toInt(),
                    ((model.textColor shr 8) and 0xFF).toInt(),
                    (model.textColor and 0xFF).toInt()
                )
                val bg = AndroidColor.argb(
                    ((model.backgroundColor shr 24) and 0xFF).toInt(),
                    ((model.backgroundColor shr 16) and 0xFF).toInt(),
                    ((model.backgroundColor shr 8) and 0xFF).toInt(),
                    (model.backgroundColor and 0xFF).toInt()
                )
                setSpan(ForegroundColorSpan(fg), 0, content.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(BackgroundColorSpan(bg), 0, content.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(AbsoluteSizeSpan(model.fontSize.toInt().coerceIn(14, 72), true), 0, content.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        override fun getText(presentationTimeUs: Long): SpannableString {
            return if (presentationTimeUs in startUs..endUs) styledText else SpannableString("")
        }

        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
            return if (presentationTimeUs in startUs..endUs) visibleSettings else hiddenSettings
        }
    }

    private class TimedBitmapOverlay(
        private val context: Context,
        private val model: ImageOverlayItem
    ) : BitmapOverlay() {
        private val startUs = model.startMs * 1000L
        private val endUs = model.endMs * 1000L
        private val ndcX = (model.xPos.coerceIn(0.08f, 0.92f) * 2f) - 1f
        private val ndcY = 1f - (model.yPos.coerceIn(0.08f, 0.92f) * 2f)
        private val scaleVal = model.scale.coerceIn(0.08f, 0.9f)

        private var cachedBitmap: Bitmap? = null
        private val fallbackBitmap: Bitmap by lazy {
            Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        }

        private val visibleSettings: OverlaySettings = StaticOverlaySettings.Builder()
            .setBackgroundFrameAnchor(ndcX, ndcY)
            .setOverlayFrameAnchor(0f, 0f)
            .setScale(scaleVal, scaleVal)
            .setAlphaScale(model.alpha.coerceIn(0.05f, 1f))
            .build()

        private val hiddenSettings: OverlaySettings = StaticOverlaySettings.Builder()
            .setAlphaScale(0f)
            .build()

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            if (cachedBitmap == null) {
                cachedBitmap = loadBoundedBitmap(context, model.imageUri) ?: fallbackBitmap
            }
            return cachedBitmap ?: fallbackBitmap
        }

        override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
            return if (presentationTimeUs in startUs..endUs) visibleSettings else hiddenSettings
        }

        override fun release() {
            super.release()
            cachedBitmap?.let { if (!it.isRecycled) it.recycle() }
            cachedBitmap = null
            if (!fallbackBitmap.isRecycled) fallbackBitmap.recycle()
        }

        private fun loadBoundedBitmap(ctx: Context, uriString: String): Bitmap? {
            return try {
                val uri = Uri.parse(uriString)
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (uri.scheme == "file") {
                    BitmapFactory.decodeFile(uri.path, opts)
                } else {
                    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                }
                val maxDim = maxOf(opts.outWidth, opts.outHeight)
                var sample = 1
                while (maxDim / sample > 512) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                if (uri.scheme == "file") {
                    BitmapFactory.decodeFile(uri.path, decodeOpts)
                } else {
                    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                }
            } catch (_: Throwable) {
                null
            }
        }
    }
}
