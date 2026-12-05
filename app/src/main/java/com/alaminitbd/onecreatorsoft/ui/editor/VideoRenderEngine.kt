package com.alaminitbd.onecreatorsoft.ui.editor

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Unified Video Export Engine coordinating AndroidX Media3 Transformer (primary)
 * while preserving the legacy MediaExtractor+MediaMuxer copy path strictly as an
 * explicit simple-timeline fallback. Never silently drops requested edits.
 */
class VideoRenderEngine(private val context: Context) {
    private val TAG = "VideoRenderEngine"
    private val isCancelled = AtomicBoolean(false)
    private val media3Exporter = Media3VideoExporter(context)

    fun cancelExport() {
        isCancelled.set(true)
        media3Exporter.cancel()
    }

    suspend fun renderExport(
        projectId: String,
        clips: List<TimelineClip>,
        resolution: String,
        onProgress: (Float, String) -> Unit
    ): File? {
        val outcome = renderExportWithOutcome(
            request = VideoExportRequest(
                projectId = projectId,
                clips = clips,
                resolutionLabel = resolution
            ),
            onProgress = onProgress
        )
        return outcome.outputFile
    }

    suspend fun renderExportWithOutcome(
        request: VideoExportRequest,
        onProgress: (Float, String) -> Unit
    ): VideoExportOutcome {
        isCancelled.set(false)
        if (request.clips.isEmpty()) {
            return VideoExportOutcome(
                outputFile = null,
                pipelineUsed = ExportPipelineMode.MEDIA3_TRANSFORMER,
                errorMessage = "No clips on timeline to export."
            )
        }

        val exportsDir = ProjectStorageManager.getProjectFolderDir(
            context,
            request.projectId,
            ProjectStorageManager.FOLDER_EXPORTS
        )
        val outputFile = File(exportsDir, "EXPORT_${System.currentTimeMillis()}.mp4")

        val primaryOutcome = media3Exporter.exportTimeline(
            request = request,
            outputFile = outputFile,
            onProgress = onProgress
        )

        if (primaryOutcome.outputFile != null || primaryOutcome.wasCancelled || isCancelled.get()) {
            return primaryOutcome
        }

        val canFallback = request.allowLegacyFallbackIfSimple && !TimelinePlanValidator.hasTranscodeOnlyEdits(request)
        if (!canFallback) {
            // Do NOT silently drop effects, overlays, speed, rotation, crop, transitions, or BGM
            return primaryOutcome
        }

        Log.w(TAG, "Media3 export failed on simple single-clip timeline (${primaryOutcome.errorMessage}); trying legacy MediaMuxer fallback")
        onProgress(0.05f, "Using compatible muxer fallback...")
        val legacyFile = renderLegacyMuxerFallback(
            projectId = request.projectId,
            clips = request.clips,
            outputFile = File(exportsDir, "EXPORT_MUX_${System.currentTimeMillis()}.mp4"),
            onProgress = onProgress
        )

        return if (legacyFile != null && legacyFile.exists() && legacyFile.length() > 0L) {
            VideoExportOutcome(
                outputFile = legacyFile,
                pipelineUsed = ExportPipelineMode.LEGACY_MUXER_FALLBACK,
                fileSizeBytes = legacyFile.length(),
                durationMs = request.clips.sumOf { it.durationMs },
                warnings = primaryOutcome.warnings + listOf(
                    "Exported using Legacy MediaMuxer Copy fallback (resolution unchanged)."
                )
            )
        } else {
            primaryOutcome
        }
    }

