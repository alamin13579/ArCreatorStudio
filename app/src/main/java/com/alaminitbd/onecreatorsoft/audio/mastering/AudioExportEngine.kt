package com.alaminitbd.onecreatorsoft.audio.mastering

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import com.alaminitbd.onecreatorsoft.audio.dsp.PcmAudioUtils
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Validated multi-format, multi-destination audio exporter.
 * - Writes validated 16-bit and 24-bit PCM WAV files.
 * - Encodes AAC (.m4a) cleanly via MediaCodec + MediaMuxer when supported, with container validation.
 * - Explicitly refuses unsupported MP3 output instead of faking .mp3 files.
 * - Supports Project Scoped Storage, SAF CreateDocument URIs, and MediaStore Audio (IS_PENDING scoped storage).
 */
class AudioExportEngine(private val context: Context) {

    private val TAG = "AudioExportEngine"

    fun buildUniqueFileName(
        rawBaseName: String,
        extension: String,
        existsInDestination: (String) -> Boolean
    ): String {
        val cleaned = sanitizeFileBaseName(rawBaseName)
        var candidate = "$cleaned.$extension"
        var index = 1
        while (existsInDestination(candidate)) {
            candidate = "$cleaned ($index).$extension"
            index++
        }
        return candidate
    }

    fun exportMasterWav(
        projectId: String,
        masterWavFile: File,
        config: MasteringConfiguration,
        destinationType: ExportDestinationType,
        safTargetUri: Uri? = null,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onStageProgress: (Float, ExportStage) -> Unit = { _, _ -> }
    ): ExportResultPayload {
        if (!masterWavFile.exists()) {
            return ExportResultPayload.Failure("Master WAV source missing")
        }
        val wavMeta = PcmAudioUtils.parseWavMetadata(masterWavFile)
            ?: return ExportResultPayload.Failure("Invalid master WAV header")

        if (config.exportFormat == MasteringExportFormat.MP3_UNAVAILABLE) {
            return ExportResultPayload.Failure(AudioCodecCapabilities.probeSupport().mp3UnavailableReason)
        }

        if (config.exportFormat == MasteringExportFormat.AAC_M4A && !AudioCodecCapabilities.probeSupport().aacM4aSupported) {
            return ExportResultPayload.Failure("AAC encoder unavailable on this device")
        }

        if (destinationType == ExportDestinationType.SAF_URI && safTargetUri == null) {
            return ExportResultPayload.Failure("No document destination URI selected")
        }

        val ext = config.exportFormat.extension
        val baseTitle = config.customFileName.ifBlank { "Master_${System.currentTimeMillis()}" }

        val projectExportsDir = ProjectStorageManager.getProjectFolderDir(
            context,
            projectId,
            ProjectStorageManager.FOLDER_EXPORTS
        )
        val scratchDir = File(context.cacheDir, "master_export_tmp").apply { mkdirs() }

        val fileName = when (destinationType) {
            ExportDestinationType.PROJECT -> buildUniqueFileName(baseTitle, ext) { name ->
                File(projectExportsDir, name).exists()
            }
            ExportDestinationType.MEDIA_STORE,
            ExportDestinationType.SAF_URI -> "${sanitizeFileBaseName(baseTitle)}.$ext"
        }

        val stagedFile = if (destinationType == ExportDestinationType.PROJECT) {
            File(projectExportsDir, fileName)
        } else {
            File(scratchDir, "staged_${System.nanoTime()}.$ext")
        }

        try {
            if (cancelFlag.get()) {
                stagedFile.delete()
                return ExportResultPayload.Cancelled
            }

            onStageProgress(0.45f, ExportStage.ENCODING)

            val encodedOk = when (config.exportFormat) {
                MasteringExportFormat.WAV_16,
                MasteringExportFormat.WAV_24 -> {
                    copyFileWithCancel(masterWavFile, stagedFile, cancelFlag)
                }
                MasteringExportFormat.AAC_M4A -> {
                    encodeWavToAacM4a(
                        sourceWavFile = masterWavFile,
                        outputM4aFile = stagedFile,
                        bitrateKbps = config.aacBitrateKbps,
                        cancelFlag = cancelFlag,
                        onProgress = { p -> onStageProgress(0.45f + p * 0.35f, ExportStage.ENCODING) }
                    )
                }
                MasteringExportFormat.MP3_UNAVAILABLE -> false
            }

            if (cancelFlag.get()) {
                stagedFile.delete()
                return ExportResultPayload.Cancelled
            }

            if (!encodedOk || !stagedFile.exists() || stagedFile.length() <= 0L) {
                stagedFile.delete()
                return ExportResultPayload.Failure("Encoding failed or produced empty file")
            }

            onStageProgress(0.85f, ExportStage.VALIDATING)
            val validation = validateExportedFile(stagedFile, config.exportFormat)
            if (!validation.isValid) {
                stagedFile.delete()
                return ExportResultPayload.Failure(validation.errorMessage ?: "Exported file failed container validation")
            }

            onStageProgress(0.92f, ExportStage.FINALIZING)

            return when (destinationType) {
                ExportDestinationType.PROJECT -> {
                    onStageProgress(1.0f, ExportStage.COMPLETED)
                    ExportResultPayload.Success(
                        fileName = fileName,
                        resolvedUriString = Uri.fromFile(stagedFile).toString(),
                        localPlayableFile = stagedFile,
                        validation = validation
                    )
                }
                ExportDestinationType.SAF_URI -> {
                    val uri = safTargetUri!!
                    val written = copyToSafUri(stagedFile, uri, cancelFlag)
                    stagedFile.delete()
                    if (cancelFlag.get()) {
                        try { DocumentsContract.deleteDocument(context.contentResolver, uri) } catch (_: Throwable) {}
                        ExportResultPayload.Cancelled
                    } else if (!written) {
                        ExportResultPayload.Failure("Failed writing audio to selected document URI")
                    } else {
                        onStageProgress(1.0f, ExportStage.COMPLETED)
                        ExportResultPayload.Success(
                            fileName = fileName,
                            resolvedUriString = uri.toString(),
                            localPlayableFile = null,
                            validation = validation
                        )
                    }
                }
                ExportDestinationType.MEDIA_STORE -> {
                    val mediaUri = writeToMediaStoreAudio(
                        stagedFile = stagedFile,
                        displayName = fileName,
                        mimeType = config.exportFormat.mimeType,
                        durationMs = wavMeta.durationMs,
                        cancelFlag = cancelFlag
                    )
                    stagedFile.delete()
                    if (cancelFlag.get()) {
                        ExportResultPayload.Cancelled
                    } else if (mediaUri == null) {
                        ExportResultPayload.Failure("Failed saving audio into device Music library")
                    } else {
                        onStageProgress(1.0f, ExportStage.COMPLETED)
                        ExportResultPayload.Success(
                            fileName = fileName,
                            resolvedUriString = mediaUri.toString(),
                            localPlayableFile = null,
                            validation = validation
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Audio export failed", t)
            stagedFile.delete()
            return ExportResultPayload.Failure(t.message ?: "Unexpected export failure")
        }
    }

    fun validateExportedFile(file: File, format: MasteringExportFormat): ExportValidationResult {
        if (!file.exists() || file.length() <= 0L) {
            return ExportValidationResult(false, false, errorMessage = "Export file missing or empty")
        }
        return when (format) {
            MasteringExportFormat.WAV_16,
            MasteringExportFormat.WAV_24 -> {
                val meta = PcmAudioUtils.parseWavMetadata(file)
                    ?: return ExportValidationResult(false, false, errorMessage = "Invalid RIFF/WAVE header")
                val expectedDepth = format.bitDepth
                if (meta.bitDepth != expectedDepth) {
                    return ExportValidationResult(
                        false,
                        false,
                        errorMessage = "WAV bit depth mismatch: expected $expectedDepth, got ${meta.bitDepth}"
                    )
                }
                val bytesRequired = meta.dataOffsetBytes + meta.dataSizeBytes
                if (file.length() < bytesRequired || meta.dataSizeBytes <= 0L) {
                    return ExportValidationResult(false, false, errorMessage = "Truncated WAV data chunk")
                }
                ExportValidationResult(
                    isValid = true,
                    containerVerified = true,
                    fileSize = file.length(),
                    durationMs = meta.durationMs,
                    sampleRate = meta.sampleRate,
                    channels = meta.channels,
                    bitDepth = meta.bitDepth
                )
            }
            MasteringExportFormat.AAC_M4A -> verifyM4aContainer(file)
            MasteringExportFormat.MP3_UNAVAILABLE -> ExportValidationResult(false, false, errorMessage = "MP3 unsupported")
        }
    }

    private fun verifyM4aContainer(file: File): ExportValidationResult {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    val sr = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
                    val ch = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
                    val durMs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000L else 0L
                    return ExportValidationResult(
                        isValid = true,
                        containerVerified = true,
                        fileSize = file.length(),
                        durationMs = durMs,
                        sampleRate = sr,
                        channels = ch,
                        bitDepth = 16
                    )
                }
            }
            ExportValidationResult(false, false, errorMessage = "M4A container has no audio track")
        } catch (t: Throwable) {
            ExportValidationResult(false, false, errorMessage = "M4A container validation failed: ${t.message}")
        } finally {
            try { extractor.release() } catch (_: Throwable) {}
        }
    }

    private fun encodeWavToAacM4a(
        sourceWavFile: File,
        outputM4aFile: File,
        bitrateKbps: Int,
        cancelFlag: AtomicBoolean,
        onProgress: (Float) -> Unit
    ): Boolean {
        val meta = PcmAudioUtils.parseWavMetadata(sourceWavFile) ?: return false
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var isMuxerStarted = false

        return try {
            val mime = MediaFormat.MIMETYPE_AUDIO_AAC
            val format = MediaFormat.createAudioFormat(mime, meta.sampleRate, meta.channels).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps.coerceIn(96, 320) * 1000)
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }

            codec = MediaCodec.createEncoderByType(mime)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            muxer = MediaMuxer(outputM4aFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var audioTrackIndex = -1

            // MediaCodec expects 16-bit signed PCM input frames. If source WAV is 24-bit, downsample cleanly per chunk.
            val bytesPerSrcSample = meta.bitDepth / 8
            val blockFrames = 1024
            val srcByteChunk = ByteArray(blockFrames * meta.channels * bytesPerSrcSample)
            val floatScratch = FloatArray(blockFrames * meta.channels)
            val pcm16Chunk = ByteArray(blockFrames * meta.channels * 2)

            val bufferInfo = MediaCodec.BufferInfo()
            var isInputEof = false
            var presentationTimeUs = 0L
            var remainingSrcBytes = meta.dataSizeBytes
            val totalSrcBytes = meta.dataSizeBytes.coerceAtLeast(1L)

            RandomAccessFile(sourceWavFile, "r").use { raf ->
                raf.seek(meta.dataOffsetBytes)
                while (!cancelFlag.get()) {
                    if (!isInputEof) {
                        val inIdx = codec.dequeueInputBuffer(10000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx) ?: continue
                            inBuf.clear()
                            if (remainingSrcBytes <= 0L) {
                                codec.queueInputBuffer(inIdx, 0, 0, presentationTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                isInputEof = true
                            } else {
                                val maxAccept = (inBuf.remaining() / (meta.channels * 2)) * (meta.channels * bytesPerSrcSample)
                                val toRead = minOf(srcByteChunk.size.toLong(), remainingSrcBytes, maxAccept.toLong().coerceAtLeast(meta.channels * bytesPerSrcSample.toLong())).toInt()
                                val read = raf.read(srcByteChunk, 0, toRead)
                                if (read <= 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, presentationTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    isInputEof = true
                                } else {
                                    remainingSrcBytes -= read
                                    val feedBytes: Int
                                    if (meta.bitDepth == 24) {
                                        val smp = PcmAudioUtils.pcm24BytesToFloats(srcByteChunk, read, floatScratch)
                                        val (b16, _) = PcmAudioUtils.floatsToPcm16Bytes(floatScratch, smp, pcm16Chunk)
                                        inBuf.put(pcm16Chunk, 0, b16)
                                        feedBytes = b16
                                    } else {
                                        inBuf.put(srcByteChunk, 0, read)
                                        feedBytes = read
                                    }
                                    val fedFrames = feedBytes / (meta.channels * 2)
                                    codec.queueInputBuffer(inIdx, 0, feedBytes, presentationTimeUs, 0)
                                    presentationTimeUs += (fedFrames.toLong() * 1_000_000L) / meta.sampleRate
                                    onProgress(((totalSrcBytes - remainingSrcBytes).toFloat() / totalSrcBytes.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!isMuxerStarted) {
                            audioTrackIndex = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            isMuxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        val isCodecConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                        if (outBuf != null && bufferInfo.size > 0 && !isCodecConfig && isMuxerStarted) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(audioTrackIndex, outBuf, bufferInfo)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            break
                        }
                    } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && isInputEof) {
                        break
                    }
                }
            }

            !cancelFlag.get() && isMuxerStarted && outputM4aFile.exists() && outputM4aFile.length() > 0L
        } catch (t: Throwable) {
            Log.e(TAG, "AAC encoding failed", t)
            false
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            if (isMuxerStarted) {
                try { muxer?.stop() } catch (_: Throwable) {}
            }
            try { muxer?.release() } catch (_: Throwable) {}
        }
    }

    private fun copyFileWithCancel(src: File, dst: File, cancelFlag: AtomicBoolean): Boolean {
        dst.parentFile?.mkdirs()
        BufferedInputStream(FileInputStream(src), 64 * 1024).use { input ->
            FileOutputStream(dst).use { output ->
                val buf = ByteArray(64 * 1024)
                var read: Int
                while (input.read(buf).also { read = it } != -1) {
                    if (cancelFlag.get()) return false
                    output.write(buf, 0, read)
                }
                output.flush()
            }
        }
        return !cancelFlag.get()
    }

    private fun copyToSafUri(src: File, uri: Uri, cancelFlag: AtomicBoolean): Boolean {
        return try {
            val os = context.contentResolver.openOutputStream(uri, "wt")
                ?: context.contentResolver.openOutputStream(uri)
                ?: return false
            os.use { output ->
                BufferedInputStream(FileInputStream(src), 64 * 1024).use { input ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        if (cancelFlag.get()) return false
                        output.write(buf, 0, read)
                    }
                    output.flush()
                }
            }
            !cancelFlag.get()
        } catch (t: Throwable) {
            Log.e(TAG, "SAF write failed", t)
            false
        }
    }

    private fun writeToMediaStoreAudio(
        stagedFile: File,
        displayName: String,
        mimeType: String,
        durationMs: Long,
        cancelFlag: AtomicBoolean
    ): Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/AR Creator Studio")
                put(MediaStore.Audio.Media.DURATION, durationMs)
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values) ?: return null
            return try {
                val ok = copyToSafUri(stagedFile, uri, cancelFlag)
                if (!ok || cancelFlag.get()) {
                    resolver.delete(uri, null, null)
                    null
                } else {
                    val finalizeValues = ContentValues().apply {
                        put(MediaStore.Audio.Media.IS_PENDING, 0)
                    }
                    resolver.update(uri, finalizeValues, null, null)
                    uri
                }
            } catch (t: Throwable) {
                try { resolver.delete(uri, null, null) } catch (_: Throwable) {}
                null
            }
        } else {
            // App-specific Music dir on legacy Android API < 29 avoids broad WRITE_EXTERNAL_STORAGE permission
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
            val exportDir = File(baseDir, "AR Creator Studio").apply { mkdirs() }
            val uniqueName = buildUniqueFileName(
                rawBaseName = displayName.substringBeforeLast('.'),
                extension = displayName.substringAfterLast('.', "wav"),
                existsInDestination = { File(exportDir, it).exists() }
            )
            val destFile = File(exportDir, uniqueName)
            return if (copyFileWithCancel(stagedFile, destFile, cancelFlag)) {
                Uri.fromFile(destFile)
            } else {
                destFile.delete()
                null
            }
        }
    }

    companion object {
        fun sanitizeFileBaseName(raw: String): String {
            val trimmed = raw.trim().substringBeforeLast('.')
            val cleaned = trimmed.replace(Regex("[^a-zA-Z0-9._ -]"), "_").trim()
            return cleaned.ifBlank { "Master_Export" }.take(64)
        }
    }
}

sealed class ExportResultPayload {
    data class Success(
        val fileName: String,
        val resolvedUriString: String,
        val localPlayableFile: File?,
        val validation: ExportValidationResult
    ) : ExportResultPayload()

    data class Failure(val reason: String) : ExportResultPayload()
    data object Cancelled : ExportResultPayload()
}
