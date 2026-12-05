package com.alaminitbd.onecreatorsoft.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID

val Context.dataStore by preferencesDataStore(name = "one_creator_prefs")

class PreferencesManager(private val context: Context) {
    companion object {
        val LANGUAGE_KEY = stringPreferencesKey("app_language")
        val THEME_MODE_KEY = stringPreferencesKey("theme_mode") // 'dark', 'light', 'system'
        val UI_SCALE_KEY = floatPreferencesKey("ui_scale") // 0.9f, 1.0f, 1.15f, 1.30f
        val ORIENTATION_KEY = stringPreferencesKey("orientation") // 'auto', 'portrait', 'landscape'
        val DEVICE_ID_KEY = stringPreferencesKey("device_id")
        val FIRST_LAUNCH_DONE_KEY = booleanPreferencesKey("first_launch_done")
        val NOTIFICATIONS_ENABLED_KEY = booleanPreferencesKey("notifications_enabled")
        val SR_RESOLUTION_KEY = stringPreferencesKey("sr_resolution")
        val SR_FPS_KEY = stringPreferencesKey("sr_fps")
        val SR_BITRATE_KEY = stringPreferencesKey("sr_bitrate")
        val SR_AUDIO_MODE_KEY = stringPreferencesKey("sr_audio_mode")
        val SR_ORIENTATION_KEY = stringPreferencesKey("sr_orientation")
        val SR_COUNTDOWN_KEY = stringPreferencesKey("sr_countdown")
        val SR_INTERNAL_GAIN_KEY = intPreferencesKey("sr_internal_gain_pct")
        val SR_MIC_GAIN_KEY = intPreferencesKey("sr_mic_gain_pct")
        val CAM_LENS_FACING_KEY = stringPreferencesKey("cam_lens_facing")
        val CAM_QUALITY_KEY = stringPreferencesKey("cam_quality")
        val CAM_FPS_KEY = stringPreferencesKey("cam_fps")
        val CAM_WB_KEY = stringPreferencesKey("cam_white_balance")
        val CAM_FRAMING_GUIDE_KEY = stringPreferencesKey("cam_framing_guide")
        val CAM_SHOW_GRID_KEY = booleanPreferencesKey("cam_show_grid")
        val CAM_AUDIO_ENABLED_KEY = booleanPreferencesKey("cam_audio_enabled")
        val CAM_VIDEO_MIRROR_FRONT_KEY = booleanPreferencesKey("cam_video_mirror_front")
        val CAM_VIDEO_GALLERY_EXPORT_ENABLED_KEY = booleanPreferencesKey("cam_video_gallery_export_enabled")
        val CAM_VIDEO_STABILIZATION_MODE_KEY = stringPreferencesKey("cam_video_stabilization_mode")
        val CAM_PHOTO_LENS_FACING_KEY = stringPreferencesKey("cam_photo_lens_facing")
        val CAM_PHOTO_RESOLUTION_KEY = stringPreferencesKey("cam_photo_resolution")
        val CAM_PHOTO_ASPECT_RATIO_KEY = stringPreferencesKey("cam_photo_aspect_ratio")
        val CAM_PHOTO_FLASH_MODE_KEY = stringPreferencesKey("cam_photo_flash_mode")
        val CAM_PHOTO_TIMER_KEY = stringPreferencesKey("cam_photo_timer")
        val CAM_PHOTO_SHOW_GRID_KEY = booleanPreferencesKey("cam_photo_show_grid")
        val CAM_PHOTO_FRAMING_GUIDE_KEY = stringPreferencesKey("cam_photo_framing_guide")
        val CAM_PHOTO_SAVE_DEST_KEY = stringPreferencesKey("cam_photo_save_dest")
        val CAM_PHOTO_QUALITY_KEY = stringPreferencesKey("cam_photo_quality")
        val CAM_PHOTO_PRO_MODE_KEY = stringPreferencesKey("cam_photo_pro_mode")
        val CAM_PHOTO_PRO_ISO_KEY = intPreferencesKey("cam_photo_pro_iso")
        val CAM_PHOTO_PRO_SHUTTER_NS_KEY = longPreferencesKey("cam_photo_pro_shutter_ns")
        val CAM_PHOTO_PRO_FOCUS_DIOPTERS_KEY = floatPreferencesKey("cam_photo_pro_focus_diopters")
        val CAM_PHOTO_PRO_WB_KEY = stringPreferencesKey("cam_photo_pro_wb")
        val CAM_PHOTO_PRO_AE_LOCK_KEY = booleanPreferencesKey("cam_photo_pro_ae_lock")
        val CAM_PHOTO_PRO_AF_LOCK_KEY = booleanPreferencesKey("cam_photo_pro_af_lock")

        // Isolated Video Pro preference keys (Camera Studio Video Mode only)
        val CAM_VIDEO_PRO_MODE_KEY = stringPreferencesKey("cam_video_pro_mode")
        val CAM_VIDEO_PRO_ISO_KEY = intPreferencesKey("cam_video_pro_iso")
        val CAM_VIDEO_PRO_SHUTTER_NS_KEY = longPreferencesKey("cam_video_pro_shutter_ns")
        val CAM_VIDEO_PRO_FOCUS_DIOPTERS_KEY = floatPreferencesKey("cam_video_pro_focus_diopters")
        val CAM_VIDEO_PRO_WB_KEY = stringPreferencesKey("cam_video_pro_wb")
        val CAM_VIDEO_PRO_AE_LOCK_KEY = booleanPreferencesKey("cam_video_pro_ae_lock")
        val CAM_VIDEO_PRO_AF_LOCK_KEY = booleanPreferencesKey("cam_video_pro_af_lock")

        fun sanitizeVideoProSettings(
            settings: com.alaminitbd.onecreatorsoft.camera.VideoProSettings
        ): com.alaminitbd.onecreatorsoft.camera.VideoProSettings {
            val safeIso = settings.manualIso?.takeIf { it > 0 }
            val safeShutter = settings.manualShutterNs?.takeIf { it > 0L }
            val safeFocus = settings.manualFocusDiopters?.takeIf { it.isFinite() && it >= 0f }
            if (settings.controlMode == com.alaminitbd.onecreatorsoft.camera.VideoControlMode.AUTO) {
                return com.alaminitbd.onecreatorsoft.camera.VideoProSettings(
                    controlMode = com.alaminitbd.onecreatorsoft.camera.VideoControlMode.AUTO,
                    manualIso = null,
                    manualShutterNs = null,
                    manualFocusDiopters = null,
                    whiteBalance = settings.whiteBalance,
                    aeLocked = false,
                    afLocked = false
                )
            }
            val manualAeActive = safeIso != null || safeShutter != null
            val manualFocusActive = safeFocus != null
            return com.alaminitbd.onecreatorsoft.camera.VideoProSettings(
                controlMode = com.alaminitbd.onecreatorsoft.camera.VideoControlMode.PRO,
                manualIso = safeIso,
                manualShutterNs = safeShutter,
                manualFocusDiopters = safeFocus,
                whiteBalance = settings.whiteBalance,
                aeLocked = !manualAeActive && settings.aeLocked,
                afLocked = !manualFocusActive && settings.afLocked
            )
        }

        fun parseVideoProSettingsFromPreferences(
            prefs: Preferences
        ): com.alaminitbd.onecreatorsoft.camera.VideoProSettings {
            val mode = com.alaminitbd.onecreatorsoft.camera.VideoControlMode.fromName(
                prefs[CAM_VIDEO_PRO_MODE_KEY]
            )
            val wb = com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode.fromName(
                prefs[CAM_VIDEO_PRO_WB_KEY]
            )
            return sanitizeVideoProSettings(
                com.alaminitbd.onecreatorsoft.camera.VideoProSettings(
                    controlMode = mode,
                    manualIso = prefs[CAM_VIDEO_PRO_ISO_KEY],
                    manualShutterNs = prefs[CAM_VIDEO_PRO_SHUTTER_NS_KEY],
                    manualFocusDiopters = prefs[CAM_VIDEO_PRO_FOCUS_DIOPTERS_KEY],
                    whiteBalance = wb,
                    aeLocked = prefs[CAM_VIDEO_PRO_AE_LOCK_KEY] ?: false,
                    afLocked = prefs[CAM_VIDEO_PRO_AF_LOCK_KEY] ?: false
                )
            )
        }
    }

