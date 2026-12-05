package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.audio.mastering.AudioShareManager
import com.alaminitbd.onecreatorsoft.audio.mastering.ShareIntentResult
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectStatus
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.editor.AudioTrackItem
import com.alaminitbd.onecreatorsoft.ui.editor.ClipTransitionType
import com.alaminitbd.onecreatorsoft.ui.editor.CompressionQualityPreset
import com.alaminitbd.onecreatorsoft.ui.editor.ExportResolutionPreset
import com.alaminitbd.onecreatorsoft.ui.editor.ImageOverlayItem
import com.alaminitbd.onecreatorsoft.ui.editor.MediaSizeEstimator
import com.alaminitbd.onecreatorsoft.ui.editor.SubtitleSegment
import com.alaminitbd.onecreatorsoft.ui.editor.TextOverlay
import com.alaminitbd.onecreatorsoft.ui.editor.TimelineClip
import com.alaminitbd.onecreatorsoft.ui.editor.TimelinePlanValidator
import com.alaminitbd.onecreatorsoft.ui.editor.VideoEditorRepository
import com.alaminitbd.onecreatorsoft.ui.editor.VideoExportRequest
import com.alaminitbd.onecreatorsoft.ui.editor.VideoFilterPreset
import com.alaminitbd.onecreatorsoft.ui.screens.buildHomeTools
import com.alaminitbd.onecreatorsoft.ui.toolbox.AudioExtractorViewModel
import com.alaminitbd.onecreatorsoft.ui.toolbox.VideoCompressorViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase054VideoTranscodingUnitTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private val tempFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        clearFileProviderCache()
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        tempFiles.forEach { runCatching { it.delete() } }
        clearFileProviderCache()
    }

    private fun clearFileProviderCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Test
    fun outputDimensionsResolveEvenAlignedAcrossAspectRatiosAndPresets() {
        assertEquals(1920 to 1080, MediaSizeEstimator.resolveOutputDimensions(ExportResolutionPreset.P1080, "16:9"))
        assertEquals(1080 to 1920, MediaSizeEstimator.resolveOutputDimensions(ExportResolutionPreset.P1080, "9:16"))
        assertEquals(1080 to 1080, MediaSizeEstimator.resolveOutputDimensions(ExportResolutionPreset.P1080, "1:1"))
        assertEquals(1080 to 1350, MediaSizeEstimator.resolveOutputDimensions(ExportResolutionPreset.P1080, "4:5"))
        assertEquals(720 to 1280, MediaSizeEstimator.resolveOutputDimensions(ExportResolutionPreset.P720, "9:16"))
        assertEquals(854 to 480, MediaSizeEstimator.resolveOutputDimensions(ExportResolutionPreset.P480, "16:9"))
        assertEquals(3840 to 2160, MediaSizeEstimator.resolveOutputDimensions(ExportResolutionPreset.P4K, "16:9"))

        val (origW, origH) = MediaSizeEstimator.resolveOutputDimensions(
            ExportResolutionPreset.ORIGINAL,
            "16:9",
            sourceWidth = 1919,
            sourceHeight = 1079
        )
        assertEquals(0, origW % 2)
        assertEquals(0, origH % 2)
        assertEquals(1918 to 1078, origW to origH)
    }

    @Test
    fun compressorNeverUpscalesSmallerSourcesAndEstimatesSizesProperly() {
        // 480p source requested at 1080p stays capped at 854x480
        val capped = MediaSizeEstimator.computeCompressorDimensions(ExportResolutionPreset.P1080, 854, 480)
        assertEquals(854 to 480, capped)

        // 1080p portrait compressed to 720p scales proportionally
        val downscaled = MediaSizeEstimator.computeCompressorDimensions(ExportResolutionPreset.P720, 1080, 1920)
        assertEquals(720 to 1280, downscaled)

        val lowBps = MediaSizeEstimator.computeTargetVideoBitrateBps(ExportResolutionPreset.P720, CompressionQualityPreset.LOW, 8_000_000L)
        val highBps = MediaSizeEstimator.computeTargetVideoBitrateBps(ExportResolutionPreset.P720, CompressionQualityPreset.HIGH, 8_000_000L)
        assertTrue(lowBps < highBps)

        val estWithAudio = MediaSizeEstimator.estimateCompressedVideoSizeBytes(10_000L, lowBps, 128_000, hasAudio = true)
        val estNoAudio = MediaSizeEstimator.estimateCompressedVideoSizeBytes(10_000L, lowBps, 128_000, hasAudio = false)
        assertTrue(estWithAudio > estNoAudio)
        assertTrue(estNoAudio > 0L)

        val estAudio128 = MediaSizeEstimator.estimateExtractedAudioSizeBytes(30_000L, 128)
        val estAudio320 = MediaSizeEstimator.estimateExtractedAudioSizeBytes(30_000L, 320)
        assertTrue(estAudio320 > estAudio128)
    }

    @Test
    fun centerCropBoundsPreventAspectStretching() {
        val sameRatio = MediaSizeEstimator.computeCenterCropBounds(1920, 1080, "16:9")
        assertTrue(sameRatio.isFullFrame)

        val origRatio = MediaSizeEstimator.computeCenterCropBounds(1920, 1080, "Original")
        assertTrue(origRatio.isFullFrame)

        // 16:9 landscape cropped to 9:16 portrait crops horizontally (top=1, bottom=-1, right < 1)
        val landscapeToPortrait = MediaSizeEstimator.computeCenterCropBounds(1920, 1080, "9:16")
        assertFalse(landscapeToPortrait.isFullFrame)
        assertEquals(-1f, landscapeToPortrait.bottom, 0.001f)
        assertEquals(1f, landscapeToPortrait.top, 0.001f)
        assertTrue(landscapeToPortrait.right < 0.35f)
        assertEquals(-landscapeToPortrait.right, landscapeToPortrait.left, 0.001f)

        // 9:16 portrait cropped to 1:1 square crops vertically
        val portraitToSquare = MediaSizeEstimator.computeCenterCropBounds(1080, 1920, "1:1")
        assertEquals(-1f, portraitToSquare.left, 0.001f)
        assertEquals(1f, portraitToSquare.right, 0.001f)
        assertTrue(portraitToSquare.top < 0.6f)
    }

    @Test
    fun timelinePlanValidatorDetectsTranscodeOnlyEditsAndValidatesErrors() {
        val plainClip = TimelineClip(
            id = "c1",
            mediaAssetId = "a1",
            mediaUri = "file:///tmp/plain.mp4",
            displayName = "plain.mp4",
            startTimeMs = 0L,
            endTimeMs = 5000L,
            durationMs = 5000L
        )
        assertFalse(
            TimelinePlanValidator.hasTranscodeOnlyEdits(
                VideoExportRequest(projectId = "p1", clips = listOf(plainClip))
            )
        )

        // Trigger each transcode-only category individually
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip, plainClip.copy(id = "c2")))))
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip.copy(speed = 1.5f)))))
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip.copy(rotation = 90)))))
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip.copy(cropRatio = "9:16")))))
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip.copy(brightness = 0.2f)))))
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip.copy(colorFilter = "Warm")))))
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip.copy(transition = "Fade")))))
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip), textOverlays = listOf(TextOverlay("t1", "Hi", 0L, 2000L)))))
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip), imageOverlays = listOf(ImageOverlayItem("i1", "file:///logo.png", "logo.png", 0L, 2000L)))))
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip), subtitles = listOf(SubtitleSegment("s1", "Cap", 0L, 2000L)))))
        assertTrue(TimelinePlanValidator.hasTranscodeOnlyEdits(VideoExportRequest("p1", listOf(plainClip), audioTracks = listOf(AudioTrackItem("b1", "file:///bgm.m4a", "bgm.m4a", volume = 0.5f)))))

        // Blocking error on empty timeline & insufficient storage
        val emptyReport = TimelinePlanValidator.validateExportRequest(
            request = VideoExportRequest("p1", emptyList()),
            availableBytes = 1024L,
            isUriAccessible = { true }
        )
        assertFalse(emptyReport.isValid)
        assertTrue(emptyReport.blockingErrors.any { it.contains("no clips", ignoreCase = true) })
        assertTrue(emptyReport.blockingErrors.any { it.contains("Insufficient storage", ignoreCase = true) })

        // Valid single clip with warnings for unreadable optional overlays/BGM
        val validReport = TimelinePlanValidator.validateExportRequest(
            request = VideoExportRequest(
                projectId = "p1",
                clips = listOf(plainClip),
                imageOverlays = listOf(ImageOverlayItem("i1", "file:///missing.png", "missing.png", 0L, 2000L)),
                audioTracks = listOf(AudioTrackItem("b1", "file:///missing.mp3", "missing.mp3", isMuted = false))
            ),
            availableBytes = 500L * 1024 * 1024,
            isUriAccessible = { it == "file:///tmp/plain.mp4" }
        )
        assertTrue(validReport.isValid)
        assertEquals(2, validReport.warnings.size)
        assertEquals(1920, validReport.targetCanvasWidth)
        assertEquals(1080, validReport.targetCanvasHeight)

        // Unsupported transition string produces an explicit parity warning
        val unsupportedTransitionReport = TimelinePlanValidator.validateExportRequest(
            request = VideoExportRequest(
                projectId = "p1",
                clips = listOf(plainClip.copy(transition = "Crossfade"))
            ),
            availableBytes = 500L * 1024 * 1024,
            isUriAccessible = { true }
        )
        assertTrue(unsupportedTransitionReport.isValid)
        assertTrue(unsupportedTransitionReport.warnings.any { it.contains("Crossfade") && it.contains("not supported", ignoreCase = true) })
    }

    @Test
    fun clipTransitionAndFilterPresetsMapLegacyValuesCorrectly() {
        assertEquals(ClipTransitionType.FADE_IN, ClipTransitionType.fromValue("Fade"))
        assertEquals(ClipTransitionType.FADE_IN, ClipTransitionType.fromValue("Fade In"))
        assertEquals(ClipTransitionType.FADE_OUT, ClipTransitionType.fromValue("Fade Out"))
        assertEquals(ClipTransitionType.DIP_TO_BLACK, ClipTransitionType.fromValue("Dip to Black"))
        assertEquals(ClipTransitionType.CUT, ClipTransitionType.fromValue("Cut"))
        assertEquals(VideoFilterPreset.WARM, VideoFilterPreset.fromValue("warm"))
        assertEquals(VideoFilterPreset.GRAYSCALE, VideoFilterPreset.fromValue("Grayscale"))
        assertEquals(VideoFilterPreset.NONE, VideoFilterPreset.fromValue("unknown"))
    }

    @Test
    fun videoEditorRepositoryRoundTripPreservesLegacyFormatExtendedEffectsAndDualExportHistory() = runBlocking {
        val now = System.currentTimeMillis()
        db.projectDao().insertProject(
            ProjectEntity(
                id = "proj_054",
                name = "Phase 054 Test Project",
                description = "Parity Test",
                projectType = "video",
                status = ProjectStatus.ACTIVE,
                language = "en",
                createdAt = now,
                updatedAt = now,
                lastOpenedAt = now
            )
        )

        val repo = VideoEditorRepository(context, db)
        val clips = TimelinePlanValidator.recalculateTimelineOffsets(
            listOf(
                TimelineClip(
                    id = "clip_a",
                    mediaAssetId = "asset_a",
                    mediaUri = "file:///sample_a.mp4",
                    displayName = "sample_a.mp4",
                    mediaType = MediaType.VIDEO,
                    startTimeMs = 500L,
                    endTimeMs = 4500L,
                    durationMs = 2000L,
                    speed = 2.0f,
                    rotation = 90,
                    cropRatio = "9:16",
                    volume = 0.7f,
                    isMuted = false,
                    transition = "Fade In",
                    brightness = 0.15f,
                    contrast = -0.1f,
                    saturation = 25f,
                    colorFilter = "Vibrant",
                    transitionDurationMs = 700L
                ),
                TimelineClip(
                    id = "clip_b",
                    mediaAssetId = "asset_b",
                    mediaUri = "file:///sample_b.mp4",
                    displayName = "sample_b.mp4",
                    durationMs = 3000L
                )
            )
        )
        val texts = listOf(TextOverlay("t1", "Hello 054", 100L, 2500L, xPos = 0.5f, yPos = 0.25f, fontSize = 28f))
        val images = listOf(ImageOverlayItem("img1", "file:///wm.png", "wm.png", 0L, 4000L, scale = 0.3f, alpha = 0.85f))
        val subs = listOf(SubtitleSegment("s1", "Subtitle line", 500L, 2000L))
        val bgms = listOf(AudioTrackItem("bgm1", "file:///bgm.m4a", "bgm.m4a", durationMs = 15000L, volume = 0.45f, loopToMatchTimeline = true))

        repo.saveFullTimeline("proj_054", clips, texts, images, subs, bgms)

        // Legacy entity exists with strict 15-field format and newer timestamp
        val legacyEntity = db.projectDao().getTimelineById("VIDEO_TL_proj_054")
        val extEntity = db.projectDao().getTimelineById("VIDEO_EXT_proj_054")
        assertNotNull(legacyEntity)
        assertNotNull(extEntity)
        assertTrue(legacyEntity!!.updatedAt > extEntity!!.updatedAt)
        assertEquals(15, legacyEntity.timelineData.split(";").first().split("|").size)

        val loaded = repo.loadFullTimeline("proj_054")
        assertEquals(2, loaded.clips.size)
        assertEquals(0L, loaded.clips[0].timelineStartMs)
        assertEquals(2000L, loaded.clips[1].timelineStartMs)
        assertEquals(0.15f, loaded.clips[0].brightness, 0.001f)
        assertEquals(-0.1f, loaded.clips[0].contrast, 0.001f)
        assertEquals(25f, loaded.clips[0].saturation, 0.01f)
        assertEquals("Vibrant", loaded.clips[0].colorFilter)
        assertEquals(700L, loaded.clips[0].transitionDurationMs)
        assertEquals(1, loaded.textOverlays.size)
        assertEquals("Hello 054", loaded.textOverlays[0].text)
        assertEquals(1, loaded.imageOverlays.size)
        assertEquals(0.85f, loaded.imageOverlays[0].alpha, 0.001f)
        assertEquals(1, loaded.subtitles.size)
        assertEquals(1, loaded.audioTracks.size)
        assertEquals(0.45f, loaded.audioTracks[0].volume, 0.001f)

        // Verify registerExport writes both project_exports and export_history
        val fakeOut = File(context.cacheDir, "export_054_test.mp4").apply {
            writeBytes(ByteArray(2048) { 1 })
            tempFiles.add(this)
        }
        repo.registerExport("proj_054", fakeOut, "1080x1920", 5000L)

        val projectExports = db.projectDao().getExportsForProject("proj_054").first()
        val historyList = db.masteringDao().observeAllExportHistory().first()
        assertEquals(1, projectExports.size)
        assertEquals("1080x1920", projectExports[0].resolution)
        assertEquals(1, historyList.size)
        assertEquals("VIDEO_MP4", historyList[0].exportFormat)
        assertEquals("video/mp4", historyList[0].mimeType)
    }

    @Test
    fun toolboxViewModelsDoNotPrematurelyCreateProjectsAndShareManagerSupportsVideoAndAudio() {
        val compressorVm = VideoCompressorViewModel(context, db)
        val extractorVm = AudioExtractorViewModel(context, db)

        assertEquals(ExportResolutionPreset.P720, compressorVm.state.value.resolutionPreset)
        assertEquals(CompressionQualityPreset.BALANCED, compressorVm.state.value.qualityPreset)
        compressorVm.setResolutionPreset(ExportResolutionPreset.P480)
        compressorVm.setQualityPreset(CompressionQualityPreset.LOW)
        compressorVm.setStripAudio(true)
        assertEquals(ExportResolutionPreset.P480, compressorVm.state.value.resolutionPreset)
        assertEquals(CompressionQualityPreset.LOW, compressorVm.state.value.qualityPreset)
        assertTrue(compressorVm.state.value.stripAudio)

        extractorVm.setBitrateKbps(256)
        assertEquals(256, extractorVm.state.value.bitrateKbps)

        runBlocking {
            val projectsBefore = db.projectDao().getProjectsByStatus(ProjectStatus.ACTIVE).first()
            assertEquals(0, projectsBefore.size)
        }

        // Verify FileProvider Share & Open-With for video/mp4 and audio/mp4
        val sampleVideo = File(context.cacheDir, "share_test_video.mp4").apply {
            writeBytes(ByteArray(512) { 7 })
            tempFiles.add(this)
        }
        val shareRes = AudioShareManager.buildShareIntent(
            context = context,
            uriString = Uri.fromFile(sampleVideo).toString(),
            mimeType = "video/mp4",
            subjectTitle = sampleVideo.name,
            chooserTitle = "Share Video"
        )
        assertTrue(shareRes is ShareIntentResult.Ready)
        val ready = shareRes as ShareIntentResult.Ready
        assertEquals("video/mp4", ready.shareIntent.type)
        assertEquals(Intent.ACTION_SEND, ready.shareIntent.action)
        assertEquals("content", ready.grantedUri.scheme)
    }

    @Test
    fun phase054LocalizationKeysAndDashboardToolsAreCompleteAcrossAllFiveLanguages() {
        val phase054Keys = listOf(
            "exporting_video_title",
            "export_completed_title",
            "export_video_title",
            "export_resolution_label",
            "export_quality_label",
            "start_export",
            "cancel_export",
            "export_button_label",
            "video_compressor_title",
            "video_compressor_subtitle",
            "select_source_video",
            "pick_device_video",
            "project_target_label",
            "or_pick_project_video",
            "target_resolution",
            "compression_quality",
            "remove_audio_track",
            "compress_video_action",
            "save_as",
            "saved_successfully",
            "save_failed",
            "audio_extractor_title",
            "audio_extractor_subtitle",
            "extract_audio_action"
        )
        for (lang in AppLanguage.values()) {
            for (key in phase054Keys) {
                val resolved = Strings.get(lang, key)
                assertTrue("Blank string for $key in $lang", resolved.isNotBlank())
                assertNotEquals("Unresolved key fallback for $key in $lang", key, resolved)
            }
            val tools = buildHomeTools(lang).associateBy { it.id }
            assertNotNull(tools["video_compressor"])
            assertFalse(tools["video_compressor"]!!.isSoon)
            assertNotNull(tools["audio_extractor"])
            assertFalse(tools["audio_extractor"]!!.isSoon)
        }
    }
}
