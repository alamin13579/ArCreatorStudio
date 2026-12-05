package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.content.Context
import android.net.Uri
import android.os.StatFs
import com.alaminitbd.onecreatorsoft.audio.mastering.DeleteActionOutcome
import com.alaminitbd.onecreatorsoft.audio.mastering.RecycleBinRepository
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ExportHistoryEntity
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.alaminitbd.onecreatorsoft.data.RecycleBinEntity
import com.alaminitbd.onecreatorsoft.ui.screens.clearTemporaryCacheDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

enum class StorageCategoryType(val labelKey: String) {
    PROJECTS("storage_cat_projects"),
    RECORDINGS("storage_cat_recordings"),
    VIDEO_EXPORTS("storage_cat_video_exports"),
    AUDIO_EXPORTS("storage_cat_audio_exports"),
    IMAGES_GRAPHICS("storage_cat_images_graphics"),
    TEMPORARY_CACHE("storage_cat_temp_cache"),
    RECYCLE_BIN("storage_cat_recycle_bin")
}

data class StorageCategorySummary(
    val type: StorageCategoryType,
    val totalBytes: Long,
    val fileCount: Int
)

data class ManagedFileItem(
    val file: File,
    val displayName: String,
    val category: StorageCategoryType,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val mimeType: String,
    val isDeletableToolboxFile: Boolean
)

data class ProjectStorageUsage(
    val projectId: String,
    val projectName: String,
    val projectType: String,
    val totalBytes: Long,
    val fileCount: Int
)

data class StorageInspectorSnapshot(
    val totalManagedBytes: Long,
    val availableDeviceBytes: Long?, // null when measurement fails; never misrepresented as 0
    val categories: List<StorageCategorySummary>,
    val projectUsages: List<ProjectStorageUsage>,
    val largestFiles: List<ManagedFileItem>,
    val recentExports: List<ExportHistoryEntity>,
    val recycleBinItems: List<RecycleBinEntity>
)

object StorageInspectorEngine {

    fun measureAvailableDeviceBytes(rootDir: File): Long? {
        return try {
            if (!rootDir.exists()) return null
            val stat = StatFs(rootDir.absolutePath)
            val bytes = stat.availableBytes
            if (bytes < 0L) null else bytes
        } catch (_: Throwable) {
            null
        }
    }

