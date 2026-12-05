package com.alaminitbd.onecreatorsoft

import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.camera.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PhotoModeUnitTest {

    @Test
    fun testCameraPhotoSettingsDefaults() {
        val defaults = CameraPhotoSettings()
        assertEquals(CameraLensFacing.BACK, defaults.lensFacing)
        assertEquals("", defaults.resolutionKey)
        assertEquals(PhotoAspectRatio.RATIO_4_3, defaults.aspectRatio)
        assertEquals(PhotoFlashMode.AUTO, defaults.flashMode)
        assertEquals(PhotoTimerOption.OFF, defaults.timer)
        assertTrue(defaults.showGrid)
        assertEquals(FramingGuide.NONE, defaults.framingGuide)
        assertEquals(PhotoSaveDestination.PROJECT_ONLY, defaults.saveDestination)
        assertEquals(PhotoCaptureQuality.MAX_QUALITY, defaults.captureQuality)
        assertEquals(PhotoOutputFormat.JPEG, defaults.outputFormat)
    }

    @Test
    fun testPhotoAndVideoSettingsAreIndependent() {
        val viewModel = CameraStudioViewModel(
            preferencesManager = null,
            projectRepository = null,
            initialProjectId = null
        )

        assertEquals(CameraStudioMode.VIDEO, viewModel.uiState.value.activeMode)

        // Modify video settings
        viewModel.syncHardwareSelections(
            lensFacing = CameraLensFacing.FRONT,
            quality = CameraQuality.HD_720P,
            frameRate = FrameRate.FPS_60,
            whiteBalance = WhiteBalanceMode.TUNGSTEN,
            isAudioEnabled = false
        )
        viewModel.setFramingGuide(FramingGuide.GUIDE_9_16)
        viewModel.setShowGrid(true)

        // Photo settings remain untouched
        val afterVideoEdit = viewModel.uiState.value.photoSettings
        assertEquals(CameraLensFacing.BACK, afterVideoEdit.lensFacing)
        assertEquals(PhotoAspectRatio.RATIO_4_3, afterVideoEdit.aspectRatio)
        assertEquals(PhotoFlashMode.AUTO, afterVideoEdit.flashMode)
        assertEquals(FramingGuide.NONE, afterVideoEdit.framingGuide)

        // Switch to PHOTO mode and modify photo settings
        viewModel.setMode(CameraStudioMode.PHOTO)
        assertEquals(CameraStudioMode.PHOTO, viewModel.uiState.value.activeMode)

        viewModel.syncPhotoHardwareSelections(
            lensFacing = CameraLensFacing.BACK,
            resolutionKey = "4032x3024",
            aspectRatio = PhotoAspectRatio.RATIO_4_5,
            flashMode = PhotoFlashMode.ON,
            captureQuality = PhotoCaptureQuality.BALANCED
        )
        viewModel.setPhotoTimer(PhotoTimerOption.SEC_5)
        viewModel.setPhotoSaveDestination(PhotoSaveDestination.PROJECT_AND_GALLERY)
        viewModel.setPhotoFramingGuide(FramingGuide.GUIDE_1_1)
        viewModel.setPhotoGrid(false)

        // Verify photo settings updated while video settings remain untouched
        val finalState = viewModel.uiState.value
        assertEquals(CameraLensFacing.BACK, finalState.photoSettings.lensFacing)
        assertEquals("4032x3024", finalState.photoSettings.resolutionKey)
        assertEquals(PhotoAspectRatio.RATIO_4_5, finalState.photoSettings.aspectRatio)
        assertEquals(PhotoFlashMode.ON, finalState.photoSettings.flashMode)
        assertEquals(PhotoCaptureQuality.BALANCED, finalState.photoSettings.captureQuality)
        assertEquals(PhotoTimerOption.SEC_5, finalState.photoSettings.timer)
        assertEquals(PhotoSaveDestination.PROJECT_AND_GALLERY, finalState.photoSettings.saveDestination)
        assertEquals(FramingGuide.GUIDE_1_1, finalState.photoSettings.framingGuide)
        assertFalse(finalState.photoSettings.showGrid)
        assertEquals(finalState.photoSettings, finalState.settingsSnapshot.photoSettingsBoundary)

        assertEquals(CameraLensFacing.FRONT, finalState.videoSettings.lensFacing)
        assertEquals(CameraQuality.HD_720P, finalState.videoSettings.quality)
        assertEquals(FrameRate.FPS_60, finalState.videoSettings.frameRate)
        assertEquals(WhiteBalanceMode.TUNGSTEN, finalState.videoSettings.whiteBalance)
        assertEquals(FramingGuide.GUIDE_9_16, finalState.videoSettings.framingGuide)
        assertFalse(finalState.videoSettings.isAudioEnabled)
        assertTrue(finalState.videoSettings.showGrid)
    }

    @Test
    fun testPreferencesKeysBetweenVideoAndPhotoDoNotCollide() {
        val videoKeys = setOf(
            PreferencesManager.CAM_LENS_FACING_KEY.name,
            PreferencesManager.CAM_QUALITY_KEY.name,
            PreferencesManager.CAM_FPS_KEY.name,
            PreferencesManager.CAM_WB_KEY.name,
            PreferencesManager.CAM_FRAMING_GUIDE_KEY.name,
            PreferencesManager.CAM_SHOW_GRID_KEY.name,
            PreferencesManager.CAM_AUDIO_ENABLED_KEY.name
        )
        val photoKeys = setOf(
            PreferencesManager.CAM_PHOTO_LENS_FACING_KEY.name,
            PreferencesManager.CAM_PHOTO_RESOLUTION_KEY.name,
            PreferencesManager.CAM_PHOTO_ASPECT_RATIO_KEY.name,
            PreferencesManager.CAM_PHOTO_FLASH_MODE_KEY.name,
            PreferencesManager.CAM_PHOTO_TIMER_KEY.name,
            PreferencesManager.CAM_PHOTO_SHOW_GRID_KEY.name,
            PreferencesManager.CAM_PHOTO_FRAMING_GUIDE_KEY.name,
            PreferencesManager.CAM_PHOTO_SAVE_DEST_KEY.name,
            PreferencesManager.CAM_PHOTO_QUALITY_KEY.name
        )

        assertEquals(7, videoKeys.size)
        assertEquals(9, photoKeys.size)
        assertTrue(photoKeys.all { it.startsWith("cam_photo_") })
        assertTrue(videoKeys.intersect(photoKeys).isEmpty())
    }

    @Test
    fun testPhotoCapabilityResolverJpegParsingAndResolutionSelection() {
        val rawSizes = listOf(
            Pair(320, 240),       // too small -> filtered out
            Pair(1920, 1080),     // 16:9 ~2.1 MP
            Pair(4032, 3024),     // 4:3 ~12.2 MP
            Pair(4032, 3024),     // duplicate -> deduplicated
            Pair(3840, 2160),     // 16:9 ~8.3 MP
            Pair(2560, 1920)      // 4:3 ~4.9 MP
        )

        val parsed = PhotoCapabilityResolver.parseSupportedJpegResolutions(rawSizes)
        assertEquals(4, parsed.size)
        assertEquals("4032x3024", parsed[0].key)
        assertEquals("12.2 MP", parsed[0].megapixelsLabel)
        assertEquals(PhotoAspectRatio.RATIO_4_3, parsed[0].nativeAspectRatio)
        assertEquals("3840x2160", parsed[1].key)
        assertEquals(PhotoAspectRatio.RATIO_16_9, parsed[1].nativeAspectRatio)

        // Exact match
        val exact = PhotoCapabilityResolver.resolvePhotoResolution(
            desiredKey = "2560x1920",
            supportedOptions = parsed,
            targetAspect = PhotoAspectRatio.RATIO_4_3
        )
        assertFalse(exact.didFallback)
        assertNull(exact.noticeMessage)
        assertEquals("2560x1920", exact.resolvedOption?.key)

        // Fallback when desired resolution is missing on current lens
        val fallback = PhotoCapabilityResolver.resolvePhotoResolution(
            desiredKey = "8000x6000",
            supportedOptions = parsed,
            targetAspect = PhotoAspectRatio.RATIO_16_9
        )
        assertTrue(fallback.didFallback)
        assertNotNull(fallback.noticeMessage)
        assertEquals("3840x2160", fallback.resolvedOption?.key)

        // Crop ratios (1:1 and 4:5) pick highest 4:3 sensor resolution
        val cropMatch = PhotoCapabilityResolver.resolvePhotoResolution(
            desiredKey = "",
            supportedOptions = parsed,
            targetAspect = PhotoAspectRatio.RATIO_4_5
        )
        assertFalse(cropMatch.didFallback)
        assertEquals("4032x3024", cropMatch.resolvedOption?.key)

        // Aspect ratios supported
        val aspects = PhotoCapabilityResolver.resolveSupportedAspectRatios(parsed)
        assertTrue(aspects.contains(PhotoAspectRatio.RATIO_4_3))
        assertTrue(aspects.contains(PhotoAspectRatio.RATIO_16_9))
        assertTrue(aspects.contains(PhotoAspectRatio.RATIO_1_1))
        assertTrue(aspects.contains(PhotoAspectRatio.RATIO_4_5))
    }

    @Test
    fun testPhotoCapabilityResolverFlashAndFormatHonesty() {
        val noFlashOn = PhotoCapabilityResolver.resolveFlashMode(
            desired = PhotoFlashMode.ON,
            hasFlashUnit = false
        )
        assertTrue(noFlashOn.didFallback)
        assertEquals(PhotoFlashMode.OFF, noFlashOn.resolvedMode)
        assertNotNull(noFlashOn.noticeMessage)

        val noFlashOff = PhotoCapabilityResolver.resolveFlashMode(
            desired = PhotoFlashMode.OFF,
            hasFlashUnit = false
        )
        assertFalse(noFlashOff.didFallback)
        assertEquals(PhotoFlashMode.OFF, noFlashOff.resolvedMode)
        assertNull(noFlashOff.noticeMessage)

        val rawFallback = PhotoCapabilityResolver.resolveOutputFormat(PhotoOutputFormat.RAW_DNG)
        assertTrue(rawFallback.didFallback)
        assertEquals(PhotoOutputFormat.JPEG, rawFallback.resolvedFormat)
        assertNotNull(rawFallback.noticeMessage)

        val heicFallback = PhotoCapabilityResolver.resolveOutputFormat(PhotoOutputFormat.HEIC)
        assertTrue(heicFallback.didFallback)
        assertEquals(PhotoOutputFormat.JPEG, heicFallback.resolvedFormat)
        assertNotNull(heicFallback.noticeMessage)

        val jpegResult = PhotoCapabilityResolver.resolveOutputFormat(PhotoOutputFormat.JPEG)
        assertFalse(jpegResult.didFallback)
        assertEquals(PhotoOutputFormat.JPEG, jpegResult.resolvedFormat)
        assertNull(jpegResult.noticeMessage)

        assertFalse(PhotoCapabilityResolver.isCamera2RawSupported(null))
        assertFalse(PhotoCapabilityResolver.isCamera2RawSupported(intArrayOf(0, 1)))
    }

    @Test
    fun testPhotoEnumsAndTimerSeconds() {
        assertEquals(0, PhotoTimerOption.OFF.seconds)
        assertEquals(3, PhotoTimerOption.SEC_3.seconds)
        assertEquals(5, PhotoTimerOption.SEC_5.seconds)
        assertEquals(10, PhotoTimerOption.SEC_10.seconds)

        assertEquals(PhotoAspectRatio.RATIO_4_3, PhotoAspectRatio.fromName("unknown"))
        assertEquals(PhotoFlashMode.AUTO, PhotoFlashMode.fromName("unknown"))
        assertEquals(PhotoTimerOption.OFF, PhotoTimerOption.fromName("unknown"))
        assertEquals(PhotoCaptureQuality.MAX_QUALITY, PhotoCaptureQuality.fromName("unknown"))
        assertEquals(PhotoSaveDestination.PROJECT_ONLY, PhotoSaveDestination.fromName("unknown"))
        assertEquals(PhotoOutputFormat.JPEG, PhotoOutputFormat.fromName("unknown"))
    }

    @Test
    fun testViewModelPhotoReviewAndDiscardCleansFiles() {
        val viewModel = CameraStudioViewModel(
            preferencesManager = null,
            projectRepository = null,
            initialProjectId = "proj_photo_test"
        )

        val tempPhoto = File.createTempFile("photo_review_test", ".jpg").apply {
            writeBytes(ByteArray(1024))
        }
        val tempThumb = File.createTempFile("photo_thumb_test", ".jpg").apply {
            writeBytes(ByteArray(256))
        }
        assertTrue(tempPhoto.exists())
        assertTrue(tempThumb.exists())

        val result = CapturedPhotoResult(
            file = tempPhoto,
            uriString = "file://${tempPhoto.absolutePath}",
            fileSize = tempPhoto.length(),
            width = 4032,
            height = 3024,
            orientationDegrees = 0,
            thumbnailUriString = "file://${tempThumb.absolutePath}",
            aspectRatio = PhotoAspectRatio.RATIO_4_3,
            flashMode = PhotoFlashMode.AUTO,
            format = PhotoOutputFormat.JPEG
        )

        viewModel.setCountdownState(isCountingDown = true, value = 1)
        viewModel.onPhotoCaptured(result)

        assertFalse(viewModel.uiState.value.isCountingDown)
        assertEquals(0, viewModel.uiState.value.countdownValue)
        assertNotNull(viewModel.uiState.value.photoReviewResult)

        viewModel.requestPhotoDiscardConfirmation(true)
        assertTrue(viewModel.uiState.value.showPhotoDiscardConfirmation)

        viewModel.discardReviewedPhoto()
        assertFalse(tempPhoto.exists())
        assertFalse(tempThumb.exists())
        assertNull(viewModel.uiState.value.photoReviewResult)
        assertFalse(viewModel.uiState.value.showPhotoDiscardConfirmation)
    }

    @Test
    fun testPhotoModeLocalizationAcrossAllFiveLanguages() {
        val photoKeys = listOf(
            "camera_mode_photo",
            "camera_mode_video",
            "photo_capture_shutter",
            "photo_flash_label",
            "photo_flash_auto",
            "photo_flash_on",
            "photo_flash_off",
            "photo_timer_label",
            "photo_timer_off",
            "photo_timer_3s",
            "photo_timer_5s",
            "photo_timer_10s",
            "photo_resolution_label",
            "photo_aspect_label",
            "photo_quality_label",
            "photo_quality_max",
            "photo_quality_balanced",
            "photo_dest_label",
            "photo_dest_project",
            "photo_dest_project_gallery",
            "photo_review_title",
            "photo_save_project",
            "photo_save_and_gallery",
            "photo_retake",
            "photo_saved_project",
            "photo_saved_gallery",
            "photo_discard_warning",
            "photo_raw_heic_unsupported"
        )

        AppLanguage.entries.forEach { lang ->
            photoKeys.forEach { key ->
                val translated = Strings.get(lang, key)
                assertTrue("Blank string for '$key' in ${lang.name}", translated.isNotBlank())
                assertNotEquals("Missing translation for '$key' in ${lang.name}", key, translated)
            }
        }
    }
}
