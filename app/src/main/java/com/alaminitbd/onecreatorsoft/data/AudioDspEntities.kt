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

@Entity(
    tableName = "audio_processing_records",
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
        Index(value = ["processedAssetId"])
    ]
)
data class AudioProcessingRecordEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val sourceAssetId: String,
    val processedAssetId: String,
    val sourceFileUri: String,
    val processedFileUri: String,
    val presetId: String,
    val dspSettingsJson: String,
    val metricsJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_dsp_presets")
data class CustomDspPresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val settingsJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface AudioDspDao {
    @Query("SELECT * FROM audio_processing_records WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun getHistoryForProject(projectId: String): Flow<List<AudioProcessingRecordEntity>>

    @Query("SELECT * FROM audio_processing_records WHERE processedAssetId = :assetId LIMIT 1")
    suspend fun getRecordByProcessedAssetId(assetId: String): AudioProcessingRecordEntity?

    @Query("SELECT * FROM audio_processing_records WHERE sourceAssetId = :sourceAssetId ORDER BY createdAt DESC")
    suspend fun getRecordsForSourceAsset(sourceAssetId: String): List<AudioProcessingRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProcessingRecord(record: AudioProcessingRecordEntity)

    @Query("DELETE FROM audio_processing_records WHERE id = :id")
    suspend fun deleteProcessingRecordById(id: String)

    @Query("SELECT * FROM custom_dsp_presets ORDER BY createdAt DESC")
    fun getAllCustomPresets(): Flow<List<CustomDspPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomPreset(preset: CustomDspPresetEntity)

    @Query("DELETE FROM custom_dsp_presets WHERE id = :id")
    suspend fun deleteCustomPresetById(id: String)
}