    val firstLaunchDoneFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[FIRST_LAUNCH_DONE_KEY] ?: false
    }

    suspend fun setFirstLaunchDone() {
        context.dataStore.edit { prefs -> prefs[FIRST_LAUNCH_DONE_KEY] = true }
    }

    val notificationsEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[NOTIFICATIONS_ENABLED_KEY] ?: true
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[NOTIFICATIONS_ENABLED_KEY] = enabled }
    }

    val languageFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[LANGUAGE_KEY] ?: "bn"
    }

    val themeModeFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[THEME_MODE_KEY] ?: "dark"
    }

    val uiScaleFlow: Flow<Float> = context.dataStore.data.map { prefs ->
        prefs[UI_SCALE_KEY] ?: 1.0f
    }

    val orientationFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[ORIENTATION_KEY] ?: "auto"
    }

    val deviceIdFlow: Flow<String> = context.dataStore.data.map { prefs ->
        var id = prefs[DEVICE_ID_KEY]
        if (id.isNullOrBlank()) {
            id = UUID.randomUUID().toString()
        }
        id
    }

    val screenRecorderSettingsFlow: Flow<com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordSettings> =
        context.dataStore.data.map { prefs ->
            val defaults = com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordSettings()
            com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordSettings(
                resolution = prefs[SR_RESOLUTION_KEY]?.let {
                    com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordResolution.fromId(it)
                } ?: defaults.resolution,
                fps = prefs[SR_FPS_KEY]?.let {
                    com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordFps.fromId(it)
                } ?: defaults.fps,
                bitrate = prefs[SR_BITRATE_KEY]?.let {
                    com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordBitrate.fromId(it)
                } ?: defaults.bitrate,
                audioMode = prefs[SR_AUDIO_MODE_KEY]?.let {
                    com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordAudioMode.fromName(it)
                } ?: defaults.audioMode,
                orientation = prefs[SR_ORIENTATION_KEY]?.let {
                    com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordOrientation.fromId(it)
                } ?: defaults.orientation,
                countdown = prefs[SR_COUNTDOWN_KEY]?.let {
                    com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordCountdown.fromId(it)
                } ?: defaults.countdown,
                internalGainPercent = (prefs[SR_INTERNAL_GAIN_KEY] ?: defaults.internalGainPercent).coerceIn(0, 100),
                micGainPercent = (prefs[SR_MIC_GAIN_KEY] ?: defaults.micGainPercent).coerceIn(0, 100)
            )
        }

    suspend fun updateScreenRecorderSettings(
        settings: com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordSettings
    ) {
        context.dataStore.edit { prefs ->
            prefs[SR_RESOLUTION_KEY] = settings.resolution.id
            prefs[SR_FPS_KEY] = settings.fps.id
            prefs[SR_BITRATE_KEY] = settings.bitrate.id
            prefs[SR_AUDIO_MODE_KEY] = settings.audioMode.name
            prefs[SR_ORIENTATION_KEY] = settings.orientation.id
            prefs[SR_COUNTDOWN_KEY] = settings.countdown.id
            prefs[SR_INTERNAL_GAIN_KEY] = settings.sanitizedInternalGainPercent
            prefs[SR_MIC_GAIN_KEY] = settings.sanitizedMicGainPercent
        }
    }

    val cameraVideoSettingsFlow: Flow<com.alaminitbd.onecreatorsoft.ui.camera.CameraVideoSettings> =
        context.dataStore.data.map { prefs ->
            val defaults = com.alaminitbd.onecreatorsoft.ui.camera.CameraVideoSettings()
            val lens = prefs[CAM_LENS_FACING_KEY]?.let { raw ->
                com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing.entries.firstOrNull { it.name == raw }
            } ?: defaults.lensFacing
            val quality = prefs[CAM_QUALITY_KEY]?.let { raw ->
                com.alaminitbd.onecreatorsoft.ui.camera.CameraQuality.fromQualityString(raw)
            } ?: defaults.quality
            val fps = prefs[CAM_FPS_KEY]?.let { raw ->
                com.alaminitbd.onecreatorsoft.ui.camera.FrameRate.entries.firstOrNull { it.name == raw }
            } ?: defaults.frameRate
            val wb = prefs[CAM_WB_KEY]?.let { raw ->
                com.alaminitbd.onecreatorsoft.ui.camera.WhiteBalanceMode.entries.firstOrNull { it.name == raw }
            } ?: defaults.whiteBalance
            val guide = prefs[CAM_FRAMING_GUIDE_KEY]?.let { raw ->
                com.alaminitbd.onecreatorsoft.ui.camera.FramingGuide.entries.firstOrNull { it.name == raw }
            } ?: defaults.framingGuide

            val stabilization = com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType.fromName(
                prefs[CAM_VIDEO_STABILIZATION_MODE_KEY]
            )

            com.alaminitbd.onecreatorsoft.ui.camera.CameraVideoSettings(
                lensFacing = lens,
                quality = quality,
                frameRate = fps,
                whiteBalance = wb,
                framingGuide = guide,
                showGrid = prefs[CAM_SHOW_GRID_KEY] ?: defaults.showGrid,
                isAudioEnabled = prefs[CAM_AUDIO_ENABLED_KEY] ?: defaults.isAudioEnabled,
                mirrorFrontCamera = prefs[CAM_VIDEO_MIRROR_FRONT_KEY] ?: defaults.mirrorFrontCamera,
                autoExportToGallery = prefs[CAM_VIDEO_GALLERY_EXPORT_ENABLED_KEY] ?: defaults.autoExportToGallery,
                stabilizationType = stabilization
            )
        }

    suspend fun updateCameraVideoSettings(
        settings: com.alaminitbd.onecreatorsoft.ui.camera.CameraVideoSettings
    ) {
        context.dataStore.edit { prefs ->
            prefs[CAM_LENS_FACING_KEY] = settings.lensFacing.name
            prefs[CAM_QUALITY_KEY] = settings.quality.name
            prefs[CAM_FPS_KEY] = settings.frameRate.name
            prefs[CAM_WB_KEY] = settings.whiteBalance.name
            prefs[CAM_FRAMING_GUIDE_KEY] = settings.framingGuide.name
            prefs[CAM_SHOW_GRID_KEY] = settings.showGrid
            prefs[CAM_AUDIO_ENABLED_KEY] = settings.isAudioEnabled
            prefs[CAM_VIDEO_MIRROR_FRONT_KEY] = settings.mirrorFrontCamera
            prefs[CAM_VIDEO_GALLERY_EXPORT_ENABLED_KEY] = settings.autoExportToGallery
            prefs[CAM_VIDEO_STABILIZATION_MODE_KEY] = settings.stabilizationType.name
        }
    }

    val cameraPhotoSettingsFlow: Flow<com.alaminitbd.onecreatorsoft.ui.camera.CameraPhotoSettings> =
        context.dataStore.data.map { prefs ->
            val defaults = com.alaminitbd.onecreatorsoft.ui.camera.CameraPhotoSettings()
            val lens = prefs[CAM_PHOTO_LENS_FACING_KEY]?.let { raw ->
                com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing.entries.firstOrNull { it.name == raw }
            } ?: defaults.lensFacing
            val aspect = com.alaminitbd.onecreatorsoft.ui.camera.PhotoAspectRatio.fromName(prefs[CAM_PHOTO_ASPECT_RATIO_KEY])
            val flash = com.alaminitbd.onecreatorsoft.ui.camera.PhotoFlashMode.fromName(prefs[CAM_PHOTO_FLASH_MODE_KEY])
            val timer = com.alaminitbd.onecreatorsoft.ui.camera.PhotoTimerOption.fromName(prefs[CAM_PHOTO_TIMER_KEY])
            val guide = prefs[CAM_PHOTO_FRAMING_GUIDE_KEY]?.let { raw ->
                com.alaminitbd.onecreatorsoft.ui.camera.FramingGuide.entries.firstOrNull { it.name == raw }
            } ?: defaults.framingGuide
            val saveDest = com.alaminitbd.onecreatorsoft.ui.camera.PhotoSaveDestination.fromName(prefs[CAM_PHOTO_SAVE_DEST_KEY])
            val quality = com.alaminitbd.onecreatorsoft.ui.camera.PhotoCaptureQuality.fromName(prefs[CAM_PHOTO_QUALITY_KEY])

            com.alaminitbd.onecreatorsoft.ui.camera.CameraPhotoSettings(
                lensFacing = lens,
                resolutionKey = prefs[CAM_PHOTO_RESOLUTION_KEY] ?: defaults.resolutionKey,
                aspectRatio = aspect,
                flashMode = flash,
                timer = timer,
                showGrid = prefs[CAM_PHOTO_SHOW_GRID_KEY] ?: defaults.showGrid,
                framingGuide = guide,
                saveDestination = saveDest,
                captureQuality = quality,
                outputFormat = com.alaminitbd.onecreatorsoft.ui.camera.PhotoOutputFormat.JPEG
            )
        }

    suspend fun updateCameraPhotoSettings(
        settings: com.alaminitbd.onecreatorsoft.ui.camera.CameraPhotoSettings
    ) {
        context.dataStore.edit { prefs ->
            prefs[CAM_PHOTO_LENS_FACING_KEY] = settings.lensFacing.name
            prefs[CAM_PHOTO_RESOLUTION_KEY] = settings.resolutionKey
            prefs[CAM_PHOTO_ASPECT_RATIO_KEY] = settings.aspectRatio.name
            prefs[CAM_PHOTO_FLASH_MODE_KEY] = settings.flashMode.name
            prefs[CAM_PHOTO_TIMER_KEY] = settings.timer.name
            prefs[CAM_PHOTO_SHOW_GRID_KEY] = settings.showGrid
            prefs[CAM_PHOTO_FRAMING_GUIDE_KEY] = settings.framingGuide.name
            prefs[CAM_PHOTO_SAVE_DEST_KEY] = settings.saveDestination.name
            prefs[CAM_PHOTO_QUALITY_KEY] = settings.captureQuality.name
        }
    }

    val cameraPhotoProSettingsFlow: Flow<com.alaminitbd.onecreatorsoft.ui.camera.PhotoProSettings> =
        context.dataStore.data.map { prefs ->
            com.alaminitbd.onecreatorsoft.ui.camera.PhotoProSettings(
                controlMode = com.alaminitbd.onecreatorsoft.ui.camera.PhotoControlMode.fromName(prefs[CAM_PHOTO_PRO_MODE_KEY]),
                manualIso = prefs[CAM_PHOTO_PRO_ISO_KEY],
                manualShutterNs = prefs[CAM_PHOTO_PRO_SHUTTER_NS_KEY],
                manualFocusDiopters = prefs[CAM_PHOTO_PRO_FOCUS_DIOPTERS_KEY],
                whiteBalance = com.alaminitbd.onecreatorsoft.ui.camera.PhotoWhiteBalanceMode.fromName(prefs[CAM_PHOTO_PRO_WB_KEY]),
                aeLocked = prefs[CAM_PHOTO_PRO_AE_LOCK_KEY] ?: false,
                afLocked = prefs[CAM_PHOTO_PRO_AF_LOCK_KEY] ?: false
            )
        }

    suspend fun updateCameraPhotoProSettings(
        settings: com.alaminitbd.onecreatorsoft.ui.camera.PhotoProSettings
    ) {
        context.dataStore.edit { prefs ->
            prefs[CAM_PHOTO_PRO_MODE_KEY] = settings.controlMode.name
            if (settings.manualIso != null) {
                prefs[CAM_PHOTO_PRO_ISO_KEY] = settings.manualIso
            } else {
                prefs.remove(CAM_PHOTO_PRO_ISO_KEY)
            }
            if (settings.manualShutterNs != null) {
                prefs[CAM_PHOTO_PRO_SHUTTER_NS_KEY] = settings.manualShutterNs
            } else {
                prefs.remove(CAM_PHOTO_PRO_SHUTTER_NS_KEY)
            }
            if (settings.manualFocusDiopters != null) {
                prefs[CAM_PHOTO_PRO_FOCUS_DIOPTERS_KEY] = settings.manualFocusDiopters
            } else {
                prefs.remove(CAM_PHOTO_PRO_FOCUS_DIOPTERS_KEY)
            }
            prefs[CAM_PHOTO_PRO_WB_KEY] = settings.whiteBalance.name
            prefs[CAM_PHOTO_PRO_AE_LOCK_KEY] = settings.aeLocked
            prefs[CAM_PHOTO_PRO_AF_LOCK_KEY] = settings.afLocked
        }
    }

    val cameraVideoProSettingsFlow: Flow<com.alaminitbd.onecreatorsoft.camera.VideoProSettings> =
        context.dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
                parseVideoProSettingsFromPreferences(prefs)
            }

    suspend fun updateCameraVideoProSettings(
        settings: com.alaminitbd.onecreatorsoft.camera.VideoProSettings
    ) {
        val sanitized = sanitizeVideoProSettings(settings)
        context.dataStore.edit { prefs ->
            prefs[CAM_VIDEO_PRO_MODE_KEY] = sanitized.controlMode.name
            if (sanitized.manualIso != null) {
                prefs[CAM_VIDEO_PRO_ISO_KEY] = sanitized.manualIso
            } else {
                prefs.remove(CAM_VIDEO_PRO_ISO_KEY)
            }
            if (sanitized.manualShutterNs != null) {
                prefs[CAM_VIDEO_PRO_SHUTTER_NS_KEY] = sanitized.manualShutterNs
            } else {
                prefs.remove(CAM_VIDEO_PRO_SHUTTER_NS_KEY)
            }
            if (sanitized.manualFocusDiopters != null) {
                prefs[CAM_VIDEO_PRO_FOCUS_DIOPTERS_KEY] = sanitized.manualFocusDiopters
            } else {
                prefs.remove(CAM_VIDEO_PRO_FOCUS_DIOPTERS_KEY)
            }
            prefs[CAM_VIDEO_PRO_WB_KEY] = sanitized.whiteBalance.name
            prefs[CAM_VIDEO_PRO_AE_LOCK_KEY] = sanitized.aeLocked
            prefs[CAM_VIDEO_PRO_AF_LOCK_KEY] = sanitized.afLocked
        }
    }

    suspend fun resetCameraVideoProSettings() {
        updateCameraVideoProSettings(com.alaminitbd.onecreatorsoft.camera.VideoProSettings())
    }

    suspend fun setLanguage(lang: String) {
        context.dataStore.edit { prefs -> prefs[LANGUAGE_KEY] = lang }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { prefs -> prefs[THEME_MODE_KEY] = mode }
    }

    suspend fun setUiScale(scale: Float) {
        context.dataStore.edit { prefs -> prefs[UI_SCALE_KEY] = scale }
    }

    suspend fun setOrientation(orientation: String) {
        context.dataStore.edit { prefs -> prefs[ORIENTATION_KEY] = orientation }
    }

    suspend fun getOrCreateDeviceId(): String {
        var deviceId = ""
        context.dataStore.edit { prefs ->
            var id = prefs[DEVICE_ID_KEY]
            if (id.isNullOrBlank()) {
                id = UUID.randomUUID().toString()
                prefs[DEVICE_ID_KEY] = id
            }
            deviceId = id
        }
        return deviceId
    }
}
