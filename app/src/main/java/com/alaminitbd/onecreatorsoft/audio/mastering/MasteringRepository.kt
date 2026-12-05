package com.alaminitbd.onecreatorsoft.audio.mastering

import android.content.Context
import android.net.Uri
import android.util.Log
import com.alaminitbd.onecreatorsoft.audio.dsp.AudioProcessingRepository
import com.alaminitbd.onecreatorsoft.audio.dsp.LoudnessAnalysisResult
import com.alaminitbd.onecreatorsoft.audio.dsp.LoudnessAnalyzer
import com.alaminitbd.onecreatorsoft.audio.dsp.PcmAudioUtils
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ExportHistoryEntity
import com.alaminitbd.onecreatorsoft.data.ExportType
import com.alaminitbd.onecreatorsoft.data.MasteringPresetEntity
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.ProjectExportEntity
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Orchestrates 3-level audio lineage (ORIGINAL -> PROCESSED -> MASTER),
 * non-destructive mastering previews, validated exports, Export History, and custom presets.
 */
class MasteringRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val TAG = "MasteringRepository"
    private val projectDao = database.projectDao()
    private val dspDao = database.audioDspDao()
    private val masteringDao = database.masteringDao()
    private val processingRepo = AudioProcessingRepository(context, database)
    private val exportEngine = AudioExportEngine(context)

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val configAdapter = moshi.adapter(MasteringConfiguration::class.java).lenient()

    fun observeAllExportHistory(): Flow<List<ExportHistoryEntity>> =
        masteringDao.observeAllExportHistory()

    fun observeProjectExportHistory(projectId: String): Flow<List<ExportHistoryEntity>> =
        masteringDao.observeProjectExportHistory(projectId)

    fun observeCustomPresets(): Flow<List<MasteringPresetEntity>> =
        masteringDao.observeCustomMasteringPresets()

    fun encodeConfig(config: MasteringConfiguration): String = configAdapter.toJson(config)

    fun decodeConfig(json: String): MasteringConfiguration? = try {
        configAdapter.fromJson(json)
    } catch (_: Throwable) {
        null
    }

    suspend fun loadProjectAudioSources(projectId: String): List<MasteringAudioSource> =
        withContext(Dispatchers.IO) {
            val assets = projectDao.getMediaAssetsByType(projectId, MediaType.AUDIO).first()
            assets.map { asset -> classifySource(asset) }
        }

    suspend fun classifySource(asset: MediaAssetEntity): MasteringAudioSource =
        withContext(Dispatchers.IO) {
            val metaJson = asset.metadata
            val dspRecord = dspDao.getRecordByProcessedAssetId(asset.id)
            val version = when {
                metaJson.contains("\"versionType\":\"MASTER\"") ||
                    asset.displayName.startsWith("Master:", ignoreCase = true) ||
                    asset.originalFileName.startsWith("MASTER_", ignoreCase = true) -> AudioVersionLevel.MASTER
                dspRecord != null ||
                    metaJson.contains("processedFromAssetId") ||
                    asset.displayName.startsWith("DSP [", ignoreCase = true) ||
                    asset.originalFileName.startsWith("DSP_", ignoreCase = true) -> AudioVersionLevel.PROCESSED
                else -> AudioVersionLevel.ORIGINAL
            }

            val originalId = when (version) {
                AudioVersionLevel.ORIGINAL -> asset.id
                AudioVersionLevel.PROCESSED -> dspRecord?.sourceAssetId ?: extractJsonField(metaJson, "processedFromAssetId")
                AudioVersionLevel.MASTER -> extractJsonField(metaJson, "originalAssetId")
                    ?: dspRecord?.sourceAssetId
                    ?: extractJsonField(metaJson, "sourceAssetId")
            }
            val processedId = when (version) {
                AudioVersionLevel.PROCESSED -> asset.id
                AudioVersionLevel.MASTER -> extractJsonField(metaJson, "processedAssetId")
                AudioVersionLevel.ORIGINAL -> null
            }

            val localFile = uriToFile(asset.localUri)
            val wavMeta = if (localFile != null && localFile.exists()) {
                PcmAudioUtils.parseWavMetadata(localFile)
            } else null

            MasteringAudioSource(
                asset = asset,
                versionLevel = version,
                originalAssetId = originalId,
                processedAssetId = processedId,
                sampleRate = wavMeta?.sampleRate ?: 48000,
                channels = wavMeta?.channels ?: 1,
                bitDepth = wavMeta?.bitDepth ?: 16
            )
        }

    suspend fun resolvePlayableComparisonFiles(source: MasteringAudioSource): Triple<File?, File?, File?> =
        withContext(Dispatchers.IO) {
            val origAsset = source.originalAssetId?.let { projectDao.getMediaAssetById(it) }
                ?: if (source.versionLevel == AudioVersionLevel.ORIGINAL) source.asset else null
            val procAsset = source.processedAssetId?.let { projectDao.getMediaAssetById(it) }
                ?: if (source.versionLevel == AudioVersionLevel.PROCESSED) source.asset else null
            val masterAsset = if (source.versionLevel == AudioVersionLevel.MASTER) source.asset else null

            Triple(
                origAsset?.let { processingRepo.resolveReadableWavFileForAsset(source.asset.projectId, it) },
                procAsset?.let { processingRepo.resolveReadableWavFileForAsset(source.asset.projectId, it) },
                masterAsset?.let { uriToFile(it.localUri)?.takeIf { f -> f.exists() } }
            )
        }

    suspend fun analyzeSource(source: MasteringAudioSource, config: MasteringConfiguration): LoudnessAnalysisResult? =
        withContext(Dispatchers.IO) {
            val wavFile = processingRepo.resolveReadableWavFileForAsset(source.asset.projectId, source.asset)
                ?: return@withContext null
            LoudnessAnalyzer.analyzeWavFile(wavFile, config.targetRmsDb, config.limiterCeilingDb)
        }

    /**
     * Renders a non-destructive temporary Master WAV in cacheDir for A/B preview auditioning & loudness comparison.
     */
    suspend fun renderMasterPreview(
        source: MasteringAudioSource,
        config: MasteringConfiguration,
        maxDurationMs: Long? = 45_000L,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float, ExportStage) -> Unit = { _, _ -> }
    ): MasteringResult? = withContext(Dispatchers.IO) {
        val sourceWav = processingRepo.resolveReadableWavFileForAsset(source.asset.projectId, source.asset)
            ?: return@withContext null

        val previewDir = File(context.cacheDir, "master_previews").apply { mkdirs() }
        // Keep only the latest few preview files so cache doesn't grow unbounded
        previewDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)?.forEach { it.delete() }

        val previewWav = File(previewDir, "preview_master_${System.currentTimeMillis()}.wav")
        AudioMasteringEngine.masterWavFile(
            sourceWavFile = sourceWav,
            outputWavFile = previewWav,
            configuration = config,
            maxDurationMs = maxDurationMs,
            cancelFlag = cancelFlag,
            onProgress = onProgress
        )
    }

    /**
     * Performs full non-destructive Mastering + Validated Export + Level-3 Master registration + Export History insert.
     */
    suspend fun executeMasterExport(
        projectId: String,
        source: MasteringAudioSource,
        config: MasteringConfiguration,
        destinationType: ExportDestinationType,
        safTargetUri: Uri? = null,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onProgress: (Float, ExportStage) -> Unit = { _, _ -> }
    ): MasterExportCallResult = withContext(Dispatchers.IO) {
        val project = projectDao.getProjectById(projectId)
        val projectName = project?.name ?: "Project"

        onProgress(0.02f, ExportStage.PREPARING)
        val sourceWav = processingRepo.resolveReadableWavFileForAsset(projectId, source.asset)
            ?: return@withContext MasterExportCallResult.Failed("Source audio file missing or unreadable")

        if (config.exportFormat == MasteringExportFormat.MP3_UNAVAILABLE) {
            return@withContext MasterExportCallResult.Failed(AudioCodecCapabilities.probeSupport().mp3UnavailableReason)
        }
        if (destinationType == ExportDestinationType.SAF_URI && safTargetUri == null) {
            return@withContext MasterExportCallResult.Failed("Please choose a destination file location")
        }

        val scratchDir = File(context.cacheDir, "master_work").apply { mkdirs() }
        val tempMasterWav = File(scratchDir, "master_work_${System.nanoTime()}.wav")

        try {
            val masterResult = AudioMasteringEngine.masterWavFile(
                sourceWavFile = sourceWav,
                outputWavFile = tempMasterWav,
                configuration = config,
                maxDurationMs = null,
                cancelFlag = cancelFlag,
                onProgress = { p, st -> onProgress((p * 0.44f).coerceIn(0f, 0.44f), st) }
            )

            if (cancelFlag.get()) {
                tempMasterWav.delete()
                return@withContext MasterExportCallResult.Cancelled
            }
            if (masterResult == null) {
                tempMasterWav.delete()
                return@withContext MasterExportCallResult.Failed("Audio mastering stage failed")
            }

            val defaultBase = AudioExportEngine.sanitizeFileBaseName(
                config.customFileName.ifBlank {
                    val rawName = source.asset.displayName.substringBeforeLast('.')
                    "${rawName}_MASTER"
                }
            )
            val effectiveConfig = config.copy(customFileName = defaultBase)

            val exportPayload = exportEngine.exportMasterWav(
                projectId = projectId,
                masterWavFile = tempMasterWav,
                config = effectiveConfig,
                destinationType = destinationType,
                safTargetUri = safTargetUri,
                cancelFlag = cancelFlag,
                onStageProgress = onProgress
            )

            tempMasterWav.delete()

            when (exportPayload) {
                ExportResultPayload.Cancelled -> MasterExportCallResult.Cancelled
                is ExportResultPayload.Failure -> MasterExportCallResult.Failed(exportPayload.reason)
                is ExportResultPayload.Success -> {
                    val now = System.currentTimeMillis()
                    val v = exportPayload.validation
                    val masterAsset: MediaAssetEntity? = if (destinationType == ExportDestinationType.PROJECT) {
                        val masterId = UUID.randomUUID().toString()
                        val lineageMeta = buildString {
                            append("{\"versionType\":\"MASTER\"")
                            append(",\"sourceAssetId\":\"${source.asset.id}\"")
                            source.originalAssetId?.let { append(",\"originalAssetId\":\"$it\"") }
                            source.processedAssetId?.let { append(",\"processedAssetId\":\"$it\"") }
                            append(",\"presetId\":\"${effectiveConfig.presetId}\"}")
                        }
                        val entity = MediaAssetEntity(
                            id = masterId,
                            projectId = projectId,
                            folderId = source.asset.folderId,
                            displayName = "Master: ${exportPayload.fileName}",
                            originalFileName = exportPayload.fileName,
                            mediaType = MediaType.AUDIO,
                            mimeType = effectiveConfig.exportFormat.mimeType,
                            localUri = exportPayload.resolvedUriString,
                            thumbnailUri = null,
                            fileSize = v.fileSize,
                            duration = v.durationMs.coerceAtLeast(source.asset.duration),
                            createdAt = now,
                            updatedAt = now,
                            metadata = lineageMeta
                        )
                        projectDao.insertMediaAsset(entity)

                        // Also add compatibility entry in project_exports
                        val legacyExportType = when (effectiveConfig.exportFormat) {
                            MasteringExportFormat.WAV_16,
                            MasteringExportFormat.WAV_24 -> ExportType.AUDIO_WAV
                            MasteringExportFormat.AAC_M4A -> ExportType.AUDIO_M4A
                            MasteringExportFormat.MP3_UNAVAILABLE -> ExportType.AUDIO_MP3
                        }
                        projectDao.insertExport(
                            ProjectExportEntity(
                                id = UUID.randomUUID().toString(),
                                projectId = projectId,
                                fileUri = exportPayload.resolvedUriString,
                                fileName = exportPayload.fileName,
                                exportType = legacyExportType,
                                resolution = "${v.sampleRate}Hz / ${v.bitDepth}-bit / ${v.channels}ch",
                                duration = v.durationMs,
                                fileSize = v.fileSize,
                                createdAt = now,
                                status = ExportStage.COMPLETED.code
                            )
                        )
                        entity
                    } else null

                    val historyEntry = ExportHistoryEntity(
                        id = UUID.randomUUID().toString(),
                        projectId = projectId,
                        projectName = projectName,
                        sourceAssetId = source.asset.id,
                        originalAssetId = source.originalAssetId,
                        processedAssetId = source.processedAssetId,
                        masterAssetId = masterAsset?.id,
                        versionType = AudioVersionLevel.MASTER.code,
                        fileName = exportPayload.fileName,
                        exportFormat = effectiveConfig.exportFormat.code,
                        mimeType = effectiveConfig.exportFormat.mimeType,
                        sampleRate = v.sampleRate,
                        channelCount = v.channels,
                        bitDepth = v.bitDepth,
                        bitrateKbps = if (effectiveConfig.exportFormat == MasteringExportFormat.AAC_M4A) effectiveConfig.aacBitrateKbps else 0,
                        durationMs = v.durationMs,
                        fileSize = v.fileSize,
                        destinationType = destinationType.code,
                        fileUri = exportPayload.resolvedUriString,
                        status = ExportStage.COMPLETED.code,
                        masteringConfigJson = encodeConfig(effectiveConfig),
                        createdAt = now
                    )
                    masteringDao.insertExportHistory(historyEntry)
                    projectDao.markProjectOpened(projectId, now)

                    MasterExportCallResult.Success(
                        outcome = AudioExportOutcome(
                            exportHistory = historyEntry,
                            masterAsset = masterAsset,
                            resolvedUriString = exportPayload.resolvedUriString,
                            localPlayableFile = exportPayload.localPlayableFile,
                            validation = v
                        ),
                        analysisSummary = masterResult.summary
                    )
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Mastering export error", t)
            tempMasterWav.delete()
            MasterExportCallResult.Failed(t.message ?: "Mastering export failed")
        }
    }

    suspend fun saveCustomPreset(name: String, config: MasteringConfiguration): MasteringPresetEntity =
        withContext(Dispatchers.IO) {
            val cleanName = name.trim().ifBlank { "Custom Master Preset" }
            val entity = MasteringPresetEntity(
                id = "custom_master_${UUID.randomUUID()}",
                name = cleanName,
                settingsJson = encodeConfig(config.copy(presetId = cleanName)),
                createdAt = System.currentTimeMillis()
            )
            masteringDao.insertCustomMasteringPreset(entity)
            entity
        }

    suspend fun deleteCustomPreset(id: String) = withContext(Dispatchers.IO) {
        masteringDao.deleteCustomMasteringPreset(id)
    }

    private fun uriToFile(uriString: String): File? {
        return try {
            val parsed = Uri.parse(uriString)
            if (parsed.scheme == "file" || parsed.scheme.isNullOrBlank()) {
                File(parsed.path ?: uriString)
            } else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractJsonField(json: String, field: String): String? {
        if (json.isBlank()) return null
        val regex = Regex("\"$field\"\\s*:\\s*\"([^\"]+)\"")
        return regex.find(json)?.groupValues?.getOrNull(1)
    }
}

sealed class MasterExportCallResult {
    data class Success(
        val outcome: AudioExportOutcome,
        val analysisSummary: MasteringAnalysisSummary
    ) : MasterExportCallResult()

    data class Failed(val reason: String) : MasterExportCallResult()
    data object Cancelled : MasterExportCallResult()
}
