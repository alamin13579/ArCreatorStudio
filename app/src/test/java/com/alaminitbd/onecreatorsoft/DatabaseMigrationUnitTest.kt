package com.alaminitbd.onecreatorsoft

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.data.MIGRATION_1_2
import com.alaminitbd.onecreatorsoft.data.MIGRATION_1_3
import com.alaminitbd.onecreatorsoft.data.MIGRATION_1_4
import com.alaminitbd.onecreatorsoft.data.MIGRATION_1_5
import com.alaminitbd.onecreatorsoft.data.MIGRATION_2_3
import com.alaminitbd.onecreatorsoft.data.MIGRATION_3_4
import com.alaminitbd.onecreatorsoft.data.MIGRATION_4_5
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseMigrationUnitTest {

    private fun createV1Database(context: Context, dbFile: File): SupportSQLiteDatabase {
        if (dbFile.exists()) dbFile.delete()
        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.name)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("""
                        CREATE TABLE IF NOT EXISTS `scripts` (
                            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                            `title` TEXT NOT NULL,
                            `content` TEXT NOT NULL,
                            `folder` TEXT NOT NULL,
                            `platform` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL,
                            `updatedAt` INTEGER NOT NULL
                        )
                    """.trimIndent())
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        return helper.writableDatabase
    }

    @Test
    fun testV1ToV2ToV3MigrationPreservesAllUserData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "test_migration_${UUID.randomUUID()}.db")

        // 1. Initialize V1 Database and seed real user records
        val db = createV1Database(context, dbFile)
        db.execSQL("""
            INSERT INTO `scripts` (`id`, `title`, `content`, `folder`, `platform`, `createdAt`, `updatedAt`)
            VALUES (1, 'V1 Original Script', 'Critical User Video Script Content In Bengali: বাংলা স্ক্রিপ্ট', 'General', 'YouTube', 1000, 1000)
        """.trimIndent())

        // Verify V1 record
        val cursorV1 = db.query("SELECT title, content FROM scripts WHERE id = 1")
        assertTrue(cursorV1.moveToFirst())
        assertEquals("V1 Original Script", cursorV1.getString(0))
        assertEquals("Critical User Video Script Content In Bengali: বাংলা স্ক্রিপ্ট", cursorV1.getString(1))
        cursorV1.close()

        // 2. Apply MIGRATION_1_2
        MIGRATION_1_2.migrate(db)

        // Verify new V2 tables exist
        val tablesV2Cursor = db.query("SELECT name FROM sqlite_master WHERE type='table'")
        val tablesV2 = mutableListOf<String>()
        while (tablesV2Cursor.moveToNext()) {
            tablesV2.add(tablesV2Cursor.getString(0))
        }
        tablesV2Cursor.close()

        assertTrue(tablesV2.contains("projects"))
        assertTrue(tablesV2.contains("project_folders"))
        assertTrue(tablesV2.contains("media_assets"))
        assertTrue(tablesV2.contains("project_scripts"))
        assertTrue(tablesV2.contains("project_exports"))
        assertTrue(tablesV2.contains("project_timelines"))

        // Insert V2 project and media asset records
        val projectId = "proj_test_01"
        db.execSQL("""
            INSERT INTO `projects` (`id`, `name`, `description`, `projectType`, `createdAt`, `updatedAt`, `lastOpenedAt`, `status`, `isFavorite`, `language`, `metadata`)
            VALUES ('$projectId', 'My Creator Project', 'Desc', 'video', 2000, 2000, 2000, 'ACTIVE', 1, 'bn', '{}')
        """.trimIndent())

        val assetId = "asset_test_01"
        db.execSQL("""
            INSERT INTO `media_assets` (`id`, `projectId`, `displayName`, `originalFileName`, `mediaType`, `mimeType`, `localUri`, `fileSize`, `duration`, `width`, `height`, `createdAt`, `updatedAt`, `isFavorite`, `isMissing`, `metadata`)
            VALUES ('$assetId', '$projectId', 'rec.mp4', 'rec.mp4', 'VIDEO', 'video/mp4', 'file:///rec.mp4', 1048576, 30000, 1920, 1080, 2100, 2100, 0, 0, '{}')
        """.trimIndent())

        // Confirm V1 data survived MIGRATION_1_2
        val cursorV1AfterV2 = db.query("SELECT title, content FROM scripts WHERE id = 1")
        assertTrue(cursorV1AfterV2.moveToFirst())
        assertEquals("V1 Original Script", cursorV1AfterV2.getString(0))
        cursorV1AfterV2.close()

        // 3. Apply MIGRATION_2_3
        MIGRATION_2_3.migrate(db)

        // Verify script_library_entries table and indices exist
        val tablesV3Cursor = db.query("SELECT name FROM sqlite_master WHERE type='table'")
        val tablesV3 = mutableListOf<String>()
        while (tablesV3Cursor.moveToNext()) {
            tablesV3.add(tablesV3Cursor.getString(0))
        }
        tablesV3Cursor.close()
        assertTrue(tablesV3.contains("script_library_entries"))

        val indexCursor = db.query("SELECT name FROM sqlite_master WHERE type='index' AND tbl_name='script_library_entries'")
        val indices = mutableListOf<String>()
        while (indexCursor.moveToNext()) {
            indices.add(indexCursor.getString(0))
        }
        indexCursor.close()
        assertTrue(indices.contains("index_script_library_entries_category"))
        assertTrue(indices.contains("index_script_library_entries_isFavorite"))

        // Insert V3 entry
        db.execSQL("""
            INSERT INTO `script_library_entries` (`id`, `title`, `content`, `category`, `language`, `createdAt`, `updatedAt`, `isFavorite`, `tags`, `lastReadPosition`)
            VALUES ('v3_entry_01', 'Gojol Lyrics', 'Lyrics line 1', 'Gojol', 'bn', 3000, 3000, 1, 'gojol', 0.5)
        """.trimIndent())

        // Final verification: ALL V1, V2, and V3 records intact!
        val v1Check = db.query("SELECT title FROM scripts WHERE id = 1")
        assertTrue(v1Check.moveToFirst())
        assertEquals("V1 Original Script", v1Check.getString(0))
        v1Check.close()

        val v2ProjectCheck = db.query("SELECT name, isFavorite FROM projects WHERE id = '$projectId'")
        assertTrue(v2ProjectCheck.moveToFirst())
        assertEquals("My Creator Project", v2ProjectCheck.getString(0))
        assertEquals(1, v2ProjectCheck.getInt(1))
        v2ProjectCheck.close()

        val v2AssetCheck = db.query("SELECT displayName, mediaType FROM media_assets WHERE id = '$assetId'")
        assertTrue(v2AssetCheck.moveToFirst())
        assertEquals("rec.mp4", v2AssetCheck.getString(0))
        assertEquals("VIDEO", v2AssetCheck.getString(1))
        v2AssetCheck.close()

        val v3Check = db.query("SELECT title, category, lastReadPosition FROM script_library_entries WHERE id = 'v3_entry_01'")
        assertTrue(v3Check.moveToFirst())
        assertEquals("Gojol Lyrics", v3Check.getString(0))
        assertEquals("Gojol", v3Check.getString(1))
        assertEquals(0.5f, v3Check.getFloat(2), 0.001f)
        v3Check.close()

        // 4. Apply MIGRATION_3_4
        MIGRATION_3_4.migrate(db)

        val tablesV4Cursor = db.query("SELECT name FROM sqlite_master WHERE type='table'")
        val tablesV4 = mutableListOf<String>()
        while (tablesV4Cursor.moveToNext()) {
            tablesV4.add(tablesV4Cursor.getString(0))
        }
        tablesV4Cursor.close()
        assertTrue(tablesV4.contains("audio_processing_records"))
        assertTrue(tablesV4.contains("custom_dsp_presets"))

        val v4IndexCursor = db.query("SELECT name FROM sqlite_master WHERE type='index' AND tbl_name='audio_processing_records'")
        val v4Indices = mutableListOf<String>()
        while (v4IndexCursor.moveToNext()) {
            v4Indices.add(v4IndexCursor.getString(0))
        }
        v4IndexCursor.close()
        assertTrue(v4Indices.contains("index_audio_processing_records_projectId"))
        assertTrue(v4Indices.contains("index_audio_processing_records_sourceAssetId"))
        assertTrue(v4Indices.contains("index_audio_processing_records_processedAssetId"))

        // Insert V4 DSP records linked to V2 project & asset
        db.execSQL("""
            INSERT INTO `audio_processing_records` (`id`, `projectId`, `sourceAssetId`, `processedAssetId`, `sourceFileUri`, `processedFileUri`, `presetId`, `dspSettingsJson`, `metricsJson`, `createdAt`)
            VALUES ('dsp_rec_01', '$projectId', '$assetId', 'proc_asset_01', 'file:///rec.wav', 'file:///proc.wav', 'clean_speech', '{}', '{}', 4000)
        """.trimIndent())
        db.execSQL("""
            INSERT INTO `custom_dsp_presets` (`id`, `name`, `settingsJson`, `createdAt`)
            VALUES ('custom_01', 'Studio Vocal', '{}', 4000)
        """.trimIndent())

        // Re-verify ALL V1, V2, V3, V4 records survive!
        val v1Check2 = db.query("SELECT title FROM scripts WHERE id = 1")
        assertTrue(v1Check2.moveToFirst())
        assertEquals("V1 Original Script", v1Check2.getString(0))
        v1Check2.close()

        val v4Check = db.query("SELECT presetId FROM audio_processing_records WHERE id = 'dsp_rec_01'")
        assertTrue(v4Check.moveToFirst())
        assertEquals("clean_speech", v4Check.getString(0))
        v4Check.close()

        // 5. Apply MIGRATION_4_5
        MIGRATION_4_5.migrate(db)

        val tablesV5Cursor = db.query("SELECT name FROM sqlite_master WHERE type='table'")
        val tablesV5 = mutableListOf<String>()
        while (tablesV5Cursor.moveToNext()) {
            tablesV5.add(tablesV5Cursor.getString(0))
        }
        tablesV5Cursor.close()
        assertTrue(tablesV5.contains("custom_mastering_presets"))
        assertTrue(tablesV5.contains("export_history"))
        assertTrue(tablesV5.contains("recycle_bin_items"))

        // Insert V5 export_history and verify V1..V5 records all intact alongside soft-delete column defaults
        val assetSoftCheck = db.query("SELECT isDeleted, deletedAt FROM media_assets WHERE id = '$assetId'")
        assertTrue(assetSoftCheck.moveToFirst())
        assertEquals(0, assetSoftCheck.getInt(0))
        assertTrue(assetSoftCheck.isNull(1))
        assetSoftCheck.close()

        db.execSQL("""
            INSERT INTO `export_history` (`id`, `projectId`, `projectName`, `sourceAssetId`, `versionType`, `fileName`, `exportFormat`, `mimeType`, `sampleRate`, `channelCount`, `bitDepth`, `bitrateKbps`, `durationMs`, `fileSize`, `destinationType`, `fileUri`, `status`, `masteringConfigJson`, `isDeleted`, `createdAt`)
            VALUES ('exp_01', '$projectId', 'My Creator Project', '$assetId', 'MASTER', 'master.wav', 'WAV_16', 'audio/wav', 48000, 1, 16, 0, 5000, 480044, 'PROJECT', 'file:///master.wav', 'COMPLETED', '{}', 0, 5000)
        """.trimIndent())

        val v5Check = db.query("SELECT fileName, versionType FROM export_history WHERE id = 'exp_01'")
        assertTrue(v5Check.moveToFirst())
        assertEquals("master.wav", v5Check.getString(0))
        assertEquals("MASTER", v5Check.getString(1))
        v5Check.close()

        db.close()
        dbFile.delete()
    }

    @Test
    fun testDirectV1ToV3MigrationPreservesData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "test_direct_migration_${UUID.randomUUID()}.db")

        val db = createV1Database(context, dbFile)
        db.execSQL("""
            INSERT INTO `scripts` (`id`, `title`, `content`, `folder`, `platform`, `createdAt`, `updatedAt`)
            VALUES (42, 'Direct Migration Script', 'Data to preserve across V1->V3', 'General', 'YouTube', 1500, 1500)
        """.trimIndent())

        // Execute direct MIGRATION_1_3
        MIGRATION_1_3.migrate(db)

        val cursor = db.query("SELECT title FROM scripts WHERE id = 42")
        assertTrue(cursor.moveToFirst())
        assertEquals("Direct Migration Script", cursor.getString(0))
        cursor.close()

        // Verify both V2 and V3 tables exist
        val tableCursor = db.query("SELECT name FROM sqlite_master WHERE type='table'")
        val tables = mutableListOf<String>()
        while (tableCursor.moveToNext()) {
            tables.add(tableCursor.getString(0))
        }
        tableCursor.close()

        assertTrue(tables.contains("scripts"))
        assertTrue(tables.contains("projects"))
        assertTrue(tables.contains("script_library_entries"))

        db.close()
        dbFile.delete()
    }

    @Test
    fun testDirectV1ToV4MigrationPreservesData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "test_direct_v4_migration_${UUID.randomUUID()}.db")

        val db = createV1Database(context, dbFile)
        db.execSQL("""
            INSERT INTO `scripts` (`id`, `title`, `content`, `folder`, `platform`, `createdAt`, `updatedAt`)
            VALUES (99, 'Direct V1->V4 Script', 'Preserved content', 'Audio', 'TikTok', 1500, 1500)
        """.trimIndent())

        MIGRATION_1_4.migrate(db)

        val cursor = db.query("SELECT title FROM scripts WHERE id = 99")
        assertTrue(cursor.moveToFirst())
        assertEquals("Direct V1->V4 Script", cursor.getString(0))
        cursor.close()

        val tableCursor = db.query("SELECT name FROM sqlite_master WHERE type='table'")
        val tables = mutableListOf<String>()
        while (tableCursor.moveToNext()) {
            tables.add(tableCursor.getString(0))
        }
        tableCursor.close()

        assertTrue(tables.contains("scripts"))
        assertTrue(tables.contains("projects"))
        assertTrue(tables.contains("script_library_entries"))
        assertTrue(tables.contains("audio_processing_records"))
        assertTrue(tables.contains("custom_dsp_presets"))

        db.close()
        dbFile.delete()
    }

    @Test
    fun testDirectV1ToV5MigrationPreservesData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "test_direct_v5_migration_${UUID.randomUUID()}.db")

        val db = createV1Database(context, dbFile)
        db.execSQL("""
            INSERT INTO `scripts` (`id`, `title`, `content`, `folder`, `platform`, `createdAt`, `updatedAt`)
            VALUES (105, 'Direct V1->V5 Script', 'Preserved V1 content across V5 upgrade', 'Audio', 'YouTube', 1500, 1500)
        """.trimIndent())

        MIGRATION_1_5.migrate(db)

        val cursor = db.query("SELECT title FROM scripts WHERE id = 105")
        assertTrue(cursor.moveToFirst())
        assertEquals("Direct V1->V5 Script", cursor.getString(0))
        cursor.close()

        val tableCursor = db.query("SELECT name FROM sqlite_master WHERE type='table'")
        val tables = mutableListOf<String>()
        while (tableCursor.moveToNext()) {
            tables.add(tableCursor.getString(0))
        }
        tableCursor.close()

        assertTrue(tables.contains("scripts"))
        assertTrue(tables.contains("projects"))
        assertTrue(tables.contains("script_library_entries"))
        assertTrue(tables.contains("audio_processing_records"))
        assertTrue(tables.contains("custom_dsp_presets"))
        assertTrue(tables.contains("custom_mastering_presets"))
        assertTrue(tables.contains("export_history"))
        assertTrue(tables.contains("recycle_bin_items"))

        db.close()
        dbFile.delete()
    }
}
