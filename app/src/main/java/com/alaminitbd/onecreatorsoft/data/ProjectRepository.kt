package com.alaminitbd.onecreatorsoft.data

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID

class ProjectRepository(
    private val context: Context,
    private val projectDao: ProjectDao,
    private val scriptDao: ScriptDao
) {
    private val TAG = "ProjectRepository"

    fun getProjectsByStatus(status: ProjectStatus): Flow<List<ProjectEntity>> =
        projectDao.getProjectsByStatus(status)

    fun getFavoriteProjects(): Flow<List<ProjectEntity>> =
        projectDao.getFavoriteProjects()

    fun getRecentProjects(limit: Int = 10): Flow<List<ProjectEntity>> =
        projectDao.getRecentProjects(limit)

    fun observeProjectById(id: String): Flow<ProjectEntity?> =
        projectDao.observeProjectById(id)

    fun getActiveProjectsCount(): Flow<Int> = projectDao.getActiveProjectsCount()
    fun getArchivedProjectsCount(): Flow<Int> = projectDao.getArchivedProjectsCount()
    fun getTrashProjectsCount(): Flow<Int> = projectDao.getTrashProjectsCount()
    fun getTotalProjectsCount(): Flow<Int> = projectDao.getTotalProjectsCount()
    fun getFavoriteProjectsCount(): Flow<Int> = projectDao.getFavoriteProjectsCount()

    suspend fun createProject(
        name: String,
        description: String = "",
        projectType: String = "video",
        language: String = "bn"
    ): ProjectEntity = withContext(Dispatchers.IO) {
        val projectId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val project = ProjectEntity(
            id = projectId,
            name = name.trim(),
            description = description.trim(),
            projectType = projectType,
            coverImageUri = null,
            createdAt = now,
            updatedAt = now,
            lastOpenedAt = now,
            status = ProjectStatus.ACTIVE,
            isFavorite = false,
            language = language
        )

        projectDao.insertProject(project)
        val folders = ProjectStorageManager.initializeProjectDirectories(context, projectId)
        projectDao.insertFolders(folders)

        // Initialize empty timeline
        projectDao.insertTimeline(
            ProjectTimelineEntity(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                timelineData = "{}",
                version = 1,
                updatedAt = now
            )
        )

        project
    }

    suspend fun openProject(projectId: String) = withContext(Dispatchers.IO) {
        projectDao.markProjectOpened(projectId)
    }

    suspend fun renameProject(projectId: String, newName: String) = withContext(Dispatchers.IO) {
        projectDao.renameProject(projectId, newName.trim())
    }

    suspend fun updateProjectDescription(projectId: String, newDescription: String) = withContext(Dispatchers.IO) {
        projectDao.updateProjectDescription(projectId, newDescription.trim())
    }

    suspend fun toggleFavorite(projectId: String, currentFavorite: Boolean) = withContext(Dispatchers.IO) {
        projectDao.setProjectFavorite(projectId, !currentFavorite)
    }

    suspend fun archiveProject(projectId: String) = withContext(Dispatchers.IO) {
        projectDao.updateProjectStatus(projectId, ProjectStatus.ARCHIVED)
    }

    suspend fun restoreProject(projectId: String) = withContext(Dispatchers.IO) {
        projectDao.updateProjectStatus(projectId, ProjectStatus.ACTIVE)
    }

    suspend fun moveToTrash(projectId: String) = withContext(Dispatchers.IO) {
        projectDao.updateProjectStatus(projectId, ProjectStatus.TRASH)
    }

    suspend fun permanentlyDeleteProject(projectId: String) = withContext(Dispatchers.IO) {
        // Safe delete: deletes Room project (cascades to assets, folders, scripts, timelines, exports in DB)
        projectDao.deleteProjectById(projectId)
        // Clean up app-managed scoped project directory
        ProjectStorageManager.deleteProjectStorage(context, projectId)
    }

    suspend fun duplicateProject(sourceProjectId: String): ProjectEntity? = withContext(Dispatchers.IO) {
        val original = projectDao.getProjectById(sourceProjectId) ?: return@withContext null
        val newId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val copy = original.copy(
            id = newId,
            name = "${original.name} (Copy)",
            createdAt = now,
            updatedAt = now,
            lastOpenedAt = now,
            status = ProjectStatus.ACTIVE,
            isFavorite = false
        )

        projectDao.insertProject(copy)
        val folders = ProjectStorageManager.initializeProjectDirectories(context, newId)
        projectDao.insertFolders(folders)

        // Duplicate scripts with fresh UUIDs and updated timestamps
        val originalScripts = projectDao.getScriptsListForProject(sourceProjectId)
        for (origScript in originalScripts) {
            val duplicatedScript = origScript.copy(
                id = UUID.randomUUID().toString(),
                projectId = newId,
                createdAt = now,
                updatedAt = now
            )
            projectDao.insertProjectScript(duplicatedScript)
        }

        // Duplicate timeline state if present
        val originalTimeline = projectDao.getTimelineForProject(sourceProjectId)
        if (originalTimeline != null) {
            projectDao.insertTimeline(
                originalTimeline.copy(
                    id = UUID.randomUUID().toString(),
                    projectId = newId,
                    updatedAt = now
                )
            )
        } else {
            projectDao.insertTimeline(
                ProjectTimelineEntity(
                    id = UUID.randomUUID().toString(),
                    projectId = newId,
                    timelineData = "{}",
                    version = 1,
                    updatedAt = now
                )
            )
        }

        // Note: ProjectStorageManager does not duplicate heavy video assets to save disk space
        copy
    }

    // Media Asset Operations
    fun getMediaAssets(projectId: String): Flow<List<MediaAssetEntity>> =
        projectDao.getMediaAssetsForProject(projectId)

    fun getMediaAssetsByType(projectId: String, type: MediaType): Flow<List<MediaAssetEntity>> =
        projectDao.getMediaAssetsByType(projectId, type)

    fun getAllActiveVideoAssets(): Flow<List<MediaAssetEntity>> =
        projectDao.getAllActiveVideoAssets()

    suspend fun getMediaAssetById(assetId: String): MediaAssetEntity? = withContext(Dispatchers.IO) {
        projectDao.getMediaAssetById(assetId)
    }

    suspend fun importMedia(
        projectId: String,
        sourceUri: Uri,
        fileName: String,
        mediaType: MediaType,
        mimeType: String,
        fileSize: Long = 0L,
        duration: Long = 0L,
        width: Int = 0,
        height: Int = 0
    ): MediaAssetEntity = withContext(Dispatchers.IO) {
        val (localUri, thumbUri) = ProjectStorageManager.importMediaFile(
            context, projectId, sourceUri, fileName, mediaType
        )

        val asset = MediaAssetEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            folderId = null,
            displayName = fileName,
            originalFileName = fileName,
            mediaType = mediaType,
            mimeType = mimeType,
            localUri = localUri.toString(),
            thumbnailUri = thumbUri,
            fileSize = fileSize,
            duration = duration,
            width = width,
            height = height,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            isFavorite = false,
            isMissing = false
        )

        projectDao.insertMediaAsset(asset)
        asset
    }

    suspend fun registerRecordedVideo(
        projectId: String,
        videoFile: java.io.File,
        durationMs: Long,
        width: Int = 1920,
        height: Int = 1080,
        metadataJson: String = "{}",
        precomputedThumbnailUri: String? = null
    ): MediaAssetEntity = withContext(Dispatchers.IO) {
        val uriString = Uri.fromFile(videoFile).toString()
        // Deduplication check: prevent multiple clicks from inserting duplicate records
        val existing = projectDao.getMediaAssetByUri(projectId, uriString)
        if (existing != null) {
            projectDao.markProjectOpened(projectId)
            return@withContext existing
        }

        val verifiedPrecomputedThumb = precomputedThumbnailUri?.takeIf { raw ->
            runCatching {
                val parsed = Uri.parse(raw)
                parsed.scheme == "file" && !parsed.path.isNullOrBlank() && java.io.File(parsed.path!!).exists()
            }.getOrDefault(false)
        }

        val thumbUri = verifiedPrecomputedThumb ?: try {
            ProjectStorageManager.generateVideoThumbnail(context, projectId, videoFile)?.toString()
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail generation failed, continuing without thumbnail", e)
            null
        }

        val safeMetadata = if (metadataJson.isBlank()) "{}" else metadataJson

        val asset = MediaAssetEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            folderId = null,
            displayName = videoFile.name,
            originalFileName = videoFile.name,
            mediaType = MediaType.VIDEO,
            mimeType = "video/mp4",
            localUri = uriString,
            thumbnailUri = thumbUri,
            fileSize = videoFile.length(),
            duration = durationMs,
            width = width,
            height = height,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            isFavorite = false,
            isMissing = false,
            metadata = safeMetadata
        )
        try {
            projectDao.insertMediaAsset(asset)
            projectDao.markProjectOpened(projectId)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to insert media asset record into Room database", e)
        }
        asset
    }

    suspend fun registerCapturedPhoto(
        projectId: String,
        photoFile: java.io.File,
        width: Int,
        height: Int,
        metadataJson: String = "{}"
    ): MediaAssetEntity = withContext(Dispatchers.IO) {
        val committedFile = ProjectStorageManager.commitPendingPhotoToProject(context, projectId, photoFile)
        val uriString = Uri.fromFile(committedFile).toString()
        val existing = projectDao.getMediaAssetByUri(projectId, uriString)
        if (existing != null) {
            projectDao.markProjectOpened(projectId)
            return@withContext existing
        }

        val thumbUri = try {
            ProjectStorageManager.generateImageThumbnail(context, projectId, committedFile)
        } catch (e: Exception) {
            Log.w(TAG, "Photo thumbnail generation failed, continuing without thumbnail", e)
            null
        }

        val asset = MediaAssetEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            folderId = null,
            displayName = committedFile.name,
            originalFileName = committedFile.name,
            mediaType = MediaType.IMAGE,
            mimeType = "image/jpeg",
            localUri = uriString,
            thumbnailUri = thumbUri?.toString(),
            fileSize = committedFile.length(),
            duration = 0L,
            width = width,
            height = height,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            isFavorite = false,
            isMissing = false,
            metadata = metadataJson
        )
        try {
            projectDao.insertMediaAsset(asset)
            projectDao.markProjectOpened(projectId)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to insert captured photo asset into Room database", e)
        }
        asset
    }

    suspend fun renameMediaAsset(assetId: String, newName: String) = withContext(Dispatchers.IO) {
        projectDao.renameMediaAsset(assetId, newName)
    }

    suspend fun toggleMediaFavorite(assetId: String, currentFavorite: Boolean) = withContext(Dispatchers.IO) {
        projectDao.setMediaAssetFavorite(assetId, !currentFavorite)
    }

    suspend fun relinkMediaAsset(assetId: String, newUri: Uri) = withContext(Dispatchers.IO) {
        projectDao.relinkMediaAsset(assetId, newUri.toString(), false)
    }

    suspend fun removeMediaAsset(asset: MediaAssetEntity, deleteLocalFile: Boolean = false) = withContext(Dispatchers.IO) {
        if (asset.mediaType == MediaType.AUDIO && !deleteLocalFile) {
            val db = AppDatabase.getDatabase(context)
            val recycleRepo = com.alaminitbd.onecreatorsoft.audio.mastering.RecycleBinRepository(context, db)
            recycleRepo.softDeleteMediaAsset(asset)
            return@withContext
        }
        projectDao.deleteMediaAsset(asset)
        if (deleteLocalFile && asset.localUri.startsWith("file://")) {
            try {
                val f = java.io.File(Uri.parse(asset.localUri).path ?: "")
                if (f.exists()) f.delete()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete file on media asset removal", e)
            }
        }
    }

    // Scripts Operations within Project
    fun getProjectScripts(projectId: String): Flow<List<ProjectScriptEntity>> =
        projectDao.getScriptsForProject(projectId)

    suspend fun saveProjectScript(
        projectId: String,
        scriptId: String? = null,
        title: String,
        content: String,
        language: String = "bn"
    ): ProjectScriptEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val script = ProjectScriptEntity(
            id = scriptId ?: UUID.randomUUID().toString(),
            projectId = projectId,
            title = title.trim(),
            content = content.trim(),
            language = language,
            createdAt = now,
            updatedAt = now
        )
        projectDao.insertProjectScript(script)
        // Also save to global ScriptEntity for backwards-compatibility
        scriptDao.insertScript(
            ScriptEntity(
                title = title.trim(),
                content = content.trim(),
                folder = "Project: $projectId"
            )
        )
        script
    }

    suspend fun deleteProjectScript(scriptId: String) = withContext(Dispatchers.IO) {
        projectDao.deleteProjectScriptById(scriptId)
    }
}
