package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.alaminitbd.onecreatorsoft.data.RecycleBinEntity
import com.alaminitbd.onecreatorsoft.ui.toolbox.StorageCategoryType
import com.alaminitbd.onecreatorsoft.ui.toolbox.StorageInspectorEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase053StorageInspectorUnitTest {

    @Test
    fun inspectDirectoriesCategorizesWithoutDoubleCountingAndProtectsActiveProjects(): Unit = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val sandbox = File(context.cacheDir.parentFile, "phase053_storage_sandbox").apply {
            deleteRecursively()
            mkdirs()
        }
        val filesDir = File(sandbox, "files").apply { mkdirs() }
        val cacheDir = File(sandbox, "cache").apply { mkdirs() }
        val extCacheDir = File(sandbox, "ext_cache").apply { mkdirs() }

        // 1. Create active project directories
        val projDir = File(filesDir, "projects/p1")
        File(projDir, ProjectStorageManager.FOLDER_SCRIPTS).apply { mkdirs() }
            .let { File(it, "script.txt").writeBytes(ByteArray(500)) }
        File(projDir, ProjectStorageManager.FOLDER_RECORDED_MEDIA).apply { mkdirs() }
            .let { File(it, "take1.mp4").writeBytes(ByteArray(2000)) }
        File(projDir, ProjectStorageManager.FOLDER_EXPORTS).apply { mkdirs() }
            .let { File(it, "final_cut.mp4").writeBytes(ByteArray(3000)) }
        File(projDir, ProjectStorageManager.FOLDER_AUDIO).apply { mkdirs() }
            .let { File(it, "master.wav").writeBytes(ByteArray(1500)) }
        File(projDir, ProjectStorageManager.FOLDER_IMAGES).apply { mkdirs() }
            .let { File(it, "cover.png").writeBytes(ByteArray(800)) }

        // 2. One file inside projects/p1/audio that is tracked in Recycle Bin (should move to RECYCLE_BIN bucket, not double counted!)
        val binnedAudio = File(projDir, "${ProjectStorageManager.FOLDER_AUDIO}/old_take.wav").apply {
            writeBytes(ByteArray(1200))
        }
        val recycleEntity = RecycleBinEntity(
            id = "rb_1",
            projectId = "p1",
            projectName = "Demo Video",
            itemType = "MEDIA_ASSET",
            displayName = "old_take.wav",
            fileUri = Uri.fromFile(binnedAudio).toString(),
            mimeType = "audio/wav",
            fileSize = 1200L,
            deletedAt = 1000L,
            expiresAt = 999999999L
        )

        // 3. Toolbox export + cache files
        val toolboxImg = File(filesDir, "toolbox_exports/images/compressed.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(700))
        }
        File(cacheDir, "temp_preview.tmp").writeBytes(ByteArray(400))
        File(extCacheDir, "ext_temp.tmp").writeBytes(ByteArray(300))

        val projectEntity = ProjectEntity(id = "p1", name = "Demo Video", projectType = "video")

        val snapshot = StorageInspectorEngine.inspectDirectories(
            filesDir = filesDir,
            cacheDir = cacheDir,
            externalCacheDir = extCacheDir,
            projects = listOf(projectEntity),
            recentExports = emptyList(),
            recycleBinItems = listOf(recycleEntity)
        )

        val byType = snapshot.categories.associateBy { it.type }
        assertEquals(500L, byType[StorageCategoryType.PROJECTS]?.totalBytes)
        assertEquals(2000L, byType[StorageCategoryType.RECORDINGS]?.totalBytes)
        assertEquals(3000L, byType[StorageCategoryType.VIDEO_EXPORTS]?.totalBytes)
        assertEquals(1500L, byType[StorageCategoryType.AUDIO_EXPORTS]?.totalBytes)
        assertEquals(1500L, byType[StorageCategoryType.IMAGES_GRAPHICS]?.totalBytes) // 800 + 700
        assertEquals(700L, byType[StorageCategoryType.TEMPORARY_CACHE]?.totalBytes) // 400 + 300
        assertEquals(1200L, byType[StorageCategoryType.RECYCLE_BIN]?.totalBytes)

        assertEquals(10400L, snapshot.totalManagedBytes)
        assertEquals(1, snapshot.projectUsages.size)
        assertEquals("Demo Video", snapshot.projectUsages.first().projectName)
        assertEquals(6, snapshot.projectUsages.first().fileCount)

        // Safety checks: active project files cannot be deleted via deleteStandaloneToolboxFile
        val activeRec = File(projDir, "${ProjectStorageManager.FOLDER_RECORDED_MEDIA}/take1.mp4")
        assertFalse(StorageInspectorEngine.deleteStandaloneToolboxFile(activeRec, filesDir))
        assertTrue(activeRec.exists())

        // Toolbox export file CAN be deleted cleanly
        assertTrue(StorageInspectorEngine.deleteStandaloneToolboxFile(toolboxImg, filesDir))
        assertFalse(toolboxImg.exists())

        // Missing directory StatFs returns null instead of 0
        assertNull(StorageInspectorEngine.measureAvailableDeviceBytes(File(sandbox, "does_not_exist")))

        sandbox.deleteRecursively()
    }
}
