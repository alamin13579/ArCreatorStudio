package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.alaminitbd.onecreatorsoft.audio.mastering.*
import com.alaminitbd.onecreatorsoft.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecycleBinAndShareUnitTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var tempFilesDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        // Use context.filesDir/test_recycle because FileProvider XML explicitly exposes files-path="."
        tempFilesDir = File(context.filesDir, "test_recycle_${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        db.close()
        tempFilesDir.deleteRecursively()
    }

    @Test
    fun shareManagerBuildsFileProviderActionSendAndRejectsMissingFiles() {
        val missing = File(tempFilesDir, "does_not_exist.wav")
        val badShare = AudioShareManager.buildShareIntent(
            context = context,
            uriString = Uri.fromFile(missing).toString(),
            mimeType = "audio/wav",
            subjectTitle = "Missing",
            chooserTitle = "Share"
        )
        assertTrue(badShare is ShareIntentResult.Invalid)

        val validWav = File(tempFilesDir, "master_share_ok.wav")
        validWav.writeBytes(ByteArray(128) { 1 })

        val okShare = AudioShareManager.buildShareIntent(
            context = context,
            uriString = Uri.fromFile(validWav).toString(),
            mimeType = "audio/wav",
            subjectTitle = "Master Voice",
            chooserTitle = "Share Audio"
        )
        assertTrue(okShare is ShareIntentResult.Ready)
        val ready = okShare as ShareIntentResult.Ready
        assertEquals(Intent.ACTION_SEND, ready.shareIntent.action)
        assertEquals("audio/wav", ready.shareIntent.type)
        assertTrue((ready.shareIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertEquals("${context.packageName}.fileprovider", ready.grantedUri.authority)
    }

    @Test
    fun softDeleteAndRestoreWorkWithoutDuplicatingOrDeletingFiles() = runBlocking {
        val projectDao = db.projectDao()
        val masteringDao = db.masteringDao()
        val projectRepo = ProjectRepository(context, projectDao, db.scriptDao())
        val project = projectRepo.createProject("Recycle Test Project")

        val masterFile = File(tempFilesDir, "exported_master.wav").apply { writeBytes(ByteArray(256) { 2 }) }
        val masterAsset = MediaAssetEntity(
            id = "master_asset_1",
            projectId = project.id,
            displayName = "Master: exported_master.wav",
            originalFileName = "exported_master.wav",
            mediaType = MediaType.AUDIO,
            mimeType = "audio/wav",
            localUri = Uri.fromFile(masterFile).toString(),
            fileSize = masterFile.length(),
            duration = 2000L,
            metadata = "{\"versionType\":\"MASTER\"}"
        )
        projectDao.insertMediaAsset(masterAsset)

        val exportRow = ExportHistoryEntity(
            id = "exp_row_1",
            projectId = project.id,
            projectName = project.name,
            sourceAssetId = masterAsset.id,
            originalAssetId = null,
            processedAssetId = null,
            masterAssetId = masterAsset.id,
            versionType = AudioVersionLevel.MASTER.code,
            fileName = "exported_master.wav",
            exportFormat = "WAV_16",
            mimeType = "audio/wav",
            sampleRate = 48000,
            channelCount = 1,
            bitDepth = 16,
            bitrateKbps = 0,
            durationMs = 2000L,
            fileSize = masterFile.length(),
            destinationType = "PROJECT",
            fileUri = masterAsset.localUri,
            status = "COMPLETED",
            masteringConfigJson = "{}"
        )
        masteringDao.insertExportHistory(exportRow)

        val recycleRepo = RecycleBinRepository(context, db)
        val now = 1_700_000_000_000L
        val delOutcome = recycleRepo.softDeleteExportHistory(exportRow, nowMs = now)
        assertTrue(delOutcome is DeleteActionOutcome.MovedToRecycleBin)

        assertTrue(masteringDao.observeAllExportHistory().first().isEmpty())
        assertTrue(projectDao.getMediaAssetsByType(project.id, MediaType.AUDIO).first().isEmpty())
        assertTrue(masterFile.exists()) // Soft delete keeps physical file recoverable!

        val binItems = recycleRepo.observeRecycleBinItems().first()
        assertEquals(1, binItems.size)
        assertEquals(30, RecycleBinRepository.remainingDays(binItems.first().expiresAt, now))

        // Restore cleanly without duplicates
        val restoreOutcome = recycleRepo.restoreItem(binItems.first().id)
        assertTrue(restoreOutcome is DeleteActionOutcome.Restored)
        assertEquals(1, masteringDao.observeAllExportHistory().first().size)
        assertEquals(1, projectDao.getMediaAssetsByType(project.id, MediaType.AUDIO).first().size)
        assertTrue(recycleRepo.observeRecycleBinItems().first().isEmpty())
    }

    @Test
    fun protectedOriginalCannotBePrematurelyDeletedBySoftOrPermanentCleanup() = runBlocking {
        val projectDao = db.projectDao()
        val projectRepo = ProjectRepository(context, projectDao, db.scriptDao())
        val project = projectRepo.createProject("Original Protection Test")

        val rawOrigFile = File(tempFilesDir, "raw_original.wav").apply { writeBytes(ByteArray(300) { 3 }) }
        val origAsset = MediaAssetEntity(
            id = "orig_protected",
            projectId = project.id,
            displayName = "Original Voice",
            originalFileName = "raw_original.wav",
            mediaType = MediaType.AUDIO,
            mimeType = "audio/wav",
            localUri = Uri.fromFile(rawOrigFile).toString(),
            fileSize = rawOrigFile.length(),
            duration = 3000L
        )
        val processedFile = File(tempFilesDir, "dsp_copy.wav").apply { writeBytes(ByteArray(300) { 4 }) }
        val procAsset = MediaAssetEntity(
            id = "proc_child",
            projectId = project.id,
            displayName = "DSP [clean]: Original Voice",
            originalFileName = "dsp_copy.wav",
            mediaType = MediaType.AUDIO,
            mimeType = "audio/wav",
            localUri = Uri.fromFile(processedFile).toString(),
            fileSize = processedFile.length(),
            duration = 3000L,
            metadata = "{\"processedFromAssetId\":\"orig_protected\"}"
        )
        projectDao.insertMediaAsset(origAsset)
        projectDao.insertMediaAsset(procAsset)

        val recycleRepo = RecycleBinRepository(context, db)
        val softAttempt = recycleRepo.softDeleteMediaAsset(origAsset)
        assertTrue(softAttempt is DeleteActionOutcome.BlockedProtectedOriginal)
        assertTrue(rawOrigFile.exists())

        // Even if an expired RecycleBinEntity referencing a protected original exists, 30-day purge preserves it!
        val forcedBinItem = RecycleBinEntity(
            id = "forced_expired_orig",
            projectId = project.id,
            projectName = project.name,
            itemType = "MEDIA_ASSET",
            assetId = origAsset.id,
            originalAssetId = origAsset.id,
            versionType = AudioVersionLevel.ORIGINAL.code,
            displayName = origAsset.displayName,
            fileUri = origAsset.localUri,
            mimeType = origAsset.mimeType,
            fileSize = origAsset.fileSize,
            durationMs = origAsset.duration,
            deletedAt = 1_000L,
            expiresAt = 2_000L,
            isProtectedOriginal = true
        )
        db.masteringDao().insertRecycleBinItem(forcedBinItem)

        val summary = recycleRepo.purgeExpiredItems(nowMs = 5_000_000_000L)
        assertEquals(1, summary.inspectedExpiredCount)
        assertEquals(0, summary.purgedCount)
        assertEquals(1, summary.skippedProtectedCount)
        assertTrue(rawOrigFile.exists())
    }

    @Test
    fun thirtyDayExpirationCleanupAndWorkerDeleteOnlyExpiredUnprotectedItems() = runBlocking {
        val projectDao = db.projectDao()
        val projectRepo = ProjectRepository(context, projectDao, db.scriptDao())
        val project = projectRepo.createProject("30-Day Expiry Cleanup")

        val expiredFile = File(tempFilesDir, "old_export.wav").apply { writeBytes(ByteArray(128) { 5 }) }
        val freshFile = File(tempFilesDir, "recent_export.wav").apply { writeBytes(ByteArray(128) { 6 }) }

        val oldExport = ExportHistoryEntity(
            id = "exp_old",
            projectId = project.id,
            projectName = project.name,
            sourceAssetId = null,
            originalAssetId = null,
            processedAssetId = null,
            masterAssetId = null,
            versionType = AudioVersionLevel.MASTER.code,
            fileName = "old_export.wav",
            exportFormat = "WAV_16",
            mimeType = "audio/wav",
            sampleRate = 48000,
            channelCount = 1,
            bitDepth = 16,
            bitrateKbps = 0,
            durationMs = 1000L,
            fileSize = 128L,
            destinationType = "PROJECT",
            fileUri = Uri.fromFile(expiredFile).toString(),
            status = "COMPLETED",
            masteringConfigJson = "{}"
        )
        val freshExport = oldExport.copy(
            id = "exp_fresh",
            fileName = "recent_export.wav",
            fileUri = Uri.fromFile(freshFile).toString()
        )
        db.masteringDao().insertExportHistory(oldExport)
        db.masteringDao().insertExportHistory(freshExport)

        val recycleRepo = RecycleBinRepository(context, db)
        val t0 = 1_700_000_000_000L
        val tDay20 = t0 + 20L * 24L * 60L * 60L * 1000L
        recycleRepo.softDeleteExportHistory(oldExport, nowMs = t0)
        recycleRepo.softDeleteExportHistory(freshExport, nowMs = tDay20)

        // At Day 31 after t0: oldExport (>30d) expires; freshExport (only 11d old) stays!
        val tDay31 = t0 + 31L * 24L * 60L * 60L * 1000L
        val summary1 = recycleRepo.purgeExpiredItems(nowMs = tDay31)
        assertEquals(1, summary1.inspectedExpiredCount)
        assertEquals(1, summary1.purgedCount)
        assertFalse(expiredFile.exists())
        assertTrue(freshFile.exists())
        assertEquals(1, recycleRepo.observeRecycleBinItems().first().size)

        // Idempotent re-run at tDay31 purges 0
        val summary2 = recycleRepo.purgeExpiredItems(nowMs = tDay31)
        assertEquals(0, summary2.inspectedExpiredCount)
        assertEquals(0, summary2.purgedCount)

        // Also test WorkManager RecycleBinCleanupWorker execution directly against singleton DB
        val worker = TestListenableWorkerBuilder<RecycleBinCleanupWorker>(context)
            .setInputData(workDataOf(RecycleBinCleanupWorker.KEY_NOW_TIMESTAMP_MS to tDay31))
            .build()
        val workerResult = worker.doWork()
        assertTrue(workerResult is ListenableWorker.Result.Success)
    }
}
