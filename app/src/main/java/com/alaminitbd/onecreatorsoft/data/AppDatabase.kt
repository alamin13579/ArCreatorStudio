package com.alaminitbd.onecreatorsoft.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ScriptDao {
    @Query("SELECT * FROM scripts ORDER BY updatedAt DESC")
    fun getAllScripts(): Flow<List<ScriptEntity>>

    @Query("SELECT * FROM scripts WHERE title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    fun searchScripts(query: String): Flow<List<ScriptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScript(script: ScriptEntity): Long

    @Update
    suspend fun updateScript(script: ScriptEntity)

    @Delete
    suspend fun deleteScript(script: ScriptEntity)
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // 1. Create projects table
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `projects` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `projectType` TEXT NOT NULL,
                `coverImageUri` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `lastOpenedAt` INTEGER NOT NULL,
                `status` TEXT NOT NULL,
                `isFavorite` INTEGER NOT NULL,
                `language` TEXT NOT NULL,
                `metadata` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_status` ON `projects` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_updatedAt` ON `projects` (`updatedAt`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_projects_isFavorite` ON `projects` (`isFavorite`)")

        // 2. Create project_folders table
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `project_folders` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `folderName` TEXT NOT NULL,
                `folderType` TEXT NOT NULL,
                `parentFolderId` TEXT,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_folders_projectId` ON `project_folders` (`projectId`)")

        // 3. Create media_assets table
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `media_assets` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `folderId` TEXT,
                `displayName` TEXT NOT NULL,
                `originalFileName` TEXT NOT NULL,
                `mediaType` TEXT NOT NULL,
                `mimeType` TEXT NOT NULL,
                `localUri` TEXT NOT NULL,
                `thumbnailUri` TEXT,
                `fileSize` INTEGER NOT NULL,
                `duration` INTEGER NOT NULL,
                `width` INTEGER NOT NULL,
                `height` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `isFavorite` INTEGER NOT NULL,
                `isMissing` INTEGER NOT NULL,
                `metadata` TEXT NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_assets_projectId` ON `media_assets` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_assets_mediaType` ON `media_assets` (`mediaType`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_assets_isFavorite` ON `media_assets` (`isFavorite`)")

        // 4. Create project_scripts table
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `project_scripts` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `language` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_scripts_projectId` ON `project_scripts` (`projectId`)")

        // 5. Create project_exports table
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `project_exports` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `fileUri` TEXT NOT NULL,
                `fileName` TEXT NOT NULL,
                `exportType` TEXT NOT NULL,
                `resolution` TEXT NOT NULL,
                `duration` INTEGER NOT NULL,
                `fileSize` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `status` TEXT NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_exports_projectId` ON `project_exports` (`projectId`)")

        // 6. Create project_timelines table
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `project_timelines` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `timelineData` TEXT NOT NULL,
                `version` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_timelines_projectId` ON `project_timelines` (`projectId`)")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `script_library_entries` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `content` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `language` TEXT NOT NULL,
                `author` TEXT,
                `description` TEXT,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                `isFavorite` INTEGER NOT NULL,
                `tags` TEXT NOT NULL,
                `chapterInfo` TEXT,
                `lrcTimestamps` TEXT,
                `lastReadPosition` REAL NOT NULL,
                PRIMARY KEY(`id`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_script_library_entries_category` ON `script_library_entries` (`category`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_script_library_entries_isFavorite` ON `script_library_entries` (`isFavorite`)")
    }
}

val MIGRATION_1_3 = object : Migration(1, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_1_2.migrate(db)
        MIGRATION_2_3.migrate(db)
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `audio_processing_records` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `sourceAssetId` TEXT NOT NULL,
                `processedAssetId` TEXT NOT NULL,
                `sourceFileUri` TEXT NOT NULL,
                `processedFileUri` TEXT NOT NULL,
                `presetId` TEXT NOT NULL,
                `dspSettingsJson` TEXT NOT NULL,
                `metricsJson` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_processing_records_projectId` ON `audio_processing_records` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_processing_records_sourceAssetId` ON `audio_processing_records` (`sourceAssetId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_processing_records_processedAssetId` ON `audio_processing_records` (`processedAssetId`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `custom_dsp_presets` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `settingsJson` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
        """.trimIndent())
    }
}

val MIGRATION_1_4 = object : Migration(1, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_1_2.migrate(db)
        MIGRATION_2_3.migrate(db)
        MIGRATION_3_4.migrate(db)
    }
}

val MIGRATION_2_4 = object : Migration(2, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_2_3.migrate(db)
        MIGRATION_3_4.migrate(db)
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Add soft-delete columns on existing media_assets table safely
        db.execSQL("ALTER TABLE `media_assets` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `media_assets` ADD COLUMN `deletedAt` INTEGER")

        // Custom mastering presets table
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `custom_mastering_presets` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `settingsJson` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
        """.trimIndent())

        // Export history table
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `export_history` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `projectName` TEXT NOT NULL,
                `sourceAssetId` TEXT,
                `originalAssetId` TEXT,
                `processedAssetId` TEXT,
                `masterAssetId` TEXT,
                `versionType` TEXT NOT NULL,
                `fileName` TEXT NOT NULL,
                `exportFormat` TEXT NOT NULL,
                `mimeType` TEXT NOT NULL,
                `sampleRate` INTEGER NOT NULL,
                `channelCount` INTEGER NOT NULL,
                `bitDepth` INTEGER NOT NULL,
                `bitrateKbps` INTEGER NOT NULL,
                `durationMs` INTEGER NOT NULL,
                `fileSize` INTEGER NOT NULL,
                `destinationType` TEXT NOT NULL,
                `fileUri` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `masteringConfigJson` TEXT NOT NULL,
                `isDeleted` INTEGER NOT NULL,
                `deletedAt` INTEGER,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_export_history_projectId` ON `export_history` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_export_history_sourceAssetId` ON `export_history` (`sourceAssetId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_export_history_masterAssetId` ON `export_history` (`masterAssetId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_export_history_status` ON `export_history` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_export_history_isDeleted` ON `export_history` (`isDeleted`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_export_history_createdAt` ON `export_history` (`createdAt`)")

        // 30-day Recycle Bin table
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `recycle_bin_items` (
                `id` TEXT NOT NULL,
                `projectId` TEXT NOT NULL,
                `projectName` TEXT NOT NULL,
                `itemType` TEXT NOT NULL,
                `assetId` TEXT,
                `exportHistoryId` TEXT,
                `originalAssetId` TEXT,
                `versionType` TEXT NOT NULL,
                `displayName` TEXT NOT NULL,
                `fileUri` TEXT NOT NULL,
                `mimeType` TEXT NOT NULL,
                `fileSize` INTEGER NOT NULL,
                `durationMs` INTEGER NOT NULL,
                `deletedAt` INTEGER NOT NULL,
                `expiresAt` INTEGER NOT NULL,
                `isProtectedOriginal` INTEGER NOT NULL,
                `metadataJson` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recycle_bin_items_projectId` ON `recycle_bin_items` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recycle_bin_items_assetId` ON `recycle_bin_items` (`assetId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recycle_bin_items_exportHistoryId` ON `recycle_bin_items` (`exportHistoryId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recycle_bin_items_deletedAt` ON `recycle_bin_items` (`deletedAt`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_recycle_bin_items_expiresAt` ON `recycle_bin_items` (`expiresAt`)")
    }
}

val MIGRATION_3_5 = object : Migration(3, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_3_4.migrate(db)
        MIGRATION_4_5.migrate(db)
    }
}

val MIGRATION_2_5 = object : Migration(2, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_2_3.migrate(db)
        MIGRATION_3_4.migrate(db)
        MIGRATION_4_5.migrate(db)
    }
}

val MIGRATION_1_5 = object : Migration(1, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_1_2.migrate(db)
        MIGRATION_2_3.migrate(db)
        MIGRATION_3_4.migrate(db)
        MIGRATION_4_5.migrate(db)
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `lyrics_documents` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `artistAuthor` TEXT NOT NULL,
                `language` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `isNasheed` INTEGER NOT NULL,
                `description` TEXT NOT NULL,
                `lyricsContent` TEXT NOT NULL,
                `songKey` TEXT NOT NULL,
                `originalKey` TEXT NOT NULL,
                `capo` INTEGER NOT NULL,
                `status` TEXT NOT NULL,
                `isFavorite` INTEGER NOT NULL,
                `lastOpenedAt` INTEGER NOT NULL,
                `lastScrollPosition` REAL NOT NULL,
                `lastSectionId` TEXT,
                `ownerUid` TEXT,
                `cloudSyncStatus` TEXT NOT NULL,
                `lastSyncedAt` INTEGER,
                `cloudVersion` INTEGER NOT NULL,
                `syncErrorMessage` TEXT,
                `isDeleted` INTEGER NOT NULL,
                `deletedAt` INTEGER,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_documents_category` ON `lyrics_documents` (`category`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_documents_language` ON `lyrics_documents` (`language`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_documents_isFavorite` ON `lyrics_documents` (`isFavorite`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_documents_status` ON `lyrics_documents` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_documents_isDeleted` ON `lyrics_documents` (`isDeleted`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_documents_updatedAt` ON `lyrics_documents` (`updatedAt`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_documents_lastOpenedAt` ON `lyrics_documents` (`lastOpenedAt`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_documents_cloudSyncStatus` ON `lyrics_documents` (`cloudSyncStatus`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_documents_isNasheed` ON `lyrics_documents` (`isNasheed`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `lyrics_sections` (
                `id` TEXT NOT NULL,
                `documentId` TEXT NOT NULL,
                `sectionType` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `translation` TEXT NOT NULL,
                `transliteration` TEXT NOT NULL,
                `vocalNote` TEXT NOT NULL,
                `transitionInstruction` TEXT NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`documentId`) REFERENCES `lyrics_documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_sections_documentId` ON `lyrics_sections` (`documentId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_sections_documentId_sortOrder` ON `lyrics_sections` (`documentId`, `sortOrder`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `lyrics_lines` (
                `id` TEXT NOT NULL,
                `documentId` TEXT NOT NULL,
                `sectionId` TEXT NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `text` TEXT NOT NULL,
                `translation` TEXT NOT NULL,
                `transliteration` TEXT NOT NULL,
                `chordsJson` TEXT NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`sectionId`) REFERENCES `lyrics_sections`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_lines_documentId` ON `lyrics_lines` (`documentId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_lines_sectionId` ON `lyrics_lines` (`sectionId`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `lyrics_vocal_cues` (
                `id` TEXT NOT NULL,
                `documentId` TEXT NOT NULL,
                `sectionId` TEXT,
                `lineId` TEXT,
                `cueType` TEXT NOT NULL,
                `label` TEXT NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`documentId`) REFERENCES `lyrics_documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_vocal_cues_documentId` ON `lyrics_vocal_cues` (`documentId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_vocal_cues_sectionId` ON `lyrics_vocal_cues` (`sectionId`)")

        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `lyrics_practice_notes` (
                `id` TEXT NOT NULL,
                `documentId` TEXT NOT NULL,
                `noteText` TEXT NOT NULL,
                `recordingFileUri` TEXT,
                `recordingDurationMs` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`documentId`) REFERENCES `lyrics_documents`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_practice_notes_documentId` ON `lyrics_practice_notes` (`documentId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_lyrics_practice_notes_createdAt` ON `lyrics_practice_notes` (`createdAt`)")
    }
}

val MIGRATION_4_6 = object : Migration(4, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_4_5.migrate(db)
        MIGRATION_5_6.migrate(db)
    }
}

val MIGRATION_3_6 = object : Migration(3, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_3_4.migrate(db)
        MIGRATION_4_5.migrate(db)
        MIGRATION_5_6.migrate(db)
    }
}

val MIGRATION_2_6 = object : Migration(2, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_2_3.migrate(db)
        MIGRATION_3_4.migrate(db)
        MIGRATION_4_5.migrate(db)
        MIGRATION_5_6.migrate(db)
    }
}

val MIGRATION_1_6 = object : Migration(1, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_1_2.migrate(db)
        MIGRATION_2_3.migrate(db)
        MIGRATION_3_4.migrate(db)
        MIGRATION_4_5.migrate(db)
        MIGRATION_5_6.migrate(db)
    }
}

@Database(
    entities = [
        ScriptEntity::class,
        ProjectEntity::class,
        ProjectFolderEntity::class,
        MediaAssetEntity::class,
        ProjectScriptEntity::class,
        ProjectExportEntity::class,
        ProjectTimelineEntity::class,
        ScriptLibraryEntity::class,
        AudioProcessingRecordEntity::class,
        CustomDspPresetEntity::class,
        MasteringPresetEntity::class,
        ExportHistoryEntity::class,
        RecycleBinEntity::class,
        LyricsDocumentEntity::class,
        LyricsSectionEntity::class,
        LyricsLineEntity::class,
        VocalCueEntity::class,
        LyricsPracticeNoteEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scriptDao(): ScriptDao
    abstract fun projectDao(): ProjectDao
    abstract fun scriptLibraryDao(): ScriptLibraryDao
    abstract fun audioDspDao(): AudioDspDao
    abstract fun masteringDao(): MasteringDao
    abstract fun lyricsDao(): LyricsDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "one_creator_soft_db"
                )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_1_3,
                    MIGRATION_3_4,
                    MIGRATION_2_4,
                    MIGRATION_1_4,
                    MIGRATION_4_5,
                    MIGRATION_3_5,
                    MIGRATION_2_5,
                    MIGRATION_1_5,
                    MIGRATION_5_6,
                    MIGRATION_4_6,
                    MIGRATION_3_6,
                    MIGRATION_2_6,
                    MIGRATION_1_6
                )
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
