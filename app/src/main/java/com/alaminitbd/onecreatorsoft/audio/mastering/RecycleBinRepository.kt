package com.alaminitbd.onecreatorsoft.audio.mastering

import android.content.Context
import android.net.Uri
import android.util.Log
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ExportHistoryEntity
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.data.RecycleBinEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.ceil

sealed class DeleteActionOutcome {
    data class MovedToRecycleBin(val item: RecycleBinEntity) : DeleteActionOutcome()
    data object Restored : DeleteActionOutcome()
    data object PermanentlyDeleted : DeleteActionOutcome()
    data class BlockedProtectedOriginal(val reason: String) : DeleteActionOutcome()
    data class Failed(val reason: String) : DeleteActionOutcome()
}

data class CleanupRunSummary(
    val inspectedExpiredCount: Int = 0,
    val purgedCount: Int = 0,
    val skippedProtectedCount: Int = 0
)

/**
 * Manages 30-day soft deletion, dependency-aware original recording protection,
 * safe restoration to active project, and permanent purging.
 */
class RecycleBinRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val TAG = "RecycleBinRepo"
    private val projectDao = database.projectDao()
    private val masteringDao = database.masteringDao()

    companion object {
        const val RETENTION_DAYS = 30
        const val RETENTION_MS = 30L * 24L * 60L * 60L * 1000L

        fun remainingDays(expiresAt: Long, nowMs: Long = System.currentTimeMillis()): Int {
            val diff = (expiresAt - nowMs).coerceAtLeast(0L)
            return ceil(diff / 86_400_000.0).toInt().coerceIn(0, RETENTION_DAYS)
        }
    }

    fun observeRecycleBinItems(): Flow<List<RecycleBinEntity>> {
        return masteringDao.observeRecycleBinItems()
    }

    suspend fun detectVersionLevel(asset: MediaAssetEntity): AudioVersionLevel = withContext(Dispatchers.IO) {
        val meta = asset.metadata
        when {
            meta.contains("\"versionType\":\"MASTER\"") ||
                asset.displayName.startsWith("Master:", ignoreCase = true) ||
                asset.originalFileName.startsWith("MASTER_", ignoreCase = true) -> AudioVersionLevel.MASTER
            meta.contains("processedFromAssetId") ||
                asset.displayName.startsWith("DSP [", ignoreCase = true) ||
                asset.originalFileName.startsWith("DSP_", ignoreCase = true) ||
                database.audioDspDao().getRecordByProcessedAssetId(asset.id) != null -> AudioVersionLevel.PROCESSED
            else -> AudioVersionLevel.ORIGINAL
        }
    }

    suspend fun hasActiveDependenciesForAsset(assetId: String, fileUri: String): Boolean = withContext(Dispatchers.IO) {
        val activeDerivedAssets = masteringDao.countActiveAssetsDependingOn(assetId, fileUri)
        val activeDspChildren = masteringDao.countActiveDspRecordsDependingOnOriginal(assetId)
        val activeExports = masteringDao.countActiveExportsDependingOnAsset(assetId, fileUri)
        activeDerivedAssets > 0 || activeDspChildren > 0 || activeExports > 0
    }

    suspend fun softDeleteMediaAsset(
        asset: MediaAssetEntity,
        nowMs: Long = System.currentTimeMillis()
    ): DeleteActionOutcome = withContext(Dispatchers.IO) {
        val existing = masteringDao.getRecycleBinItemByAssetId(asset.id)
        if (existing != null) {
            return@withContext DeleteActionOutcome.MovedToRecycleBin(existing)
        }

        val version = detectVersionLevel(asset)
        val hasDeps = if (version == AudioVersionLevel.ORIGINAL) {
            hasActiveDependenciesForAsset(asset.id, asset.localUri)
        } else {
            false
        }

        if (version == AudioVersionLevel.ORIGINAL && hasDeps) {
            return@withContext DeleteActionOutcome.BlockedProtectedOriginal(
                "Protected Original Recording: active Processed/Master/Export files in this project depend on this recording."
            )
        }

        val project = projectDao.getProjectById(asset.projectId)
        val recycleItem = RecycleBinEntity(
            id = UUID.randomUUID().toString(),
            projectId = asset.projectId,
            projectName = project?.name ?: "Unknown Project",
            itemType = "MEDIA_ASSET",
            assetId = asset.id,
            exportHistoryId = null,
            originalAssetId = if (version == AudioVersionLevel.ORIGINAL) asset.id else null,
            versionType = version.code,
            displayName = asset.displayName,
            fileUri = asset.localUri,
            mimeType = asset.mimeType,
            fileSize = asset.fileSize,
            durationMs = asset.duration,
            deletedAt = nowMs,
            expiresAt = nowMs + RETENTION_MS,
            isProtectedOriginal = version == AudioVersionLevel.ORIGINAL,
            metadataJson = asset.metadata
        )

        projectDao.softDeleteMediaAsset(asset.id, nowMs)
        masteringDao.insertRecycleBinItem(recycleItem)
        DeleteActionOutcome.MovedToRecycleBin(recycleItem)
    }

    suspend fun softDeleteExportHistory(
        exportEntry: ExportHistoryEntity,
        nowMs: Long = System.currentTimeMillis()
    ): DeleteActionOutcome = withContext(Dispatchers.IO) {
        val existing = masteringDao.getRecycleBinItemByExportId(exportEntry.id)
        if (existing != null) {
            return@withContext DeleteActionOutcome.MovedToRecycleBin(existing)
        }

        val recycleItem = RecycleBinEntity(
            id = UUID.randomUUID().toString(),
            projectId = exportEntry.projectId,
            projectName = exportEntry.projectName,
            itemType = "EXPORT_RECORD",
            assetId = exportEntry.masterAssetId,
            exportHistoryId = exportEntry.id,
            originalAssetId = exportEntry.originalAssetId,
            versionType = exportEntry.versionType,
            displayName = exportEntry.fileName,
            fileUri = exportEntry.fileUri,
            mimeType = exportEntry.mimeType,
            fileSize = exportEntry.fileSize,
            durationMs = exportEntry.durationMs,
            deletedAt = nowMs,
            expiresAt = nowMs + RETENTION_MS,
            isProtectedOriginal = false
        )

        masteringDao.softDeleteExportHistory(exportEntry.id, nowMs)
        exportEntry.masterAssetId?.let { masterAssetId ->
            projectDao.softDeleteMediaAsset(masterAssetId, nowMs)
        }
        masteringDao.insertRecycleBinItem(recycleItem)
        DeleteActionOutcome.MovedToRecycleBin(recycleItem)
    }

    suspend fun restoreItem(itemId: String): DeleteActionOutcome = withContext(Dispatchers.IO) {
        val item = masteringDao.getRecycleBinItemById(itemId)
            ?: return@withContext DeleteActionOutcome.Failed("Recycle Bin item not found")

        val project = projectDao.getProjectById(item.projectId)
            ?: return@withContext DeleteActionOutcome.Failed("Original project no longer exists")

        if (item.itemType == "MEDIA_ASSET") {
            val assetId = item.assetId
            if (assetId != null) {
                val asset = projectDao.getMediaAssetById(assetId)
                if (asset == null) {
                    masteringDao.deleteRecycleBinItemById(itemId)
                    return@withContext DeleteActionOutcome.Failed("Original database record no longer exists")
                }
                projectDao.restoreMediaAsset(assetId)
            }
        } else if (item.itemType == "EXPORT_RECORD") {
            val exportId = item.exportHistoryId
            if (exportId != null) {
                val exportRow = masteringDao.getExportHistoryById(exportId)
                if (exportRow == null) {
                    masteringDao.deleteRecycleBinItemById(itemId)
                    return@withContext DeleteActionOutcome.Failed("Original export record no longer exists")
                }
                masteringDao.restoreExportHistory(exportId)
                item.assetId?.let { linkedMasterId ->
                    if (projectDao.getMediaAssetById(linkedMasterId) != null) {
                        projectDao.restoreMediaAsset(linkedMasterId)
                    }
                }
            }
        }

        // Clean idempotent removal from Recycle Bin (project membership preserved, no duplicates created)
        masteringDao.deleteRecycleBinItemById(itemId)
        projectDao.markProjectOpened(project.id)
        DeleteActionOutcome.Restored
    }

    suspend fun permanentlyDeleteItem(itemId: String): DeleteActionOutcome = withContext(Dispatchers.IO) {
        val item = masteringDao.getRecycleBinItemById(itemId)
            ?: return@withContext DeleteActionOutcome.Failed("Recycle Bin item not found")

        if (isDeletionBlockedByOriginalProtection(item)) {
            masteringDao.insertRecycleBinItem(item.copy(isProtectedOriginal = true))
            return@withContext DeleteActionOutcome.BlockedProtectedOriginal(
                "Original recording is protected because active Processed, Master, or Export items depend on it."
            )
        }

        val ignoreAssetId = item.assetId ?: ""
        val ignoreExportId = item.exportHistoryId ?: ""

        val sharedWithActiveAsset = masteringDao.countOtherActiveAssetsWithUri(item.fileUri, ignoreAssetId) > 0
        val sharedWithActiveExport = masteringDao.countOtherActiveExportsWithUri(item.fileUri, ignoreExportId) > 0

        if (!sharedWithActiveAsset && !sharedWithActiveExport && item.fileUri.startsWith("file://")) {
            try {
                val targetFile = File(Uri.parse(item.fileUri).path ?: "")
                if (targetFile.exists()) {
                    targetFile.delete()
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed deleting local file for ${item.displayName}: ${t.message}")
            }
        }

        if (item.itemType == "MEDIA_ASSET" && item.assetId != null) {
            projectDao.deleteMediaAssetById(item.assetId)
        } else if (item.itemType == "EXPORT_RECORD" && item.exportHistoryId != null) {
            masteringDao.permanentlyDeleteExportHistory(item.exportHistoryId)
            item.assetId?.let { linkedMasterAssetId ->
                val linkedAsset = projectDao.getMediaAssetById(linkedMasterAssetId)
                if (linkedAsset != null && linkedAsset.isDeleted) {
                    projectDao.deleteMediaAssetById(linkedMasterAssetId)
                }
            }
        }

        masteringDao.deleteRecycleBinItemById(itemId)
        DeleteActionOutcome.PermanentlyDeleted
    }

    suspend fun purgeExpiredItems(nowMs: Long = System.currentTimeMillis()): CleanupRunSummary =
        withContext(Dispatchers.IO) {
            val expired = masteringDao.getExpiredRecycleBinItems(nowMs)
            var purged = 0
            var skippedProtected = 0
            for (item in expired) {
                when (permanentlyDeleteItem(item.id)) {
                    is DeleteActionOutcome.PermanentlyDeleted -> purged++
                    is DeleteActionOutcome.BlockedProtectedOriginal -> skippedProtected++
                    else -> Unit
                }
            }
            CleanupRunSummary(
                inspectedExpiredCount = expired.size,
                purgedCount = purged,
                skippedProtectedCount = skippedProtected
            )
        }

    private suspend fun isDeletionBlockedByOriginalProtection(item: RecycleBinEntity): Boolean {
        val assetId = item.assetId ?: return false
        val isOriginal = item.versionType == AudioVersionLevel.ORIGINAL.code || item.isProtectedOriginal
        if (!isOriginal) return false
        return hasActiveDependenciesForAsset(assetId, item.fileUri)
    }
}
