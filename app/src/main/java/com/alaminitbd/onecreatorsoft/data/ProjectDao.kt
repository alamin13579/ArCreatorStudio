package com.alaminitbd.onecreatorsoft.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE status = :status ORDER BY updatedAt DESC")
    fun getProjectsByStatus(status: ProjectStatus): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE isFavorite = 1 AND status != 'TRASH' ORDER BY updatedAt DESC")
    fun getFavoriteProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE status = 'ACTIVE' ORDER BY lastOpenedAt DESC LIMIT :limit")
    fun getRecentProjects(limit: Int = 10): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    fun observeProjectById(id: String): Flow<ProjectEntity?>

    @Query("SELECT COUNT(*) FROM projects WHERE status = 'ACTIVE'")
    fun getActiveProjectsCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM projects WHERE status = 'ARCHIVED'")
    fun getArchivedProjectsCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM projects WHERE status = 'TRASH'")
    fun getTrashProjectsCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM projects")
    fun getTotalProjectsCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM projects WHERE isFavorite = 1 AND status != 'TRASH'")
    fun getFavoriteProjectsCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity)

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Query("UPDATE projects SET name = :name, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameProject(id: String, name: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE projects SET description = :description, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProjectDescription(id: String, description: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE projects SET lastOpenedAt = :openedAt WHERE id = :id")
    suspend fun markProjectOpened(id: String, openedAt: Long = System.currentTimeMillis())

    @Query("UPDATE projects SET status = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProjectStatus(id: String, status: ProjectStatus, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE projects SET isFavorite = :isFavorite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setProjectFavorite(id: String, isFavorite: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Delete
    suspend fun deleteProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    // Project Folders
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: ProjectFolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolders(folders: List<ProjectFolderEntity>)

    @Query("SELECT * FROM project_folders WHERE projectId = :projectId ORDER BY folderName ASC")
    fun getFoldersForProject(projectId: String): Flow<List<ProjectFolderEntity>>

    // Media Assets (active items exclude soft-deleted Recycle Bin items)
    @Query("SELECT * FROM media_assets WHERE projectId = :projectId AND isDeleted = 0 ORDER BY updatedAt DESC")
    fun getMediaAssetsForProject(projectId: String): Flow<List<MediaAssetEntity>>

    @Query("SELECT * FROM media_assets WHERE projectId = :projectId AND mediaType = :type AND isDeleted = 0 ORDER BY updatedAt DESC")
    fun getMediaAssetsByType(projectId: String, type: MediaType): Flow<List<MediaAssetEntity>>

    @Query("""
        SELECT ma.* FROM media_assets ma
        INNER JOIN projects p ON ma.projectId = p.id
        WHERE ma.mediaType = 'VIDEO' AND ma.isDeleted = 0 AND p.status != 'TRASH'
        ORDER BY ma.createdAt DESC
    """)
    fun getAllActiveVideoAssets(): Flow<List<MediaAssetEntity>>

    @Query("SELECT * FROM media_assets WHERE id = :id LIMIT 1")
    suspend fun getMediaAssetById(id: String): MediaAssetEntity?

    @Query("SELECT * FROM media_assets WHERE projectId = :projectId AND localUri = :localUri LIMIT 1")
    suspend fun getMediaAssetByUri(projectId: String, localUri: String): MediaAssetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMediaAsset(asset: MediaAssetEntity)

    @Update
    suspend fun updateMediaAsset(asset: MediaAssetEntity)

    @Query("UPDATE media_assets SET displayName = :name, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameMediaAsset(id: String, name: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE media_assets SET isFavorite = :isFavorite, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setMediaAssetFavorite(id: String, isFavorite: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE media_assets SET isMissing = :isMissing, localUri = :newUri, updatedAt = :updatedAt WHERE id = :id")
    suspend fun relinkMediaAsset(id: String, newUri: String, isMissing: Boolean = false, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE media_assets SET isDeleted = 1, deletedAt = :deletedAt WHERE id = :id")
    suspend fun softDeleteMediaAsset(id: String, deletedAt: Long)

    @Query("UPDATE media_assets SET isDeleted = 0, deletedAt = NULL, updatedAt = :updatedAt WHERE id = :id")
    suspend fun restoreMediaAsset(id: String, updatedAt: Long = System.currentTimeMillis())

    @Delete
    suspend fun deleteMediaAsset(asset: MediaAssetEntity)

    @Query("DELETE FROM media_assets WHERE id = :id")
    suspend fun deleteMediaAssetById(id: String)

    // Project Scripts
    @Query("SELECT * FROM project_scripts WHERE projectId = :projectId ORDER BY updatedAt DESC")
    fun getScriptsForProject(projectId: String): Flow<List<ProjectScriptEntity>>

    @Query("SELECT * FROM project_scripts WHERE projectId = :projectId ORDER BY updatedAt DESC")
    suspend fun getScriptsListForProject(projectId: String): List<ProjectScriptEntity>

    @Query("SELECT * FROM project_scripts WHERE id = :id LIMIT 1")
    suspend fun getProjectScriptById(id: String): ProjectScriptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProjectScript(script: ProjectScriptEntity)

    @Update
    suspend fun updateProjectScript(script: ProjectScriptEntity)

    @Delete
    suspend fun deleteProjectScript(script: ProjectScriptEntity)

    @Query("DELETE FROM project_scripts WHERE id = :id")
    suspend fun deleteProjectScriptById(id: String)

    // Project Exports
    @Query("SELECT * FROM project_exports WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun getExportsForProject(projectId: String): Flow<List<ProjectExportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExport(export: ProjectExportEntity)

    // Project Timelines
    @Query("SELECT * FROM project_timelines WHERE id = :id LIMIT 1")
    suspend fun getTimelineById(id: String): ProjectTimelineEntity?

    @Query("SELECT * FROM project_timelines WHERE projectId = :projectId AND id NOT LIKE 'AUDIO_TL_%' ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestVideoTimelineForProject(projectId: String): ProjectTimelineEntity?

    @Query("SELECT * FROM project_timelines WHERE projectId = :projectId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getTimelineForProject(projectId: String): ProjectTimelineEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimeline(timeline: ProjectTimelineEntity)
}
