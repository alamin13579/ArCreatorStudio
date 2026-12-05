package com.alaminitbd.onecreatorsoft.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "custom_mastering_presets")
data class MasteringPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val settingsJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "export_history",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["sourceAssetId"]),
        Index(value = ["masterAssetId"]),
        Index(value = ["status"]),
        Index(value = ["isDeleted"]),
        Index(value = ["createdAt"])
    ]
)
data class ExportHistoryEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val sourceAssetId: String?,
    val originalAssetId: String?,
    val processedAssetId: String?,
    val masterAssetId: String?,
    val versionType: String, // "ORIGINAL", "PROCESSED", "MASTER"
    val fileName: String,
    val exportFormat: String, // "WAV_16", "WAV_24", "AAC_M4A"
    val mimeType: String,
    val sampleRate: Int,
    val channelCount: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val durationMs: Long,
    val fileSize: Long,
    val destinationType: String, // "PROJECT", "SAF_URI", "MEDIA_STORE"
    val fileUri: String,
    val status: String, // "COMPLETED", "FAILED", "CANCELLED"
    val masteringConfigJson: String,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "recycle_bin_items",
    indices = [
        Index(value = ["projectId"]),
        Index(value = ["assetId"]),
        Index(value = ["exportHistoryId"]),
        Index(value = ["deletedAt"]),
        Index(value = ["expiresAt"])
    ]
)
data class RecycleBinEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val projectName: String,
    val itemType: String, // "MEDIA_ASSET", "EXPORT_RECORD"
    val assetId: String? = null,
    val exportHistoryId: String? = null,
    val originalAssetId: String? = null,
    val versionType: String = "ORIGINAL", // "ORIGINAL", "PROCESSED", "MASTER"
    val displayName: String,
    val fileUri: String,
    val mimeType: String,
    val fileSize: Long = 0L,
    val durationMs: Long = 0L,
    val deletedAt: Long,
    val expiresAt: Long,
    val isProtectedOriginal: Boolean = false,
    val metadataJson: String = "{}"
)

@Dao
interface MasteringDao {
    // Custom Mastering Presets
    @Query("SELECT * FROM custom_mastering_presets ORDER BY createdAt DESC")
    fun observeCustomMasteringPresets(): Flow<List<MasteringPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomMasteringPreset(preset: MasteringPresetEntity)

    @Query("DELETE FROM custom_mastering_presets WHERE id = :id")
    suspend fun deleteCustomMasteringPreset(id: String)

    // Export History
    @Query("SELECT * FROM export_history WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeAllExportHistory(): Flow<List<ExportHistoryEntity>>

    @Query("SELECT * FROM export_history WHERE projectId = :projectId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observeProjectExportHistory(projectId: String): Flow<List<ExportHistoryEntity>>

    @Query("SELECT * FROM export_history WHERE id = :id LIMIT 1")
    suspend fun getExportHistoryById(id: String): ExportHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExportHistory(entry: ExportHistoryEntity)

    @Query("UPDATE export_history SET isDeleted = 1, deletedAt = :deletedAt WHERE id = :id")
    suspend fun softDeleteExportHistory(id: String, deletedAt: Long)

    @Query("UPDATE export_history SET isDeleted = 0, deletedAt = NULL WHERE id = :id")
    suspend fun restoreExportHistory(id: String)

    @Query("DELETE FROM export_history WHERE id = :id")
    suspend fun permanentlyDeleteExportHistory(id: String)

    // Recycle Bin
    @Query("SELECT * FROM recycle_bin_items ORDER BY deletedAt DESC")
    fun observeRecycleBinItems(): Flow<List<RecycleBinEntity>>

    @Query("SELECT * FROM recycle_bin_items WHERE id = :id LIMIT 1")
    suspend fun getRecycleBinItemById(id: String): RecycleBinEntity?

    @Query("SELECT * FROM recycle_bin_items WHERE assetId = :assetId LIMIT 1")
    suspend fun getRecycleBinItemByAssetId(assetId: String): RecycleBinEntity?

    @Query("SELECT * FROM recycle_bin_items WHERE exportHistoryId = :exportId LIMIT 1")
    suspend fun getRecycleBinItemByExportId(exportId: String): RecycleBinEntity?

    @Query("SELECT * FROM recycle_bin_items WHERE expiresAt <= :cutoffTimestamp")
    suspend fun getExpiredRecycleBinItems(cutoffTimestamp: Long): List<RecycleBinEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecycleBinItem(item: RecycleBinEntity)

    @Query("DELETE FROM recycle_bin_items WHERE id = :id")
    suspend fun deleteRecycleBinItemById(id: String)

    // Safe Deletion Relationship & Dependency Queries
    @Query("SELECT COUNT(*) FROM media_assets WHERE isDeleted = 0 AND id != :targetAssetId AND (metadata LIKE '%' || :targetAssetId || '%' OR localUri = :fileUri)")
    suspend fun countActiveAssetsDependingOn(targetAssetId: String, fileUri: String): Int

    @Query("SELECT COUNT(*) FROM audio_processing_records WHERE sourceAssetId = :assetId AND processedAssetId IN (SELECT id FROM media_assets WHERE isDeleted = 0)")
    suspend fun countActiveDspRecordsDependingOnOriginal(assetId: String): Int

    @Query("SELECT COUNT(*) FROM export_history WHERE isDeleted = 0 AND (sourceAssetId = :assetId OR originalAssetId = :assetId OR fileUri = :fileUri)")
    suspend fun countActiveExportsDependingOnAsset(assetId: String, fileUri: String): Int

    @Query("SELECT COUNT(*) FROM media_assets WHERE isDeleted = 0 AND localUri = :fileUri AND id != :ignoreAssetId")
    suspend fun countOtherActiveAssetsWithUri(fileUri: String, ignoreAssetId: String): Int

    @Query("SELECT COUNT(*) FROM export_history WHERE isDeleted = 0 AND fileUri = :fileUri AND id != :ignoreExportId")
    suspend fun countOtherActiveExportsWithUri(fileUri: String, ignoreExportId: String): Int
}
