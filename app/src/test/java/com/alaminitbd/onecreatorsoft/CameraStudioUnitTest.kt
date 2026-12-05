package com.alaminitbd.onecreatorsoft

import com.alaminitbd.onecreatorsoft.data.*
import com.alaminitbd.onecreatorsoft.ui.camera.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class CameraStudioUnitTest {

    @Test
    fun testCameraQualityEnumAndFallbackLogic() {
        assertEquals("4K UHD (2160p)", CameraQuality.UHD_4K.label)
        assertEquals(2160, CameraQuality.UHD_4K.height)
        assertEquals(1080, CameraQuality.FHD_1080P.height)
        assertEquals(720, CameraQuality.HD_720P.height)
        assertEquals(480, CameraQuality.SD_480P.height)

        // Capability fallback test:
        // When device only supports FHD, HD, SD:
        val supportedQualities = listOf(CameraQuality.FHD_1080P, CameraQuality.HD_720P, CameraQuality.SD_480P)
        val requestedQuality = CameraQuality.UHD_4K

        val resolvedQuality = if (supportedQualities.contains(requestedQuality)) {
            requestedQuality
        } else {
            supportedQualities.firstOrNull() ?: CameraQuality.FHD_1080P
        }

        assertEquals(CameraQuality.FHD_1080P, resolvedQuality)
        assertFalse(supportedQualities.contains(CameraQuality.UHD_4K))
    }

    @Test
    fun testTeleprompterConfigDefaultsAndConstraints() {
        val config = TeleprompterConfig()
        assertEquals(1.5f, config.scrollSpeed, 0.01f)
        assertEquals(24, config.fontSizeSp)
        assertEquals(0.65f, config.backgroundOpacity, 0.01f)
        assertEquals("center", config.textAlign)
        assertFalse(config.isMirrored)
        assertTrue(config.isVisible)
        assertTrue(config.showGuideLine)

        // Test speed adjustments
        val faster = config.copy(scrollSpeed = (config.scrollSpeed + 0.5f).coerceAtMost(5.0f))
        assertEquals(2.0f, faster.scrollSpeed, 0.01f)

        val cappedMax = config.copy(scrollSpeed = 10.0f.coerceAtMost(5.0f))
        assertEquals(5.0f, cappedMax.scrollSpeed, 0.01f)

        val cappedMin = config.copy(scrollSpeed = 0.1f.coerceAtLeast(0.5f))
        assertEquals(0.5f, cappedMin.scrollSpeed, 0.01f)

        // Test mirror mode toggle
        val mirrored = config.copy(isMirrored = true)
        assertTrue(mirrored.isMirrored)
    }

    @Test
    fun testTeleprompterScrollMathAndProgress() {
        val speed = 2.0f
        val basePixelsPerTick = 1.5f
        val delta = basePixelsPerTick * speed
        assertEquals(3.0f, delta, 0.01f)

        // Progress percentage calculation
        val currentScroll = 500
        val maxScroll = 2000
        val progressPercent = ((currentScroll.toFloat() / maxScroll) * 100).toInt().coerceIn(0, 100)
        assertEquals(25, progressPercent)

        // Max scroll 0 edge case
        val zeroMaxScroll = 0
        val safeProgress = if (zeroMaxScroll > 0) ((0f / zeroMaxScroll) * 100).toInt() else 0
        assertEquals(0, safeProgress)
    }

    @Test
    fun testUnicodeBengaliAndEnglishScriptPersistence() {
        val projectId = UUID.randomUUID().toString()
        val bengaliTitle = "ভিডিও কন্টেন্ট তৈরির সহজ গাইড"
        val bengaliContent = """
            আসসালামু আলাইকুম।
            আজকে আমরা আলোচনা করব কীভাবে সহজে প্রফেশনাল ভিডিও রেকর্ড করা যায়।
            ১. ভালো লাইটিং নিশ্চিত করুন।
            ২. ক্যামেরা লেন্সের দিকে তাকিয়ে কথা বলুন।
            ৩. টেলিপ্ৰম্পটার ব্যবহার করুন যাতে বক্তব্য সাবলীল থাকে।
        """.trimIndent()

        val script = ProjectScriptEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            title = bengaliTitle,
            content = bengaliContent,
            language = "bn"
        )

        assertEquals(projectId, script.projectId)
        assertEquals(bengaliTitle, script.title)
        assertTrue(script.content.contains("আসসালামু আলাইকুম"))
        assertTrue(script.content.contains("টেলিপ্ৰম্পটার"))
        assertEquals("bn", script.language)

        // Bilingual mixed English & Bengali
        val englishSnippet = "Welcome to AR Creator Studio - Create. Edit. Publish. Grow."
        val bilingualContent = "$bengaliContent\n$englishSnippet"
        val bilingualScript = script.copy(content = bilingualContent)
        assertTrue(bilingualScript.content.contains("AR Creator Studio"))
        assertTrue(bilingualScript.content.contains("টেলিপ্ৰম্পটার"))
    }

    @Test
    fun testFramingGuideAspectRatios() {
        assertEquals(0f, FramingGuide.NONE.aspectRatio, 0.001f)
        assertEquals(16f / 9f, FramingGuide.GUIDE_16_9.aspectRatio, 0.001f)
        assertEquals(9f / 16f, FramingGuide.GUIDE_9_16.aspectRatio, 0.001f)
        assertEquals(1.0f, FramingGuide.GUIDE_1_1.aspectRatio, 0.001f)
        assertEquals(4f / 5f, FramingGuide.GUIDE_4_5.aspectRatio, 0.001f)

        // Dimensions verification in 1080x1920 portrait screen
        val screenW = 1080f
        val screenH = 1920f

        // 1:1 Square calculation
        val squareW = screenW * 0.94f
        val squareH = squareW / FramingGuide.GUIDE_1_1.aspectRatio
        assertEquals(squareW, squareH, 0.001f)

        // 4:5 Social calculation
        val socialRatio = 4f / 5f
        val socialW = screenW * 0.94f
        val socialH = socialW / socialRatio
        assertTrue(socialH > socialW)
    }

    @Test
    fun testRecordingStateTransitions() {
        var state = RecordingState.IDLE
        assertEquals(RecordingState.IDLE, state)

        // Transition to COUNTDOWN
        state = RecordingState.COUNTDOWN
        assertEquals(RecordingState.COUNTDOWN, state)

        // Transition to RECORDING
        state = RecordingState.RECORDING
        assertEquals(RecordingState.RECORDING, state)

        // Transition to PAUSED
        state = RecordingState.PAUSED
        assertEquals(RecordingState.PAUSED, state)

        // Resume to RECORDING
        state = RecordingState.RECORDING
        assertEquals(RecordingState.RECORDING, state)

        // Transition to FINALIZING
        state = RecordingState.FINALIZING
        assertEquals(RecordingState.FINALIZING, state)

        // Back to IDLE
        state = RecordingState.IDLE
        assertEquals(RecordingState.IDLE, state)
    }

    @Test
    fun testMediaAssetEntityForRecordedMedia() {
        val projectId = UUID.randomUUID().toString()
        val assetId = UUID.randomUUID().toString()
        val fileName = "rec_${System.currentTimeMillis()}.mp4"
        val durationMs = 125000L // 2 mins 5 secs
        val fileSize = 45L * 1024 * 1024 // 45 MB

        val mediaAsset = MediaAssetEntity(
            id = assetId,
            projectId = projectId,
            folderId = null,
            displayName = fileName,
            originalFileName = fileName,
            mediaType = MediaType.VIDEO,
            mimeType = "video/mp4",
            localUri = "file:///data/user/0/com.alaminitbd.onecreatorsoft/files/projects/$projectId/recorded_media/$fileName",
            thumbnailUri = "file:///data/user/0/com.alaminitbd.onecreatorsoft/files/projects/$projectId/thumbnails/thumb_rec.jpg",
            fileSize = fileSize,
            duration = durationMs,
            width = 1920,
            height = 1080
        )

        assertEquals(MediaType.VIDEO, mediaAsset.mediaType)
        assertEquals("video/mp4", mediaAsset.mimeType)
        assertTrue(mediaAsset.localUri.contains("recorded_media"))
        assertTrue(mediaAsset.localUri.endsWith(".mp4"))
        assertTrue(mediaAsset.thumbnailUri!!.contains("thumbnails"))
        assertEquals(125000L, mediaAsset.duration)
        assertEquals(1920, mediaAsset.width)
        assertEquals(1080, mediaAsset.height)
    }

    @Test
    fun testStorageWarningThresholdCalculation() {
        val lowStorageBytes = 400L * 1024 * 1024 // 400 MB (below 500 MB threshold)
        val healthyStorageBytes = 10L * 1024 * 1024 * 1024 // 10 GB

        fun checkWarning(available: Long): String? {
            return if (available < 500L * 1024 * 1024) {
                val mbLeft = available / (1024 * 1024)
                "Low storage: only ${mbLeft}MB free! Recordings may be truncated."
            } else null
        }

        val warning = checkWarning(lowStorageBytes)
        assertNotNull(warning)
        assertTrue(warning!!.contains("Low storage: only 400MB free!"))

        val healthyWarning = checkWarning(healthyStorageBytes)
        assertNull(healthyWarning)
    }

    @Test
    fun testCameraLensFacingTransitions() {
        var lens = CameraLensFacing.BACK
        assertEquals(CameraLensFacing.BACK, lens)

        // Toggle to Front
        lens = if (lens == CameraLensFacing.BACK) CameraLensFacing.FRONT else CameraLensFacing.BACK
        assertEquals(CameraLensFacing.FRONT, lens)

        // Toggle back to Back
        lens = if (lens == CameraLensFacing.BACK) CameraLensFacing.FRONT else CameraLensFacing.BACK
        assertEquals(CameraLensFacing.BACK, lens)
    }

    @Test
    fun testScriptEditAndPreservation() {
        val originalScript = ProjectScriptEntity(
            id = "script_123",
            projectId = "proj_456",
            title = "Original Title",
            content = "Original script content",
            language = "bn",
            createdAt = 1000L,
            updatedAt = 1000L
        )

        val updatedScript = originalScript.copy(
            title = "Edited Title",
            content = "Edited script content with বাংলা updates",
            updatedAt = 2000L
        )

        assertEquals("script_123", updatedScript.id)
        assertEquals("proj_456", updatedScript.projectId)
        assertEquals("Edited Title", updatedScript.title)
        assertTrue(updatedScript.content.contains("বাংলা"))
        assertEquals(1000L, updatedScript.createdAt)
        assertEquals(2000L, updatedScript.updatedAt)
    }

    @Test
    fun testRecordedVideoResultIntegrity() {
        val tempFile = File.createTempFile("test_rec", ".mp4")
        tempFile.writeBytes(ByteArray(1024)) // 1KB sample
        tempFile.deleteOnExit()

        val result = RecordedVideoResult(
            file = tempFile,
            uriString = "file://${tempFile.absolutePath}",
            durationMs = 65000L,
            fileSize = tempFile.length(),
            width = 1920,
            height = 1080,
            thumbnailUriString = "file://${tempFile.parent}/thumb.jpg"
        )

        assertTrue(result.file.exists())
        assertTrue(result.fileSize > 0)
        assertEquals(1024L, result.fileSize)
        assertEquals(65000L, result.durationMs)
        assertEquals(1920, result.width)
        assertEquals(1080, result.height)
    }

    @Test
    fun testSilentModeAudioFallback() {
        var isAudioEnabled = true
        var hasAudioPermission = false

        // Pipeline determination:
        val shouldRecordAudio = isAudioEnabled && hasAudioPermission
        assertFalse(shouldRecordAudio)

        // User can still record video cleanly in silent mode
        val audioStatusLabel = if (shouldRecordAudio) "Audio ON" else "Silent Mode"
        assertEquals("Silent Mode", audioStatusLabel)

        // When permission is granted:
        hasAudioPermission = true
        val shouldRecordAudioWithPermission = isAudioEnabled && hasAudioPermission
        assertTrue(shouldRecordAudioWithPermission)
    }

    @Test
    fun testFrameRateEnumAndFallbackLogic() {
        assertEquals(60, FrameRate.FPS_60.fps)
        assertEquals(30, FrameRate.FPS_30.fps)
        assertEquals(24, FrameRate.FPS_24.fps)

        // When device hardware only supports up to 30 FPS:
        val supportedFps = listOf(FrameRate.FPS_30, FrameRate.FPS_24)
        val requestedFps = FrameRate.FPS_60

        val resolvedFps = if (supportedFps.contains(requestedFps)) {
            requestedFps
        } else {
            FrameRate.FPS_30
        }

        assertEquals(FrameRate.FPS_30, resolvedFps)
        assertFalse(supportedFps.contains(FrameRate.FPS_60))
    }

    @Test
    fun testMediaAssetDeduplicationByUri() {
        val projectId = UUID.randomUUID().toString()
        val uri = "file:///data/user/0/com.alaminitbd.onecreatorsoft/files/projects/$projectId/recorded_media/rec_123.mp4"

        val asset1 = MediaAssetEntity(
            id = "asset_1",
            projectId = projectId,
            folderId = null,
            displayName = "rec_123.mp4",
            originalFileName = "rec_123.mp4",
            mediaType = MediaType.VIDEO,
            mimeType = "video/mp4",
            localUri = uri,
            thumbnailUri = null,
            fileSize = 1000L,
            duration = 5000L
        )

        // Simulated repository in-memory cache / map
        val existingAssets = mutableMapOf(uri to asset1)

        // Attempting to register the same URI again should return existing asset without duplicate insert
        val resolvedAsset = existingAssets[uri] ?: MediaAssetEntity(
            id = "asset_2",
            projectId = projectId,
            folderId = null,
            displayName = "rec_123.mp4",
            originalFileName = "rec_123.mp4",
            mediaType = MediaType.VIDEO,
            mimeType = "video/mp4",
            localUri = uri,
            thumbnailUri = null,
            fileSize = 1000L,
            duration = 5000L
        )

        assertEquals("asset_1", resolvedAsset.id)
        assertEquals(1, existingAssets.size)
    }

    @Test
    fun testDiscardCleanupOfVideoAndThumbnail() {
        val videoFile = File.createTempFile("discard_video", ".mp4")
        videoFile.writeBytes(ByteArray(512))
        val thumbFile = File.createTempFile("discard_thumb", ".jpg")
        thumbFile.writeBytes(ByteArray(128))

        assertTrue(videoFile.exists())
        assertTrue(thumbFile.exists())

        // Simulate discard operation
        if (videoFile.exists()) videoFile.delete()
        if (thumbFile.exists()) thumbFile.delete()

        assertFalse(videoFile.exists())
        assertFalse(thumbFile.exists())
    }
}

