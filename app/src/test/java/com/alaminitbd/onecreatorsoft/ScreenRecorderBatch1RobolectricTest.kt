package com.alaminitbd.onecreatorsoft

import android.app.Notification
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.audio.mastering.AudioVersionLevel
import com.alaminitbd.onecreatorsoft.audio.mastering.DeleteActionOutcome
import com.alaminitbd.onecreatorsoft.audio.mastering.RecycleBinRepository
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ExportHistoryEntity
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.data.ProjectRepository
import com.alaminitbd.onecreatorsoft.data.dataStore
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.screenrecord.CompletedScreenRecording
import com.alaminitbd.onecreatorsoft.screenrecord.DeviceEncoderCapabilities
import com.alaminitbd.onecreatorsoft.screenrecord.GalleryExportResult
import com.alaminitbd.onecreatorsoft.screenrecord.RecordingTimerTracker
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordAudioMode
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordBitrate
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordCountdown
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordFps
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordOrientation
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordQuality
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordResolution
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordSettings
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordState
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderCapabilityHelper
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderDimensionHelper
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderMediaStoreExporter
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderService
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderStateHolder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScreenRecorderBatch1RobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = File(context.filesDir, "sr_batch1_test_${UUID.randomUUID()}").apply { mkdirs() }
        ScreenRecorderStateHolder.clearCompletedAndReset()
    }

    @After
    fun tearDown() {
        ScreenRecorderStateHolder.clearCompletedAndReset()
        db.close()
        tempDir.deleteRecursively()
    }

    // -------------------------------------------------------------------------
    // Feature A: Pause / Resume state machine & RecordingTimerTracker
    // -------------------------------------------------------------------------

    @Test
    fun `state holder enforces valid countdown, preparing, recording, paused, finalizing transitions`() {
        // Countdown -> Preparing -> Recording -> Paused -> Recording -> Finalizing -> Completed
        assertTrue(ScreenRecorderStateHolder.tryStartCountdown("proj-b1", 5))
        assertEquals(ScreenRecordState.COUNTDOWN, ScreenRecorderStateHolder.state.value)
        assertEquals(5, ScreenRecorderStateHolder.countdownRemainingSec.value)
        assertFalse(ScreenRecorderStateHolder.canStartNewSession())
        assertFalse(ScreenRecorderStateHolder.canPause())
        assertFalse(ScreenRecorderStateHolder.canResume())
        assertFalse(ScreenRecorderStateHolder.markPaused(100L))
        assertFalse(ScreenRecorderStateHolder.markResumed())

        ScreenRecorderStateHolder.updateCountdownSeconds(2)
        assertEquals(2, ScreenRecorderStateHolder.countdownRemainingSec.value)

        assertTrue(ScreenRecorderStateHolder.transitionCountdownToPreparing())
        assertEquals(ScreenRecordState.PREPARING, ScreenRecorderStateHolder.state.value)
        assertFalse(ScreenRecorderStateHolder.cancelCountdown())

        ScreenRecorderStateHolder.markRecording("1080x1920 • 30fps • 10Mbps")
        assertEquals(ScreenRecordState.RECORDING, ScreenRecorderStateHolder.state.value)
        assertTrue(ScreenRecorderStateHolder.canPause())
        assertFalse(ScreenRecorderStateHolder.canResume())
        assertFalse(ScreenRecorderStateHolder.markResumed())

        assertTrue(ScreenRecorderStateHolder.markPaused(4200L))
        assertEquals(ScreenRecordState.PAUSED, ScreenRecorderStateHolder.state.value)
        assertEquals(4200L, ScreenRecorderStateHolder.elapsedMs.value)
        assertFalse(ScreenRecorderStateHolder.canPause())
        assertTrue(ScreenRecorderStateHolder.canResume())
        // Duplicate pause must be rejected
        assertFalse(ScreenRecorderStateHolder.markPaused(5000L))
        assertFalse(ScreenRecorderStateHolder.tryAcquireSession("proj-2"))

        assertTrue(ScreenRecorderStateHolder.markResumed())
        assertEquals(ScreenRecordState.RECORDING, ScreenRecorderStateHolder.state.value)

        // Stop directly from PAUSED must also be allowed
        assertTrue(ScreenRecorderStateHolder.markPaused(8500L))
        assertTrue(ScreenRecorderStateHolder.markFinalizing())
        assertEquals(ScreenRecordState.FINALIZING, ScreenRecorderStateHolder.state.value)
        assertFalse(ScreenRecorderStateHolder.markPaused(9000L))
        assertFalse(ScreenRecorderStateHolder.markFinalizing())

        ScreenRecorderStateHolder.markCompleted(
            CompletedScreenRecording(
                file = File(tempDir, "cap.mp4"),
                projectId = "proj-b1",
                durationMs = 8500L,
                width = 1080,
                height = 1920,
                fileSizeBytes = 2048L,
                hadMicrophoneAudio = true
            )
        )
        assertEquals(ScreenRecordState.COMPLETED, ScreenRecorderStateHolder.state.value)
        assertFalse(ScreenRecorderStateHolder.markPaused(10L))
        assertFalse(ScreenRecorderStateHolder.markResumed())
    }

    @Test
    fun `countdown cancel returns cleanly to IDLE without dangling session`() {
        assertTrue(ScreenRecorderStateHolder.tryStartCountdown("proj-cancel", 3))
        assertEquals(ScreenRecordState.COUNTDOWN, ScreenRecorderStateHolder.state.value)
        assertTrue(ScreenRecorderStateHolder.cancelCountdown())
        assertEquals(ScreenRecordState.IDLE, ScreenRecorderStateHolder.state.value)
        assertNull(ScreenRecorderStateHolder.activeSessionId.value)
        assertTrue(ScreenRecorderStateHolder.canStartNewSession())
    }

    @Test
    fun `recording timer tracker excludes multiple pause intervals deterministically`() {
        var nowMs = 1_000L
        val tracker = RecordingTimerTracker(clockMs = { nowMs })

        assertEquals(0L, tracker.currentElapsedMs())
        assertNull(tracker.pause())
        assertFalse(tracker.resume())

        tracker.start()
        nowMs = 4_500L
        assertEquals(3_500L, tracker.currentElapsedMs())

        // First pause for 10 seconds
        val frozen1 = tracker.pause()
        assertEquals(3_500L, frozen1)
        assertTrue(tracker.isPaused())
        assertNull(tracker.pause()) // duplicate pause ignored

        nowMs = 14_500L
        // While paused, elapsed stays frozen at 3,500 ms
        assertEquals(3_500L, tracker.currentElapsedMs())

        assertTrue(tracker.resume())
        assertFalse(tracker.isPaused())
        nowMs = 16_500L
        // 3,500 ms + 2,000 ms active = 5,500 ms
        assertEquals(5_500L, tracker.currentElapsedMs())

        // Second pause for 5 seconds
        assertEquals(5_500L, tracker.pause())
        nowMs = 21_500L
        assertEquals(5_500L, tracker.currentElapsedMs())
        assertTrue(tracker.resume())
        nowMs = 23_000L
        assertEquals(7_000L, tracker.currentElapsedMs())

        tracker.reset()
        assertEquals(0L, tracker.currentElapsedMs())
    }

    @Test
    fun `service ignores idle pause or resume and stale session notification actions`() {
        val controller = Robolectric.buildService(ScreenRecorderService::class.java)
        val service = controller.create().get()

        // Pause / Resume when idle must not put StateHolder into PAUSED/RECORDING
        service.onStartCommand(ScreenRecorderService.createPauseIntent(context, "s-1"), 0, 1)
        assertEquals(ScreenRecordState.IDLE, ScreenRecorderStateHolder.state.value)

        service.onStartCommand(ScreenRecorderService.createResumeIntent(context, "s-1"), 0, 2)
        assertEquals(ScreenRecordState.IDLE, ScreenRecorderStateHolder.state.value)

        // Start intent carries new granular extras cleanly
        val projectionData = Intent("dummy.projection")
        val settings = ScreenRecordSettings(
            resolution = ScreenRecordResolution.HD_720P,
            fps = ScreenRecordFps.FPS_60,
            bitrate = ScreenRecordBitrate.MBPS_12,
            audioMode = ScreenRecordAudioMode.VIDEO_ONLY,
            orientation = ScreenRecordOrientation.LANDSCAPE,
            countdown = ScreenRecordCountdown.SEC_5
        )
        val startIntent = ScreenRecorderService.createStartIntent(
            context = context,
            resultCode = 0, // canceled -> will safely markError after validating intent contract
            projectionData = projectionData,
            projectId = "proj-extras",
            quality = ScreenRecordQuality.HD_720P,
            audioMode = ScreenRecordAudioMode.VIDEO_ONLY,
            width = 1080,
            height = 2400,
            densityDpi = 420,
            settings = settings,
            sessionId = "session-xyz"
        )
        assertEquals(ScreenRecordResolution.HD_720P.id, startIntent.getStringExtra(ScreenRecorderService.EXTRA_RESOLUTION))
        assertEquals(ScreenRecordFps.FPS_60.id, startIntent.getStringExtra(ScreenRecorderService.EXTRA_FPS))
        assertEquals(ScreenRecordBitrate.MBPS_12.id, startIntent.getStringExtra(ScreenRecorderService.EXTRA_BITRATE))
        assertEquals(ScreenRecordOrientation.LANDSCAPE.id, startIntent.getStringExtra(ScreenRecorderService.EXTRA_ORIENTATION))
        assertEquals("session-xyz", startIntent.getStringExtra(ScreenRecorderService.EXTRA_SESSION_ID))

        controller.destroy()
    }

    // -------------------------------------------------------------------------
    // Feature B: Ongoing Notification Actions & State Sync
    // -------------------------------------------------------------------------

    @Test
    fun `ongoing notification shows Pause plus Stop when recording and Resume plus Stop when paused`() {
        val controller = Robolectric.buildService(ScreenRecorderService::class.java)
        val service = controller.create().get()

        val recordingNotif: Notification = service.buildRecordingNotification(
            isPaused = false,
            elapsedMs = 65_000L,
            sessionId = "sess-active"
        )
        assertTrue((recordingNotif.flags and Notification.FLAG_ONGOING_EVENT) != 0)
        assertEquals("Recording screen • 01:05", recordingNotif.extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString())
        assertEquals(2, recordingNotif.actions.size)
        assertEquals("Pause", recordingNotif.actions[0].title.toString())
        assertEquals("Stop", recordingNotif.actions[1].title.toString())

        val pauseShadowIntent = Shadows.shadowOf(recordingNotif.actions[0].actionIntent).savedIntent
        assertEquals(ScreenRecorderService.ACTION_PAUSE, pauseShadowIntent.action)
        assertEquals("sess-active", pauseShadowIntent.getStringExtra(ScreenRecorderService.EXTRA_SESSION_ID))

        val stopShadowIntent = Shadows.shadowOf(recordingNotif.actions[1].actionIntent).savedIntent
        assertEquals(ScreenRecorderService.ACTION_STOP, stopShadowIntent.action)
        assertEquals("sess-active", stopShadowIntent.getStringExtra(ScreenRecorderService.EXTRA_SESSION_ID))

        val pausedNotif: Notification = service.buildRecordingNotification(
            isPaused = true,
            elapsedMs = 125_000L,
            sessionId = "sess-active"
        )
        assertEquals("Recording paused • 02:05", pausedNotif.extras.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString())
        assertEquals(2, pausedNotif.actions.size)
        assertEquals("Resume", pausedNotif.actions[0].title.toString())
        assertEquals("Stop", pausedNotif.actions[1].title.toString())

        val resumeShadowIntent = Shadows.shadowOf(pausedNotif.actions[0].actionIntent).savedIntent
        assertEquals(ScreenRecorderService.ACTION_RESUME, resumeShadowIntent.action)
        assertEquals("sess-active", resumeShadowIntent.getStringExtra(ScreenRecorderService.EXTRA_SESSION_ID))

        controller.destroy()
    }

    // -------------------------------------------------------------------------
    // Feature C & D: Capability Probing, Resolution/FPS/Bitrate/Orientation & DataStore
    // -------------------------------------------------------------------------

    @Test
    fun `capability helper gates 1440p, avoids upscaling, aligns 16px, respects orientation and clamps encoder bounds`() {
        val midTierCaps = DeviceEncoderCapabilities(
            maxWidth = 1920,
            maxHeight = 1920,
            maxFrameRate = 30,
            maxBitrateBps = 12_000_000,
            supports1440p = false
        )
        val availMid = ScreenRecorderCapabilityHelper.availableResolutions(midTierCaps)
        assertFalse(availMid.contains(ScreenRecordResolution.QHD_1440P))
        assertTrue(availMid.contains(ScreenRecordResolution.FHD_1080P))

        val requestedHigh = ScreenRecordSettings(
            resolution = ScreenRecordResolution.QHD_1440P,
            fps = ScreenRecordFps.FPS_60,
            bitrate = ScreenRecordBitrate.MBPS_20,
            orientation = ScreenRecordOrientation.LANDSCAPE,
            countdown = ScreenRecordCountdown.SEC_3
        )
        val resolvedMid = ScreenRecorderCapabilityHelper.resolveAndValidate(
            settings = requestedHigh,
            displayWidth = 1080,
            displayHeight = 2400,
            capabilities = midTierCaps
        )
        assertEquals(30, resolvedMid.fps)
        assertEquals(12_000_000, resolvedMid.bitrateBps)
        assertTrue("Expected landscape width >= height", resolvedMid.width >= resolvedMid.height)
        assertEquals(0, resolvedMid.width % 16)
        assertEquals(0, resolvedMid.height % 16)
        assertTrue(resolvedMid.fallbackWarnings.size >= 3)

        // Never upscale a 720x1280 display when 1080p is selected
        val noUpscale = ScreenRecorderCapabilityHelper.resolveAndValidate(
            settings = ScreenRecordSettings(
                resolution = ScreenRecordResolution.FHD_1080P,
                fps = ScreenRecordFps.FPS_30,
                bitrate = ScreenRecordBitrate.AUTO,
                orientation = ScreenRecordOrientation.PORTRAIT
            ),
            displayWidth = 720,
            displayHeight = 1280,
            capabilities = midTierCaps
        )
        assertEquals(720, noUpscale.width)
        assertEquals(1280, noUpscale.height)
        assertTrue(noUpscale.bitrateBps in 1_000_000..20_000_000)

        // High-end device supports 1440p and 60fps
        val flagShipCaps = DeviceEncoderCapabilities(
            maxWidth = 3840,
            maxHeight = 2160,
            maxFrameRate = 60,
            maxBitrateBps = 20_000_000,
            supports1440p = true
        )
        assertTrue(ScreenRecorderCapabilityHelper.availableResolutions(flagShipCaps).contains(ScreenRecordResolution.QHD_1440P))
        val resolvedQhd = ScreenRecorderCapabilityHelper.resolveAndValidate(
            settings = ScreenRecordSettings(
                resolution = ScreenRecordResolution.QHD_1440P,
                fps = ScreenRecordFps.FPS_60,
                bitrate = ScreenRecordBitrate.MBPS_16,
                orientation = ScreenRecordOrientation.PORTRAIT
            ),
            displayWidth = 1440,
            displayHeight = 3120,
            capabilities = flagShipCaps
        )
        assertEquals(60, resolvedQhd.fps)
        assertEquals(16_000_000, resolvedQhd.bitrateBps)
        assertTrue(resolvedQhd.width <= 1440 && resolvedQhd.height <= 2560)
        assertEquals(0, resolvedQhd.width % 16)
        assertEquals(0, resolvedQhd.height % 16)
        assertTrue(resolvedQhd.fallbackWarnings.isEmpty())
    }

    @Test
    fun `legacy 3 quality presets map bi-directionally with granular settings`() {
        for (preset in ScreenRecordQuality.entries) {
            val granular = ScreenRecordSettings.fromQualityPreset(preset)
            assertEquals(preset, granular.matchingQualityPreset())
        }
        val custom = ScreenRecordSettings(
            resolution = ScreenRecordResolution.QHD_540P,
            fps = ScreenRecordFps.FPS_48,
            bitrate = ScreenRecordBitrate.MBPS_8
        )
        assertNull(custom.matchingQualityPreset())
    }

    @Test
    fun `datastore persists screen recorder settings cleanly and falls back safely on invalid values`() = runBlocking {
        val prefsManager = PreferencesManager(context)
        val custom = ScreenRecordSettings(
            resolution = ScreenRecordResolution.QHD_540P,
            fps = ScreenRecordFps.FPS_48,
            bitrate = ScreenRecordBitrate.MBPS_12,
            audioMode = ScreenRecordAudioMode.MICROPHONE,
            orientation = ScreenRecordOrientation.LANDSCAPE,
            countdown = ScreenRecordCountdown.SEC_10
        )
        prefsManager.updateScreenRecorderSettings(custom)
        val loaded = prefsManager.screenRecorderSettingsFlow.first()
        assertEquals(custom, loaded)

        // Simulate corrupt stored preference strings -> safe fallback without crash
        context.dataStore.edit { prefs ->
            prefs[PreferencesManager.SR_RESOLUTION_KEY] = "invalid_8k"
            prefs[PreferencesManager.SR_FPS_KEY] = "999"
            prefs[PreferencesManager.SR_BITRATE_KEY] = "corrupt"
            prefs[PreferencesManager.SR_AUDIO_MODE_KEY] = "unknown_mode"
            prefs[PreferencesManager.SR_ORIENTATION_KEY] = "diagonal"
            prefs[PreferencesManager.SR_COUNTDOWN_KEY] = "bogus"
        }
        val recovered = prefsManager.screenRecorderSettingsFlow.first()
        assertEquals(ScreenRecordResolution.AUTO, recovered.resolution)
        assertEquals(ScreenRecordFps.AUTO, recovered.fps)
        assertEquals(ScreenRecordBitrate.AUTO, recovered.bitrate)
        assertEquals(ScreenRecordAudioMode.VIDEO_ONLY, recovered.audioMode)
        assertEquals(ScreenRecordOrientation.AUTO, recovered.orientation)
        assertEquals(ScreenRecordCountdown.SEC_3, recovered.countdown)
    }

    // -------------------------------------------------------------------------
    // Feature F & H: My Captures Query, Video Editor Handoff & Recycle Bin
    // -------------------------------------------------------------------------

    @Test
    fun `my captures query loads active recordings, deduplicates handoff, excludes trash and honors recycle bin`() = runBlocking {
        val projectDao = db.projectDao()
        val repo = ProjectRepository(context, projectDao, db.scriptDao())
        val recycleBin = RecycleBinRepository(context, db)

        val activeProject = repo.createProject("Active Screen Recording")
        val trashedProject = repo.createProject("Trashed Project")
        repo.moveToTrash(trashedProject.id)

        val videoFile1 = File(tempDir, "screen_001.mp4").apply { writeBytes(ByteArray(512) { 7 }) }
        val videoFile2 = File(tempDir, "screen_trashed.mp4").apply { writeBytes(ByteArray(512) { 9 }) }

        // Register & deduplicate repeated Edit/Save handoff clicks
        val asset1 = repo.registerRecordedVideo(
            projectId = activeProject.id,
            videoFile = videoFile1,
            durationMs = 12_000L,
            width = 1080,
            height = 1920
        )
        val asset1Repeat = repo.registerRecordedVideo(
            projectId = activeProject.id,
            videoFile = videoFile1,
            durationMs = 12_000L,
            width = 1080,
            height = 1920
        )
        assertEquals(asset1.id, asset1Repeat.id)
        assertEquals(activeProject.id, asset1.projectId)

        // Register a video under a trashed project -> must not appear in My Captures
        repo.registerRecordedVideo(
            projectId = trashedProject.id,
            videoFile = videoFile2,
            durationMs = 4_000L,
            width = 720,
            height = 1280
        )

        val initialCaptures = repo.getAllActiveVideoAssets().first()
        assertEquals(1, initialCaptures.size)
        assertEquals(asset1.id, initialCaptures.first().id)

        // Protected original protection when an active export depends on the video
        val dependentExport = ExportHistoryEntity(
            id = "exp_dep_1",
            projectId = activeProject.id,
            projectName = activeProject.name,
            sourceAssetId = asset1.id,
            originalAssetId = asset1.id,
            processedAssetId = null,
            masterAssetId = null,
            versionType = AudioVersionLevel.ORIGINAL.code,
            fileName = "edited_out.mp4",
            exportFormat = "MP4",
            mimeType = "video/mp4",
            sampleRate = 48000,
            channelCount = 2,
            bitDepth = 16,
            bitrateKbps = 0,
            durationMs = 12_000L,
            fileSize = 1024L,
            destinationType = "PROJECT",
            fileUri = asset1.localUri,
            status = "COMPLETED",
            masteringConfigJson = "{}",
            isDeleted = false
        )
        db.masteringDao().insertExportHistory(dependentExport)
        val blockedOutcome = recycleBin.softDeleteMediaAsset(asset1)
        assertTrue(blockedOutcome is DeleteActionOutcome.BlockedProtectedOriginal)

        // Remove export dependency -> soft-delete moves capture to Recycle Bin and removes from active My Captures
        db.masteringDao().permanentlyDeleteExportHistory(dependentExport.id)
        val movedOutcome = recycleBin.softDeleteMediaAsset(asset1)
        assertTrue(movedOutcome is DeleteActionOutcome.MovedToRecycleBin)

        val afterDeleteCaptures = repo.getAllActiveVideoAssets().first()
        assertTrue(afterDeleteCaptures.isEmpty())
        assertTrue("Soft delete must keep physical MP4 intact until permanent purge", videoFile1.exists())
    }

    // -------------------------------------------------------------------------
    // Feature G: Scoped MediaStore Gallery Export (Success & Failure Cleanup)
    // -------------------------------------------------------------------------

    @Test
    fun `mediastore export writes pending entry, copies bytes, clears pending flag, and cleans up on stream failure`() {
        val provider = FakeMediaStoreProvider(File(tempDir, "mediastore_backing.mp4"))
        provider.attachInfo(context, ProviderInfo().apply { authority = "test.mediastore" })
        ShadowContentResolver.registerProviderInternal("test.mediastore", provider)
        val collectionUri = Uri.parse("content://test.mediastore/video/media")

        val sourceVideo = File(tempDir, "capture_export_src.mp4").apply {
            writeBytes(ByteArray(1024) { (it % 127).toByte() })
        }

        // 1. Success flow
        val successResult = ScreenRecorderMediaStoreExporter.exportViaMediaStoreQ(
            context = context,
            collectionUri = collectionUri,
            sourceFile = sourceVideo,
            displayName = "capture_export_src.mp4",
            durationMs = 9_000L
        )
        assertTrue(successResult is GalleryExportResult.Success)
        val ok = successResult as GalleryExportResult.Success
        assertEquals(1024L, ok.bytesCopied)
        assertEquals("${Environment.DIRECTORY_MOVIES}/${ScreenRecorderMediaStoreExporter.RELATIVE_SUBFOLDER}", ok.destinationFolder)
        assertEquals(1, provider.insertedValues.size)
        assertEquals(1, provider.insertedValues[0].getAsInteger(MediaStore.Video.Media.IS_PENDING))
        assertEquals(
            "${Environment.DIRECTORY_MOVIES}/${ScreenRecorderMediaStoreExporter.RELATIVE_SUBFOLDER}",
            provider.insertedValues[0].getAsString(MediaStore.Video.Media.RELATIVE_PATH)
        )
        assertEquals(1, provider.updatedValues.size)
        assertEquals(0, provider.updatedValues[0].getAsInteger(MediaStore.Video.Media.IS_PENDING))
        assertTrue(provider.deletedUris.isEmpty())
        assertEquals(1024L, provider.backingFile.length())
        assertTrue("Original project video must stay intact", sourceVideo.exists())

        // 2. Stream write failure -> deletes pending entry cleanly
        provider.failOpenOutput = true
        val failureResult = ScreenRecorderMediaStoreExporter.exportViaMediaStoreQ(
            context = context,
            collectionUri = collectionUri,
            sourceFile = sourceVideo,
            displayName = "capture_fail.mp4",
            durationMs = 5_000L
        )
        assertTrue(failureResult is GalleryExportResult.Failure)
        assertEquals(1, provider.deletedUris.size)
        assertTrue("Source file must survive export failure", sourceVideo.exists())
    }

    // -------------------------------------------------------------------------
    // Feature I: Complete 5-language Batch 1 localization verification
    // -------------------------------------------------------------------------

    @Test
    fun `batch 1 localization keys resolve cleanly in all 5 languages and preserve RTL`() {
        val batch1Keys = listOf(
            "screen_rec_pause_btn",
            "screen_rec_resume_btn",
            "screen_rec_recording_status",
            "screen_rec_paused_status",
            "screen_rec_countdown_label",
            "screen_rec_countdown_starting",
            "screen_rec_cancel_countdown",
            "screen_rec_resolution_label",
            "screen_rec_fps_label",
            "screen_rec_bitrate_label",
            "screen_rec_orientation_label",
            "screen_rec_storage_label",
            "screen_rec_storage_free_value",
            "screen_rec_opt_auto",
            "screen_rec_res_1440p",
            "screen_rec_res_1080p",
            "screen_rec_res_720p",
            "screen_rec_res_540p",
            "screen_rec_res_480p",
            "screen_rec_res_360p",
            "screen_rec_res_240p",
            "screen_rec_fps_24",
            "screen_rec_fps_25",
            "screen_rec_fps_30",
            "screen_rec_fps_48",
            "screen_rec_fps_50",
            "screen_rec_fps_60",
            "screen_rec_bitrate_1",
            "screen_rec_bitrate_2",
            "screen_rec_bitrate_3",
            "screen_rec_bitrate_4",
            "screen_rec_bitrate_6",
            "screen_rec_bitrate_8",
            "screen_rec_bitrate_10",
            "screen_rec_bitrate_12",
            "screen_rec_bitrate_16",
            "screen_rec_bitrate_20",
            "screen_rec_ori_portrait",
            "screen_rec_ori_landscape",
            "screen_rec_countdown_off",
            "screen_rec_countdown_3s",
            "screen_rec_countdown_5s",
            "screen_rec_countdown_10s",
            "screen_rec_tab_recorder",
            "screen_rec_tab_captures",
            "screen_rec_my_captures",
            "screen_rec_no_captures",
            "screen_rec_save_to_gallery",
            "screen_rec_edit_video",
            "screen_rec_compress_video",
            "screen_rec_extract_audio",
            "screen_rec_preview_video",
            "screen_rec_export_success",
            "screen_rec_export_failed",
            "screen_rec_unsupported_config",
            "screen_rec_insufficient_storage",
            "screen_rec_delete_confirm_title",
            "screen_rec_delete_confirm_body",
            "screen_rec_moved_to_recycle_bin",
            "screen_rec_delete_blocked_protected",
            "screen_rec_file_missing"
        )

        for (lang in AppLanguage.entries) {
            for (key in batch1Keys) {
                val value = Strings.get(lang, key)
                assertFalse("Blank string for $lang.$key", value.isBlank())
                assertNotEquals("Unresolved key fallback for $lang.$key", key, value)
            }
        }
        assertTrue(AppLanguage.ARABIC.isRtl)
        assertTrue(AppLanguage.URDU.isRtl)
        assertFalse(AppLanguage.BANGLA.isRtl)
        assertFalse(AppLanguage.ENGLISH.isRtl)
        assertFalse(AppLanguage.HINDI.isRtl)
    }

    private class FakeMediaStoreProvider(
        val backingFile: File
    ) : ContentProvider() {
        val insertedValues = mutableListOf<ContentValues>()
        val updatedValues = mutableListOf<ContentValues>()
        val deletedUris = mutableListOf<Uri>()
        var failOpenOutput: Boolean = false
        private var nextId = 1

        override fun onCreate(): Boolean = true

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            values?.let { insertedValues += ContentValues(it) }
            val assigned = Uri.parse("content://test.mediastore/video/media/${nextId++}")
            return assigned
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
            if (failOpenOutput) {
                throw FileNotFoundException("Simulated openOutputStream failure")
            }
            backingFile.parentFile?.mkdirs()
            return ParcelFileDescriptor.open(
                backingFile,
                ParcelFileDescriptor.MODE_CREATE or
                    ParcelFileDescriptor.MODE_READ_WRITE or
                    ParcelFileDescriptor.MODE_TRUNCATE
            )
        }

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            values?.let { updatedValues += ContentValues(it) }
            return 1
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            deletedUris += uri
            return 1
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor? = null

        override fun getType(uri: Uri): String = "video/mp4"
    }
}