    private suspend fun renderLegacyMuxerFallback(
        projectId: String,
        clips: List<TimelineClip>,
        outputFile: File,
        onProgress: (Float, String) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        if (clips.isEmpty()) return@withContext null

        val availableBytes = ProjectStorageManager.getAvailableStorageBytes(context)
        val estimatedBytesRequired = 25L * 1024 * 1024
        if (availableBytes < estimatedBytesRequired) {
            onProgress(0f, "Error: Insufficient storage space to export video")
            return@withContext null
        }

        var cumulativeTimelineUs = 0L
        var muxer: MediaMuxer? = null
        var mappedVideoTrack = -1
        var mappedAudioTrack = -1
        var isMuxerStarted = false

        try {
            for ((clipIndex, clip) in clips.withIndex()) {
                if (isCancelled.get()) {
                    cleanup(muxer, isMuxerStarted, outputFile)
                    return@withContext null
                }

                val clipProgressBase = clipIndex.toFloat() / clips.size
                onProgress(
                    clipProgressBase * 0.9f,
                    "Processing clip ${clipIndex + 1}/${clips.size}: ${clip.displayName}"
                )

                val sourceUri = Uri.parse(clip.mediaUri)
                val extractor = MediaExtractor()
                try {
                    try {
                        if (sourceUri.scheme == "file") {
                            extractor.setDataSource(sourceUri.path ?: continue)
                        } else {
                            context.contentResolver.openFileDescriptor(sourceUri, "r")?.use { pfd ->
                                extractor.setDataSource(pfd.fileDescriptor)
                            } ?: continue
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to load clip source: ${clip.mediaUri}", e)
                        continue
                    }

                    var videoTrackIndex = -1
                    var audioTrackIndex = -1
                    for (i in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(i)
                        val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                        if (mime.startsWith("video/") && videoTrackIndex == -1) {
                            videoTrackIndex = i
                        } else if (mime.startsWith("audio/") && audioTrackIndex == -1) {
                            audioTrackIndex = i
                        }
                    }

                    if (videoTrackIndex == -1) continue

                    if (muxer == null) {
                        muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                        val videoFormat = extractor.getTrackFormat(videoTrackIndex)
                        mappedVideoTrack = muxer.addTrack(videoFormat)

                        if (audioTrackIndex != -1 && !clip.isMuted) {
                            val audioFormat = extractor.getTrackFormat(audioTrackIndex)
                            mappedAudioTrack = muxer.addTrack(audioFormat)
                        }
                        muxer.start()
                        isMuxerStarted = true
                    }

                    val trimStartUs = clip.startTimeMs * 1000L
                    val trimEndUs = clip.endTimeMs * 1000L

                    extractor.selectTrack(videoTrackIndex)
                    extractor.seekTo(trimStartUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

                    if (audioTrackIndex != -1 && mappedAudioTrack != -1 && !clip.isMuted) {
                        extractor.selectTrack(audioTrackIndex)
                    }

                    val buffer = ByteBuffer.allocate(1024 * 1024)
                    val bufferInfo = MediaCodec.BufferInfo()
                    var firstSampleUs = -1L
                    var lastSampleTimeUs = 0L

                    while (!isCancelled.get() && extractor.readSampleData(buffer, 0).also { bufferInfo.size = it } >= 0) {
                        val currentSampleTimeUs = extractor.sampleTime
                        if (currentSampleTimeUs > trimEndUs) break
                        if (firstSampleUs == -1L) firstSampleUs = currentSampleTimeUs

                        val relTimeUs = (currentSampleTimeUs - firstSampleUs).coerceAtLeast(0L)
                        val speedAdjustedRelUs = (relTimeUs / clip.speed).toLong()
                        val outputPtsUs = cumulativeTimelineUs + speedAdjustedRelUs

                        bufferInfo.offset = 0
                        bufferInfo.presentationTimeUs = outputPtsUs
                        bufferInfo.flags = extractor.sampleFlags

                        val trackIndex = extractor.sampleTrackIndex
                        if (trackIndex == videoTrackIndex && mappedVideoTrack != -1) {
                            muxer.writeSampleData(mappedVideoTrack, buffer, bufferInfo)
                            lastSampleTimeUs = speedAdjustedRelUs
                        } else if (trackIndex == audioTrackIndex && mappedAudioTrack != -1 && !clip.isMuted) {
                            muxer.writeSampleData(mappedAudioTrack, buffer, bufferInfo)
                        }

                        extractor.advance()
                    }

                    val clipActualDurationUs = (clip.durationMs * 1000L).coerceAtLeast(lastSampleTimeUs)
                    cumulativeTimelineUs += clipActualDurationUs
                } finally {
                    try { extractor.release() } catch (_: Exception) {}
                }
            }

            if (isCancelled.get()) {
                cleanup(muxer, isMuxerStarted, outputFile)
                return@withContext null
            }

            if (muxer != null && isMuxerStarted) {
                muxer.stop()
                muxer.release()
                muxer = null
                isMuxerStarted = false
            }

            onProgress(1.0f, "Export completed successfully!")
            if (outputFile.exists() && outputFile.length() > 0) outputFile else {
                outputFile.delete()
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Legacy fallback export failed", e)
            cleanup(muxer, isMuxerStarted, outputFile)
            null
        }
    }

    private fun cleanup(muxer: MediaMuxer?, isStarted: Boolean, outputFile: File) {
        try {
            if (muxer != null && isStarted) muxer.stop()
            muxer?.release()
        } catch (_: Exception) {}
        if (outputFile.exists()) outputFile.delete()
    }
}
