package com.alaminitbd.onecreatorsoft.audio.dsp

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.AudioProcessingRecordEntity
import com.alaminitbd.onecreatorsoft.data.CustomDspPresetEntity
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Repository orchestrating non-destructive offline DSP audio processing, original-asset lookup,
 * Room processing history & custom presets, and WAV file integrity.
 */
class AudioProcessingRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val TAG = "AudioProcessingRepo"
    private val projectDao = database.projectDao()
    private val dspDao = database.audioDspDao()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val settingsAdapter = moshi.adapter(AudioDspSettings::class.java).lenient()
    private val metricsAdapter = moshi.adapter(DspProcessingMetrics::class.java).lenient()

    data class ProcessedAudioOutcome(
        val originalAsset: MediaAssetEntity,
        val originalWavFile: File,
        val processedAsset: MediaAssetEntity,
        val processedWavFile: File,
        val record: AudioProcessingRecordEntity,
        val metrics: DspProcessingMetrics
    )

    fun observeProcessingHistory(projectId: String): Flow<List<AudioProcessingRecordEntity>> {
        return dspDao.getHistoryForProject(projectId)
    }

    fun observeCustomPresets(): Flow<List<CustomDspPresetEntity>> {
        return dspDao.getAllCustomPresets()
    }

    /**
     * Traces any processed asset back to its true original raw recording so DSP is NEVER chained
     * blindly on top of an already processed copy when the original is present.
     */
    suspend fun resolveOriginalAsset(assetId: String): MediaAssetEntity? = withContext(Dispatchers.IO) {
        var current = projectDao.getMediaAssetById(assetId) ?: return@withContext null
        val visited = mutableSetOf<String>()
        while (visited.add(current.id)) {
            val record = dspDao.getRecordByProcessedAssetId(current.id) ?: break
            val parent = projectDao.getMediaAssetById(record.sourceAssetId) ?: break
            val parentFile = uriToReadableFile(parent.localUri)
            if (parentFile != null && parentFile.exists()) {
                current = parent
            } else {
                break
            }
        }
        current
    }

    suspend fun resolveReadableWavFileForAsset(
        projectId: String,
        asset: MediaAssetEntity
    ): File? = withContext(Dispatchers.IO) {
        val rawFile = uriToReadableFile(asset.localUri) ?: return@withContext null
        if (!rawFile.exists()) return@withContext null
        if (rawFile.name.endsWith(".wav", ignoreCase = true) && PcmAudioUtils.parseWavMetadata(rawFile) != null) {
            return@withContext rawFile
        }
        // Non-WAV imported assets (m4a/mp3) are decoded non-destructively to a cached intermediate WAV master
        val cacheDir = ProjectStorageManager.getProjectFolderDir(context, projectId, ProjectStorageManager.FOLDER_ORIGINAL_MEDIA)
        val decodedWav = File(cacheDir, "SRC_MASTER_${asset.id}.wav")
        if (decodedWav.exists() && PcmAudioUtils.parseWavMetadata(decodedWav) != null) {
            return@withContext decodedWav
        }
        decodeCompressedAudioToWav(rawFile, decodedWav)
    }

    suspend fun analyzeAssetWav(
        projectId: String,
        asset: MediaAssetEntity,
        targetRmsDb: Float = -18.0f,
        peakCeilingDb: Float = -1.0f
    ): LoudnessAnalysisResult? = withContext(Dispatchers.IO) {
        val orig = resolveOriginalAsset(asset.id) ?: asset
        val wavFile = resolveReadableWavFileForAsset(projectId, orig) ?: return@withContext null
        LoudnessAnalyzer.analyzeWavFile(wavFile, targetRmsDb, peakCeilingDb)
    }

    suspend fun captureNoiseProfile(
        projectId: String,
        asset: MediaAssetEntity,
        startMs: Long = 0L,
        durationMs: Long = 1000L
    ): NoiseReductionConfig? = withContext(Dispatchers.IO) {
        val orig = resolveOriginalAsset(asset.id) ?: asset
        val wavFile = resolveReadableWavFileForAsset(projectId, orig) ?: return@withContext null
        AudioProcessingPipeline.captureNoiseProfileFromWav(wavFile, startMs, durationMs)
    }

    /**
     * Non-destructively processes [selectedAsset] (tracing back to original raw recording if available)
     * into a brand new WAV file & MediaAssetEntity, leaving original file untouched.
     */
    suspend fun processAssetNonDestructively(
        projectId: String,
        selectedAsset: MediaAssetEntity,
        settings: AudioDspSettings,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): ProcessedAudioOutcome? = withContext(Dispatchers.IO) {
        val trueOriginalAsset = resolveOriginalAsset(selectedAsset.id) ?: selectedAsset
        val originalWavFile = resolveReadableWavFileForAsset(projectId, trueOriginalAsset)
            ?: return@withContext null

        val audioDir = ProjectStorageManager.getProjectFolderDir(context, projectId, ProjectStorageManager.FOLDER_AUDIO)
        val safePresetSlug = settings.presetId.replace("[^a-zA-Z0-9_-]".toRegex(), "_").ifBlank { "custom" }
        val stamp = System.currentTimeMillis()
        val outputFile = File(audioDir, "DSP_${safePresetSlug}_$stamp.wav")

        // Double safeguard: guarantee unique file path and never overwrite original
        if (outputFile.absolutePath == originalWavFile.absolutePath) {
            return@withContext null
        }

        val pipeline = AudioProcessingPipeline(settings)
        val metrics = pipeline.processWavFileNonDestructively(
            sourceWavFile = originalWavFile,
            outputWavFile = outputFile,
            cancelFlag = cancelFlag,
            onProgress = onProgress
        ) ?: return@withContext null

        if (!outputFile.exists() || outputFile.length() <= 44L) {
            outputFile.delete()
            return@withContext null
        }

        val processedAssetId = UUID.randomUUID().toString()
        val processedDisplayName = "DSP [$safePresetSlug]: ${trueOriginalAsset.displayName}"
        val settingsJson = encodeSettings(settings)
        val metricsJson = encodeMetrics(metrics)

        val processedAsset = MediaAssetEntity(
            id = processedAssetId,
            projectId = projectId,
            folderId = trueOriginalAsset.folderId,
            displayName = processedDisplayName,
            originalFileName = outputFile.name,
            mediaType = MediaType.AUDIO,
            mimeType = "audio/wav",
            localUri = Uri.fromFile(outputFile).toString(),
            thumbnailUri = null,
            fileSize = outputFile.length(),
            duration = metrics.afterAnalysis.durationMs.coerceAtLeast(trueOriginalAsset.duration),
            createdAt = stamp,
            updatedAt = stamp,
            metadata = "{\"processedFromAssetId\":\"${trueOriginalAsset.id}\",\"presetId\":\"$safePresetSlug\"}"
        )
        projectDao.insertMediaAsset(processedAsset)

        val record = AudioProcessingRecordEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            sourceAssetId = trueOriginalAsset.id,
            processedAssetId = processedAssetId,
            sourceFileUri = trueOriginalAsset.localUri,
            processedFileUri = processedAsset.localUri,
            presetId = safePresetSlug,
            dspSettingsJson = settingsJson,
            metricsJson = metricsJson,
            createdAt = stamp
        )
        dspDao.insertProcessingRecord(record)

        ProcessedAudioOutcome(
            originalAsset = trueOriginalAsset,
            originalWavFile = originalWavFile,
            processedAsset = processedAsset,
            processedWavFile = outputFile,
            record = record,
            metrics = metrics
        )
    }

    suspend fun saveCustomPreset(name: String, settings: AudioDspSettings): CustomDspPresetEntity =
        withContext(Dispatchers.IO) {
            val cleanName = name.trim().ifBlank { "Custom Voice Preset" }
            val entity = CustomDspPresetEntity(
                id = "custom_${UUID.randomUUID()}",
                name = cleanName,
                settingsJson = encodeSettings(settings.copy(presetId = cleanName)),
                createdAt = System.currentTimeMillis()
            )
            dspDao.insertCustomPreset(entity)
            entity
        }

    suspend fun deleteCustomPreset(id: String) = withContext(Dispatchers.IO) {
        dspDao.deleteCustomPresetById(id)
    }

    fun encodeSettings(settings: AudioDspSettings): String = settingsAdapter.toJson(settings)

    fun decodeSettings(settingsJson: String): AudioDspSettings? = try {
        settingsAdapter.fromJson(settingsJson)
    } catch (e: Exception) {
        null
    }

    fun encodeMetrics(metrics: DspProcessingMetrics): String = metricsAdapter.toJson(metrics)

    fun decodeMetrics(metricsJson: String): DspProcessingMetrics? = try {
        metricsAdapter.fromJson(metricsJson)
    } catch (e: Exception) {
        null
    }

    private fun uriToReadableFile(uriString: String): File? {
        return try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file" || uri.scheme.isNullOrBlank()) {
                File(uri.path ?: uriString)
            } else null
        } catch (e: Exception) {
            null
        }
    }

    private fun decodeCompressedAudioToWav(sourceFile: File, targetWavFile: File): File? {
        val tempPcm = File(targetWavFile.parentFile, "temp_dec_${System.currentTimeMillis()}.pcm")
        return try {
            val extractor = MediaExtractor()
            extractor.setDataSource(sourceFile.absolutePath)
            var trackIndex = -1
            var sampleRate = 44100
            var channels = 1
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                    break
                }
            }
            if (trackIndex < 0) {
                extractor.release()
                return null
            }

            extractor.selectTrack(trackIndex)
            val fmt = extractor.getTrackFormat(trackIndex)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return null
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(fmt, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var isEos = false
            FileOutputStream(tempPcm).use { fos ->
                while (true) {
                    if (!isEos) {
                        val inIdx = codec.dequeueInputBuffer(5000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx) ?: continue
                            inBuf.clear()
                            val sz = extractor.readSampleData(inBuf, 0)
                            if (sz < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                isEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIdx = codec.dequeueOutputBuffer(info, 5000L)
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                    } else if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk)
                            fos.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && isEos) {
                        break
                    }
                }
                fos.flush()
            }
            codec.stop()
            codec.release()
            extractor.release()

            if (tempPcm.exists() && tempPcm.length() > 0L) {
                PcmAudioUtils.writeRawPcmToWav(tempPcm, targetWavFile, sampleRate, channels, 16)
                tempPcm.delete()
                if (targetWavFile.exists() && targetWavFile.length() > 44L) targetWavFile else null
            } else {
                tempPcm.delete()
                null
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Decode to WAV failed for ${sourceFile.name}: ${e.message}")
            tempPcm.delete()
            null
        }
    }
}