    fun inferMimeType(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "mp4", "mkv", "mov" -> "video/mp4"
            "wav" -> "audio/wav"
            "m4a", "aac" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "pdf" -> "application/pdf"
            "txt", "lrc", "srt" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    suspend fun inspectStorage(
        context: Context,
        database: AppDatabase
    ): StorageInspectorSnapshot = withContext(Dispatchers.IO) {
        val projects = runCatching {
            database.projectDao().getRecentProjects(500).first()
        }.getOrDefault(emptyList())
        val exportHistory = runCatching {
            database.masteringDao().observeAllExportHistory().first()
        }.getOrDefault(emptyList())
        val recycleBinItems = runCatching {
            database.masteringDao().observeRecycleBinItems().first()
        }.getOrDefault(emptyList())

        inspectDirectories(
            filesDir = context.filesDir,
            cacheDir = context.cacheDir,
            externalCacheDir = context.externalCacheDir,
            projects = projects,
            recentExports = exportHistory.take(15),
            recycleBinItems = recycleBinItems
        )
    }

    /**
     * Pure directory & metadata aggregator testable cleanly in Robolectric/JVM sandboxes.
     */
    fun inspectDirectories(
        filesDir: File,
        cacheDir: File?,
        externalCacheDir: File?,
        projects: List<ProjectEntity>,
        recentExports: List<ExportHistoryEntity>,
        recycleBinItems: List<RecycleBinEntity>
    ): StorageInspectorSnapshot {
        val buckets = StorageCategoryType.values().associateWith { mutableListOf<ManagedFileItem>() }

        val recyclePaths = recycleBinItems.mapNotNull { item ->
            runCatching {
                val uri = Uri.parse(item.fileUri)
                if (uri.scheme == "file") uri.path?.let { File(it).canonicalPath } else null
            }.getOrNull()
        }.toSet()

        // Walk app-managed filesDir (projects/, toolbox_exports/, screen_recordings/, etc.)
        val projectBuckets = mutableMapOf<String, Pair<Long, Int>>()
        val projectsRoot = File(filesDir, "projects")
        val toolboxRoot = File(filesDir, "toolbox_exports")

        fun recordFile(file: File, forceCategory: StorageCategoryType? = null) {
            if (!file.exists() || !file.isFile) return
            val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            val category = forceCategory ?: when {
                canonical in recyclePaths -> StorageCategoryType.RECYCLE_BIN
                else -> classifyManagedFile(file, filesDir)
            }
            val size = file.length().coerceAtLeast(0L)
            val isToolboxDeletable = isUnderDirectory(file, toolboxRoot) && category != StorageCategoryType.RECYCLE_BIN
            val item = ManagedFileItem(
                file = file,
                displayName = file.name,
                category = category,
                sizeBytes = size,
                lastModifiedMs = file.lastModified(),
                mimeType = inferMimeType(file.name),
                isDeletableToolboxFile = isToolboxDeletable
            )
            buckets.getValue(category).add(item)

            if (isUnderDirectory(file, projectsRoot)) {
                val rel = file.relativeTo(projectsRoot).path
                val projectId = rel.substringBefore(File.separatorChar)
                if (projectId.isNotBlank()) {
                    val prev = projectBuckets[projectId] ?: (0L to 0)
                    projectBuckets[projectId] = (prev.first + size) to (prev.second + 1)
                }
            }
        }

        walkFiles(filesDir) { f -> recordFile(f) }
        if (cacheDir != null && cacheDir.exists()) {
            walkFiles(cacheDir) { f -> recordFile(f, StorageCategoryType.TEMPORARY_CACHE) }
        }
        if (externalCacheDir != null && externalCacheDir.exists() && externalCacheDir != cacheDir) {
            walkFiles(externalCacheDir) { f -> recordFile(f, StorageCategoryType.TEMPORARY_CACHE) }
        }

        // Account for any Recycle Bin metadata items whose file path wasn't found under filesDir
        var missingFileRecycleBytes = 0L
        var missingFileRecycleCount = 0
        for (item in recycleBinItems) {
            val path = runCatching {
                val uri = Uri.parse(item.fileUri)
                if (uri.scheme == "file") uri.path?.let { File(it).canonicalPath } else null
            }.getOrNull()
            val alreadyCountedOnDisk = path != null && buckets.getValue(StorageCategoryType.RECYCLE_BIN).any {
                runCatching { it.file.canonicalPath }.getOrNull() == path
            }
            if (!alreadyCountedOnDisk) {
                missingFileRecycleBytes += item.fileSize.coerceAtLeast(0L)
                missingFileRecycleCount++
            }
        }

        val summaries = StorageCategoryType.values().map { type ->
            val items = buckets.getValue(type)
            val diskBytes = items.sumOf { it.sizeBytes }
            val extraBytes = if (type == StorageCategoryType.RECYCLE_BIN) missingFileRecycleBytes else 0L
            val extraCount = if (type == StorageCategoryType.RECYCLE_BIN) missingFileRecycleCount else 0
            StorageCategorySummary(
                type = type,
                totalBytes = diskBytes + extraBytes,
                fileCount = items.size + extraCount
            )
        }

        val totalManaged = summaries.sumOf { it.totalBytes }
        val projectMap = projects.associateBy { it.id }
        val projectUsages = (projects.map { it.id } + projectBuckets.keys).distinct().map { pid ->
            val entity = projectMap[pid]
            val stats = projectBuckets[pid] ?: (0L to 0)
            ProjectStorageUsage(
                projectId = pid,
                projectName = entity?.name ?: "Project ($pid)",
                projectType = entity?.projectType ?: "video",
                totalBytes = stats.first,
                fileCount = stats.second
            )
        }.sortedByDescending { it.totalBytes }

        val allManagedFiles = buckets.values.flatten()
            .sortedByDescending { it.sizeBytes }
            .take(15)

        return StorageInspectorSnapshot(
            totalManagedBytes = totalManaged,
            availableDeviceBytes = measureAvailableDeviceBytes(filesDir),
            categories = summaries,
            projectUsages = projectUsages,
            largestFiles = allManagedFiles,
            recentExports = recentExports,
            recycleBinItems = recycleBinItems
        )
    }

    internal fun classifyManagedFile(file: File, filesDir: File): StorageCategoryType {
        val relPath = runCatching { file.relativeTo(filesDir).path.replace('\\', '/') }.getOrDefault(file.name)
        val ext = file.extension.lowercase()

        return when {
            relPath.contains("/${ProjectStorageManager.FOLDER_RECORDED_MEDIA}/") ||
                relPath.startsWith("screen_recordings/") -> StorageCategoryType.RECORDINGS

            relPath.contains("/${ProjectStorageManager.FOLDER_AUDIO}/") ||
                relPath.startsWith("toolbox_exports/audio/") ||
                ext in setOf("wav", "m4a", "aac", "mp3", "pcm") -> StorageCategoryType.AUDIO_EXPORTS

            relPath.contains("/${ProjectStorageManager.FOLDER_IMAGES}/") ||
                relPath.contains("/${ProjectStorageManager.FOLDER_THUMBNAILS}/") ||
                relPath.startsWith("toolbox_exports/barcodes/") ||
                relPath.startsWith("toolbox_exports/images/") ||
                relPath.startsWith("toolbox_exports/mockups/") ||
                ext in setOf("png", "jpg", "jpeg", "webp") -> StorageCategoryType.IMAGES_GRAPHICS

            relPath.contains("/${ProjectStorageManager.FOLDER_EXPORTS}/") ||
                ext in setOf("mp4", "mkv", "mov") -> StorageCategoryType.VIDEO_EXPORTS

            else -> StorageCategoryType.PROJECTS
        }
    }

    private fun isUnderDirectory(file: File, dir: File): Boolean {
        val filePath = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        val dirPath = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        return filePath.startsWith("$dirPath${File.separator}") || filePath == dirPath
    }

    private fun walkFiles(dir: File, visitor: (File) -> Unit) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                walkFiles(child, visitor)
            } else {
                visitor(child)
            }
        }
    }

    suspend fun clearAppTemporaryCache(context: Context): Long = withContext(Dispatchers.IO) {
        val internalFreed = clearTemporaryCacheDirectory(context.cacheDir)
        val externalFreed = if (context.externalCacheDir != null && context.externalCacheDir != context.cacheDir) {
            clearTemporaryCacheDirectory(context.externalCacheDir)
        } else 0L
        internalFreed + externalFreed
    }

    fun deleteStandaloneToolboxFile(file: File, filesDir: File): Boolean {
        val toolboxRoot = File(filesDir, "toolbox_exports")
        if (!isUnderDirectory(file, toolboxRoot)) return false
        return if (file.exists() && file.isFile) file.delete() else false
    }

    suspend fun restoreRecycleBinItem(
        context: Context,
        database: AppDatabase,
        itemId: String
    ): DeleteActionOutcome {
        return RecycleBinRepository(context, database).restoreItem(itemId)
    }

    suspend fun permanentlyDeleteRecycleBinItem(
        context: Context,
        database: AppDatabase,
        itemId: String
    ): DeleteActionOutcome {
        return RecycleBinRepository(context, database).permanentlyDeleteItem(itemId)
    }
}
