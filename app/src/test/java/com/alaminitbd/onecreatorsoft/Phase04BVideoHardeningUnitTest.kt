package com.alaminitbd.onecreatorsoft

import android.os.PowerManager
import androidx.camera.video.AudioStats
import com.alaminitbd.onecreatorsoft.camera.BitrateEstimateSource
import com.alaminitbd.onecreatorsoft.camera.VideoAudioCaptureState
import com.alaminitbd.onecreatorsoft.camera.VideoAudioMeterCalculator
import com.alaminitbd.onecreatorsoft.camera.VideoStorageCalculator
import com.alaminitbd.onecreatorsoft.camera.VideoStorageSeverity
import com.alaminitbd.onecreatorsoft.camera.VideoStorageThresholds
import com.alaminitbd.onecreatorsoft.camera.VideoThermalLevel
import com.alaminitbd.onecreatorsoft.camera.VideoThermalMapper
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.screenrecord.VideoGalleryExportHelper
import com.alaminitbd.onecreatorsoft.ui.camera.CameraQuality
import com.alaminitbd.onecreatorsoft.ui.camera.CameraStudioViewModel
import com.alaminitbd.onecreatorsoft.ui.camera.CameraVideoSettings
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoFlashMode
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoSaveDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Phase04BVideoHardeningUnitTest {

    // 1. Storage threshold & remaining-time tests
    @Test
    fun testStorageMonitorLowCriticalThresholdsForFhdAndUhd() {
        val thresholds = VideoStorageThresholds()

        val healthyFhd = VideoStorageCalculator.evaluate(
            availableBytes = 2L * 1024L * 1024L * 1024L,
            quality = CameraQuality.FHD_1080P,
            measuredOrKnownBitrateBps = null,
            thresholds = thresholds
        )
        assertEquals(VideoStorageSeverity.NORMAL, healthyFhd.severity)
        assertNull(healthyFhd.estimatedRemainingSeconds)
        assertEquals(BitrateEstimateSource.UNKNOWN, healthyFhd.bitrateSource)

        val lowFhd = VideoStorageCalculator.evaluate(
            availableBytes = 400L * 1024L * 1024L,
            quality = CameraQuality.FHD_1080P,
            measuredOrKnownBitrateBps = null,
            thresholds = thresholds
        )
        assertEquals(VideoStorageSeverity.LOW, lowFhd.severity)
        assertNull(lowFhd.estimatedRemainingSeconds)

        val criticalFhd = VideoStorageCalculator.evaluate(
            availableBytes = 120L * 1024L * 1024L,
            quality = CameraQuality.FHD_1080P,
            measuredOrKnownBitrateBps = 12_000_000L,
            thresholds = thresholds
        )
        assertEquals(VideoStorageSeverity.CRITICAL, criticalFhd.severity)
        assertEquals(0L, criticalFhd.estimatedRemainingSeconds)

        // UHD 4K requires stricter thresholds (1 GB low, 300 MB critical)
        val uhdLow = VideoStorageCalculator.evaluate(
            availableBytes = 800L * 1024L * 1024L,
            quality = CameraQuality.UHD_4K,
            measuredOrKnownBitrateBps = null,
            thresholds = thresholds
        )
        assertEquals(VideoStorageSeverity.LOW, uhdLow.severity)

        val uhdCritical = VideoStorageCalculator.evaluate(
            availableBytes = 250L * 1024L * 1024L,
            quality = CameraQuality.UHD_4K,
            measuredOrKnownBitrateBps = null,
            thresholds = thresholds
        )
        assertEquals(VideoStorageSeverity.CRITICAL, uhdCritical.severity)
    }

    @Test
    fun testStorageRemainingTimeComputedOnlyFromMeasuredOrKnownBitrate() {
        val bitrate = VideoStorageCalculator.computeMeasuredBitrateBps(
            bytesRecorded = 15_000_000L, // 15 MB
            durationMs = 10_000L          // 10 s -> 12 Mbps
        )
        assertEquals(12_000_000L, bitrate)

        // Insufficient sample duration (< 3s) returns null instead of guessing
        assertNull(
            VideoStorageCalculator.computeMeasuredBitrateBps(
                bytesRecorded = 1_000_000L,
                durationMs = 1_500L
            )
        )
        assertNull(
            VideoStorageCalculator.computeMeasuredBitrateBps(
                bytesRecorded = 0L,
                durationMs = 10_000L
            )
        )

        // Remaining seconds with known measured bitrate (usable = available - 150MB)
        val snap = VideoStorageCalculator.evaluate(
            availableBytes = 350L * 1024L * 1024L,
            quality = CameraQuality.FHD_1080P,
            measuredOrKnownBitrateBps = 12_000_000L
        )
        assertEquals(BitrateEstimateSource.MEASURED_RECORDING, snap.bitrateSource)
        assertNotNull(snap.estimatedRemainingSeconds)
        assertTrue(snap.estimatedRemainingSeconds!! in 90L..160L)

        // Zero or negative bitrate must never fabricate remaining time
        val unknownZero = VideoStorageCalculator.evaluate(
            availableBytes = 800L * 1024L * 1024L,
            quality = CameraQuality.FHD_1080P,
            measuredOrKnownBitrateBps = 0L
        )
        assertNull(unknownZero.estimatedRemainingSeconds)
        assertEquals(BitrateEstimateSource.UNKNOWN, unknownZero.bitrateSource)

        // Unavailable / negative bytes maps cleanly
        val unavailable = VideoStorageCalculator.evaluate(
            availableBytes = -1L,
            quality = CameraQuality.FHD_1080P,
            measuredOrKnownBitrateBps = 12_000_000L
        )
        assertEquals(VideoStorageSeverity.UNAVAILABLE, unavailable.severity)
        assertNull(unavailable.estimatedRemainingSeconds)
    }

    @Test
    fun testStorageFormattingHelpers() {
        assertEquals("--", VideoStorageCalculator.formatStorageSize(-1L))
        assertEquals("500 MB", VideoStorageCalculator.formatStorageSize(500L * 1024L * 1024L))
        assertEquals("2.0 GB", VideoStorageCalculator.formatStorageSize(2L * 1024L * 1024L * 1024L))
        assertNull(VideoStorageCalculator.formatRemainingTime(null))
        assertEquals("02:05", VideoStorageCalculator.formatRemainingTime(125L))
        assertEquals("1:01:05", VideoStorageCalculator.formatRemainingTime(3665L))
    }

    // 2. Thermal status mapping & threshold behavior tests
    @Test
    fun testThermalStatusMappingAndGracefulStopThresholds() {
        assertEquals(
            VideoThermalLevel.UNSUPPORTED,
            VideoThermalMapper.mapAndroidThermalStatus(PowerManager.THERMAL_STATUS_SEVERE, sdkInt = 28)
        )
        assertEquals(
            VideoThermalLevel.UNSUPPORTED,
            VideoThermalMapper.mapAndroidThermalStatus(null, sdkInt = 34)
        )

        val api34Cases = listOf(
            PowerManager.THERMAL_STATUS_NONE to VideoThermalLevel.NONE,
            PowerManager.THERMAL_STATUS_LIGHT to VideoThermalLevel.LIGHT,
            PowerManager.THERMAL_STATUS_MODERATE to VideoThermalLevel.MODERATE,
            PowerManager.THERMAL_STATUS_SEVERE to VideoThermalLevel.SEVERE,
            PowerManager.THERMAL_STATUS_CRITICAL to VideoThermalLevel.CRITICAL,
            PowerManager.THERMAL_STATUS_EMERGENCY to VideoThermalLevel.EMERGENCY,
            PowerManager.THERMAL_STATUS_SHUTDOWN to VideoThermalLevel.SHUTDOWN
        )

        api34Cases.forEach { (androidStatus, expectedLevel) ->
            assertEquals(
                expectedLevel,
                VideoThermalMapper.mapAndroidThermalStatus(androidStatus, sdkInt = 34)
            )
        }

        val lightState = VideoThermalMapper.buildState(VideoThermalLevel.LIGHT, isSupported = true, isMonitoringActive = true)
        assertFalse(lightState.shouldWarnUser)
        assertFalse(lightState.isSevereOrAbove)
        assertFalse(lightState.shouldRecommendGracefulStop)

        val moderateState = VideoThermalMapper.buildState(VideoThermalLevel.MODERATE, isSupported = true, isMonitoringActive = true)
        assertTrue(moderateState.shouldWarnUser)
        assertFalse(moderateState.isSevereOrAbove)
        assertFalse(moderateState.shouldRecommendGracefulStop)

        val severeState = VideoThermalMapper.buildState(VideoThermalLevel.SEVERE, isSupported = true, isMonitoringActive = true)
        assertTrue(severeState.shouldWarnUser)
        assertTrue(severeState.isSevereOrAbove)
        assertFalse(severeState.shouldRecommendGracefulStop)

        listOf(
            VideoThermalLevel.CRITICAL,
            VideoThermalLevel.EMERGENCY,
            VideoThermalLevel.SHUTDOWN
        ).forEach { level ->
            val criticalState = VideoThermalMapper.buildState(level, isSupported = true, isMonitoringActive = true)
            assertTrue(criticalState.shouldWarnUser)
            assertTrue(criticalState.isSevereOrAbove)
            assertTrue(criticalState.shouldRecommendGracefulStop)
        }
    }

    // 3. Audio meter amplitude clamping & state handling tests
    @Test
    fun testAudioMeterNormalizationClampingAndCaptureStates() {
        assertEquals(0f, VideoAudioMeterCalculator.normalizeAmplitude(0.0), 0.0001f)
        assertEquals(0f, VideoAudioMeterCalculator.normalizeAmplitude(-0.5), 0.0001f)
        assertEquals(0f, VideoAudioMeterCalculator.normalizeAmplitude(Double.NaN), 0.0001f)
        assertEquals(0f, VideoAudioMeterCalculator.normalizeAmplitude(Double.POSITIVE_INFINITY), 0.0001f)
        assertEquals(0f, VideoAudioMeterCalculator.normalizeAmplitude(Double.NEGATIVE_INFINITY), 0.0001f)
        assertEquals(1f, VideoAudioMeterCalculator.normalizeAmplitude(4.2), 0.0001f)
        assertEquals(0.4f, VideoAudioMeterCalculator.normalizeAmplitude(0.4), 0.0001f)

        val activeMeter = VideoAudioMeterCalculator.evaluate(
            rawAmplitude = 0.5,
            captureState = VideoAudioCaptureState.ACTIVE,
            isRecordingActive = true
        )
        assertTrue(activeMeter.isAvailable)
        assertTrue(activeMeter.visualLevel > 0.5f)
        assertEquals(0.5f, activeMeter.amplitudeLinear, 0.001f)

        // Below noise floor clamps cleanly to 0f visual
        val quietFloor = VideoAudioMeterCalculator.evaluate(
            rawAmplitude = 0.005,
            captureState = VideoAudioCaptureState.ACTIVE,
            isRecordingActive = true
        )
        assertEquals(0f, quietFloor.visualLevel, 0.0001f)

        // Muted or silenced always renders 0 visual amplitude regardless of stray input
        val mutedMeter = VideoAudioMeterCalculator.evaluate(
            rawAmplitude = 0.9,
            captureState = VideoAudioCaptureState.MUTED,
            isRecordingActive = true
        )
        assertEquals(0f, mutedMeter.visualLevel, 0.0001f)
        assertEquals(0f, mutedMeter.amplitudeLinear, 0.0001f)
        assertTrue(mutedMeter.isAvailable)

        val silencedMeter = VideoAudioMeterCalculator.evaluate(
            rawAmplitude = 0.8,
            captureState = VideoAudioCaptureState.SOURCE_SILENCED,
            isRecordingActive = true
        )
        assertEquals(0f, silencedMeter.visualLevel, 0.0001f)
        assertTrue(silencedMeter.isAvailable)

        // CameraX AudioStats constant mappings
        assertEquals(
            VideoAudioCaptureState.ACTIVE,
            VideoAudioMeterCalculator.mapCameraXAudioState(AudioStats.AUDIO_STATE_ACTIVE, true, true)
        )
        assertEquals(
            VideoAudioCaptureState.MUTED,
            VideoAudioMeterCalculator.mapCameraXAudioState(AudioStats.AUDIO_STATE_MUTED, true, true)
        )
        assertEquals(
            VideoAudioCaptureState.SOURCE_SILENCED,
            VideoAudioMeterCalculator.mapCameraXAudioState(AudioStats.AUDIO_STATE_SOURCE_SILENCED, true, true)
        )
        assertEquals(
            VideoAudioCaptureState.DISABLED,
            VideoAudioMeterCalculator.mapCameraXAudioState(AudioStats.AUDIO_STATE_ACTIVE, false, true)
        )
        assertEquals(
            VideoAudioCaptureState.UNAVAILABLE,
            VideoAudioMeterCalculator.mapCameraXAudioState(AudioStats.AUDIO_STATE_ACTIVE, true, false)
        )
        assertEquals(
            VideoAudioCaptureState.UNAVAILABLE,
            VideoAudioMeterCalculator.mapCameraXAudioState(AudioStats.AUDIO_STATE_ENCODER_ERROR, true, true)
        )
    }

    // 4. Mirror & Auto Gallery Export defaults + preference key isolation
    @Test
    fun testVideoPreferenceKeysDistinctAndViewModelSettingsIsolatedFromPhoto() {
        val defaults = CameraVideoSettings()
        assertFalse(defaults.mirrorFrontCamera)
        assertFalse(defaults.autoExportToGallery)

        assertEquals("cam_video_mirror_front", PreferencesManager.CAM_VIDEO_MIRROR_FRONT_KEY.name)
        assertEquals("cam_video_gallery_export_enabled", PreferencesManager.CAM_VIDEO_GALLERY_EXPORT_ENABLED_KEY.name)

        val newKeys = setOf(
            PreferencesManager.CAM_VIDEO_MIRROR_FRONT_KEY.name,
            PreferencesManager.CAM_VIDEO_GALLERY_EXPORT_ENABLED_KEY.name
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
            PreferencesManager.CAM_PHOTO_QUALITY_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_MODE_KEY.name
        )
        val srKeys = setOf(
            PreferencesManager.SR_RESOLUTION_KEY.name,
            PreferencesManager.SR_FPS_KEY.name,
            PreferencesManager.SR_BITRATE_KEY.name,
            PreferencesManager.SR_AUDIO_MODE_KEY.name
        )
        assertTrue(newKeys.intersect(photoKeys).isEmpty())
        assertTrue(newKeys.intersect(srKeys).isEmpty())

        val vm = CameraStudioViewModel(preferencesManager = null, projectRepository = null, initialProjectId = null)
        assertFalse(vm.uiState.value.videoSettings.mirrorFrontCamera)
        assertFalse(vm.uiState.value.videoSettings.autoExportToGallery)

        vm.setMirrorFrontCamera(true)
        vm.setAutoExportToGallery(true)

        assertTrue(vm.uiState.value.videoSettings.mirrorFrontCamera)
        assertTrue(vm.uiState.value.videoSettings.autoExportToGallery)

        // Photo settings remain completely untouched
        assertEquals(PhotoFlashMode.AUTO, vm.uiState.value.photoSettings.flashMode)
        assertEquals(PhotoSaveDestination.PROJECT_ONLY, vm.uiState.value.photoSettings.saveDestination)
    }

    @Test
    fun testGalleryExportDedupKeyIncludesPathAndSize() {
        val temp = File.createTempFile("cam_video_dedup", ".mp4")
        temp.writeBytes(ByteArray(256))
        temp.deleteOnExit()
        val key1 = VideoGalleryExportHelper.buildDedupKey(temp)
        assertTrue(key1.contains(temp.absolutePath))
        assertTrue(key1.endsWith(":256"))
    }

    // 5. All 5 languages completeness check for all new Phase 04B strings
    @Test
    fun testPhase04BLocalizationCompleteAcrossAllFiveLanguages() {
        val phase04bKeys = listOf(
            "video_storage_low_warning",
            "video_storage_critical_warning",
            "video_storage_available",
            "video_storage_est_time",
            "video_storage_stopped_notice",
            "video_thermal_moderate_warning",
            "video_thermal_severe_warning",
            "video_thermal_stopped_notice",
            "video_audio_meter",
            "video_mic_active",
            "video_mic_muted",
            "video_audio_silenced",
            "video_audio_unavailable",
            "video_mirror_front_label",
            "video_mirror_front_note",
            "video_auto_gallery_export_label",
            "video_save_to_gallery",
            "video_gallery_export_success",
            "video_gallery_export_failed",
            "video_saved_project_and_gallery"
        )

        AppLanguage.entries.forEach { lang ->
            phase04bKeys.forEach { key ->
                val value = Strings.get(lang, key)
                assertTrue("Blank string for '$key' in ${lang.name}", value.isNotBlank())
                assertNotEquals("Missing translation for '$key' in ${lang.name}", key, value)
            }
        }
    }
}
