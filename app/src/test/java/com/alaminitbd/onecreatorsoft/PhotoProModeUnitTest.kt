package com.alaminitbd.onecreatorsoft

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.camera.*
import org.junit.Assert.*
import org.junit.Test

class PhotoProModeUnitTest {

    private fun fullManualCaps(
        lensFacing: CameraLensFacing = CameraLensFacing.BACK,
        isoLower: Int = 50,
        isoUpper: Int = 3200,
        expLowerNs: Long = 250_000L,          // 1/4000s
        expUpperNs: Long = 8_000_000_000L,    // 8s
        minFocusDiopters: Float = 10.0f,      // 10cm
        hyperfocalDiopters: Float = 0.4f,     // 2.5m
        aeLockAvailable: Boolean = true
    ): PhotoProCapabilities {
        return PhotoProCapabilityResolver.buildCapabilities(
            lensFacing = lensFacing,
            hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL,
            availableCapabilities = intArrayOf(
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE,
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR,
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING
            ),
            isoLower = isoLower,
            isoUpper = isoUpper,
            exposureNsLower = expLowerNs,
            exposureNsUpper = expUpperNs,
            minFocusDistanceDiopters = minFocusDiopters,
            hyperfocalDistanceDiopters = hyperfocalDiopters,
            availableAfModes = intArrayOf(
                CaptureRequest.CONTROL_AF_MODE_OFF,
                CaptureRequest.CONTROL_AF_MODE_AUTO,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            ),
            availableAeModes = intArrayOf(
                CaptureRequest.CONTROL_AE_MODE_OFF,
                CaptureRequest.CONTROL_AE_MODE_ON
            ),
            availableAwbModes = intArrayOf(
                CaptureRequest.CONTROL_AWB_MODE_AUTO,
                CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
                CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
                CaptureRequest.CONTROL_AWB_MODE_SHADE,
                CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT,
                CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT,
                CaptureRequest.CONTROL_AWB_MODE_WARM_FLUORESCENT,
                CaptureRequest.CONTROL_AWB_MODE_TWILIGHT
            ),
            aeLockAvailable = aeLockAvailable,
            focalLengthsMm = floatArrayOf(4.25f),
            maxDigitalZoom = 8.0f
        )
    }

    private fun limitedFixedFrontCaps(): PhotoProCapabilities {
        return PhotoProCapabilityResolver.buildCapabilities(
            lensFacing = CameraLensFacing.FRONT,
            hardwareLevelRaw = CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED,
            availableCapabilities = intArrayOf(
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE
            ),
            isoLower = 100,
            isoUpper = 800,
            exposureNsLower = 1_000_000L,
            exposureNsUpper = 100_000_000L,
            minFocusDistanceDiopters = 0f, // fixed focus
            hyperfocalDistanceDiopters = 0f,
            availableAfModes = intArrayOf(CaptureRequest.CONTROL_AF_MODE_OFF),
            availableAeModes = intArrayOf(CaptureRequest.CONTROL_AE_MODE_ON),
            availableAwbModes = intArrayOf(
                CaptureRequest.CONTROL_AWB_MODE_AUTO,
                CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
                CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
            ),
            aeLockAvailable = false,
            focalLengthsMm = floatArrayOf(2.8f),
            maxDigitalZoom = 4.0f
        )
    }

    @Test
    fun testHardwareCapabilityProbingFullVsLimitedFixedFocus() {
        val backFull = fullManualCaps()
        assertEquals(Camera2HardwareLevel.FULL, backFull.hardwareLevel)
        assertTrue(backFull.hasManualSensorCapability)
        assertTrue(backFull.hasManualPostProcessingCapability)
        assertTrue(backFull.isManualIsoSupported)
        assertTrue(backFull.isManualShutterSupported)
        assertTrue(backFull.isManualFocusSupported)
        assertTrue(backFull.isAeLockSupported)
        assertTrue(backFull.isAfLockSupported)
        assertFalse(backFull.isKelvinManualWbSupported)
        assertEquals(50..3200, backFull.isoRange)
        assertEquals(250_000L..8_000_000_000L, backFull.exposureTimeRangeNs)
        assertEquals(10.0f, backFull.minFocusDistanceDiopters, 0.001f)
        assertEquals(8, backFull.supportedWhiteBalanceModes.size)

        val frontLimited = limitedFixedFrontCaps()
        assertEquals(Camera2HardwareLevel.LIMITED, frontLimited.hardwareLevel)
        assertFalse(frontLimited.hasManualSensorCapability)
        assertFalse(frontLimited.isManualIsoSupported)
        assertFalse(frontLimited.isManualShutterSupported)
        assertFalse(frontLimited.isManualFocusSupported)
        assertFalse(frontLimited.isAeLockSupported)
        assertFalse(frontLimited.isAfLockSupported)
        assertFalse(frontLimited.isKelvinManualWbSupported)
        assertEquals(
            listOf(
                PhotoWhiteBalanceMode.AUTO,
                PhotoWhiteBalanceMode.DAYLIGHT,
                PhotoWhiteBalanceMode.TUNGSTEN
            ),
            frontLimited.supportedWhiteBalanceModes
        )
    }

    @Test
    fun testManualIsoValidationClampingAndUnsupportedFallback() {
        val fullCaps = fullManualCaps(isoLower = 100, isoUpper = 1600)

        val autoIso = PhotoProCapabilityResolver.validateIso(null, fullCaps)
        assertNull(autoIso.resolvedIso)
        assertFalse(autoIso.didFallback)

        val validIso = PhotoProCapabilityResolver.validateIso(400, fullCaps)
        assertEquals(400, validIso.resolvedIso)
        assertFalse(validIso.didFallback)
        assertNull(validIso.noticeMessage)

        val lowClamp = PhotoProCapabilityResolver.validateIso(25, fullCaps)
        assertEquals(100, lowClamp.resolvedIso)
        assertTrue(lowClamp.didFallback)
        assertNotNull(lowClamp.noticeMessage)

        val highClamp = PhotoProCapabilityResolver.validateIso(6400, fullCaps)
        assertEquals(1600, highClamp.resolvedIso)
        assertTrue(highClamp.didFallback)
        assertNotNull(highClamp.noticeMessage)

        val limitedCaps = limitedFixedFrontCaps()
        val unsupported = PhotoProCapabilityResolver.validateIso(800, limitedCaps)
        assertNull(unsupported.resolvedIso)
        assertTrue(unsupported.didFallback)
        assertNotNull(unsupported.noticeMessage)
    }

    @Test
    fun testShutterValidationPresetsFormattingAndCaptureResultConfirmation() {
        val fullCaps = fullManualCaps(expLowerNs = 500_000L, expUpperNs = 4_000_000_000L) // 1/2000s to 4s

        val presets = PhotoProCapabilityResolver.supportedShutterPresets(fullCaps)
        assertTrue(presets.contains(500_000L))
        assertTrue(presets.contains(4_000_000_000L))
        assertFalse(presets.contains(250_000L))          // faster than hardware min
        assertFalse(presets.contains(30_000_000_000L))   // slower than hardware max

        assertEquals("1/4000s", PhotoProCapabilityResolver.formatShutterSpeed(250_000L))
        assertEquals("1/1000s", PhotoProCapabilityResolver.formatShutterSpeed(1_000_000L))
        assertEquals("1/60s", PhotoProCapabilityResolver.formatShutterSpeed(16_666_667L))
        assertEquals("1s", PhotoProCapabilityResolver.formatShutterSpeed(1_000_000_000L))
        assertEquals("1.5s", PhotoProCapabilityResolver.formatShutterSpeed(1_500_000_000L))
        assertEquals("30s", PhotoProCapabilityResolver.formatShutterSpeed(30_000_000_000L))
        assertEquals("Auto", PhotoProCapabilityResolver.formatShutterSpeed(null))

        val clampedShutter = PhotoProCapabilityResolver.validateShutterNs(10_000_000_000L, fullCaps)
        assertEquals(4_000_000_000L, clampedShutter.resolvedShutterNs)
        assertTrue(clampedShutter.didFallback)

        // When only ISO is set, EV-assisted shutter companion is calculated within hardware bounds
        val isoOnlyPair = PhotoProCapabilityResolver.computeEffectiveManualExposurePair(
            manualIso = 400,
            manualShutterNs = null,
            meteredIso = 100,
            meteredShutterNs = 16_000_000L,
            capabilities = fullCaps
        )
        assertNotNull(isoOnlyPair)
        assertEquals(400, isoOnlyPair!!.iso)
        assertEquals(4_000_000L, isoOnlyPair.shutterNs)
        assertFalse(isoOnlyPair.isIsoAutoAssisted)
        assertTrue(isoOnlyPair.isShutterAutoAssisted)

        // Genuine CaptureResult confirmation checks AE_MODE_OFF AND sensor values
        assertTrue(
            PhotoProCapabilityResolver.verifyManualExposureConfirmed(
                requestedManualAe = true,
                requestedIso = 400,
                requestedShutterNs = 8_000_000L,
                observedAeMode = CaptureRequest.CONTROL_AE_MODE_OFF,
                observedIso = 400,
                observedShutterNs = 8_050_000L
            )
        )
        // Rejected when device HAL silently ignores AE_MODE_OFF
        assertFalse(
            PhotoProCapabilityResolver.verifyManualExposureConfirmed(
                requestedManualAe = true,
                requestedIso = 400,
                requestedShutterNs = 8_000_000L,
                observedAeMode = CaptureRequest.CONTROL_AE_MODE_ON,
                observedIso = 400,
                observedShutterNs = 8_000_000L
            )
        )
        // Rejected when HAL substitutes drastically different exposure
        assertFalse(
            PhotoProCapabilityResolver.verifyManualExposureConfirmed(
                requestedManualAe = true,
                requestedIso = 400,
                requestedShutterNs = 8_000_000L,
                observedAeMode = CaptureRequest.CONTROL_AE_MODE_OFF,
                observedIso = 1600,
                observedShutterNs = 33_000_000L
            )
        )
    }

    @Test
    fun testManualFocusValidationFormattingAndConfirmation() {
        val fullCaps = fullManualCaps(minFocusDiopters = 8.0f)
        val frontLimited = limitedFixedFrontCaps()

        assertEquals("AF", PhotoProCapabilityResolver.formatFocusDistance(null))
        assertEquals("∞", PhotoProCapabilityResolver.formatFocusDistance(0.0f))
        assertEquals("2.00m", PhotoProCapabilityResolver.formatFocusDistance(0.5f))
        assertEquals("13cm", PhotoProCapabilityResolver.formatFocusDistance(8.0f))

        val clamped = PhotoProCapabilityResolver.validateFocusDiopters(15.0f, fullCaps)
        assertEquals(8.0f, clamped.resolvedDiopters!!, 0.001f)
        assertTrue(clamped.didFallback)

        val fixedFallback = PhotoProCapabilityResolver.validateFocusDiopters(2.0f, frontLimited)
        assertNull(fixedFallback.resolvedDiopters)
        assertTrue(fixedFallback.didFallback)
        assertNotNull(fixedFallback.noticeMessage)

        assertTrue(
            PhotoProCapabilityResolver.verifyManualFocusConfirmed(
                requestedManualFocus = true,
                requestedDiopters = 2.5f,
                observedAfMode = CaptureRequest.CONTROL_AF_MODE_OFF,
                observedFocusDiopters = 2.48f
            )
        )
        assertFalse(
            PhotoProCapabilityResolver.verifyManualFocusConfirmed(
                requestedManualFocus = true,
                requestedDiopters = 2.5f,
                observedAfMode = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE,
                observedFocusDiopters = 2.5f
            )
        )
    }

    @Test
    fun testWhiteBalanceDetectionFallbackAndKelvinHonesty() {
        val frontLimited = limitedFixedFrontCaps()
        assertFalse(frontLimited.isKelvinManualWbSupported)

        val validDaylight = PhotoProCapabilityResolver.validateWhiteBalance(
            PhotoWhiteBalanceMode.DAYLIGHT,
            frontLimited
        )
        assertEquals(PhotoWhiteBalanceMode.DAYLIGHT, validDaylight.resolvedMode)
        assertFalse(validDaylight.didFallback)

        val unsupportedShade = PhotoProCapabilityResolver.validateWhiteBalance(
            PhotoWhiteBalanceMode.SHADE,
            frontLimited
        )
        assertEquals(PhotoWhiteBalanceMode.AUTO, unsupportedShade.resolvedMode)
        assertTrue(unsupportedShade.didFallback)
        assertNotNull(unsupportedShade.noticeMessage)
    }

    @Test
    fun testLensFlipRevalidationAndAeAfLockMutualExclusion() {
        val backCaps = fullManualCaps()
        val frontCaps = limitedFixedFrontCaps()

        // Pro settings configured on back camera
        val backSettings = PhotoProSettings(
            controlMode = PhotoControlMode.PRO,
            manualIso = 800,
            manualShutterNs = 8_000_000L,
            manualFocusDiopters = 3.0f,
            whiteBalance = PhotoWhiteBalanceMode.TWILIGHT,
            aeLocked = true, // cannot remain locked if manual AE is active
            afLocked = true  // cannot remain locked if manual focus is active
        )

        val revalBack = PhotoProCapabilityResolver.validateProSettingsForCamera(backSettings, backCaps)
        assertEquals(800, revalBack.validatedSettings.manualIso)
        assertEquals(8_000_000L, revalBack.validatedSettings.manualShutterNs)
        assertEquals(3.0f, revalBack.validatedSettings.manualFocusDiopters!!, 0.001f)
        assertEquals(PhotoWhiteBalanceMode.TWILIGHT, revalBack.validatedSettings.whiteBalance)
        assertFalse(revalBack.validatedSettings.aeLocked)
        assertFalse(revalBack.validatedSettings.afLocked)

        // Flip to fixed-focus LIMITED front camera -> unsupported manual controls safely clear with notices
        val revalFront = PhotoProCapabilityResolver.validateProSettingsForCamera(backSettings, frontCaps)
        assertEquals(PhotoControlMode.PRO, revalFront.validatedSettings.controlMode)
        assertNull(revalFront.validatedSettings.manualIso)
        assertNull(revalFront.validatedSettings.manualShutterNs)
        assertNull(revalFront.validatedSettings.manualFocusDiopters)
        assertEquals(PhotoWhiteBalanceMode.AUTO, revalFront.validatedSettings.whiteBalance)
        assertFalse(revalFront.validatedSettings.aeLocked)
        assertFalse(revalFront.validatedSettings.afLocked)
        assertTrue(revalFront.notices.isNotEmpty())
    }

    @Test
    fun testDataStoreProKeysDistinctAndViewModelSettingsIsolated() {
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
        val proKeys = setOf(
            PreferencesManager.CAM_PHOTO_PRO_MODE_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_ISO_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_SHUTTER_NS_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_FOCUS_DIOPTERS_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_WB_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_AE_LOCK_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_AF_LOCK_KEY.name
        )

        assertEquals(7, proKeys.size)
        assertTrue(proKeys.all { it.startsWith("cam_photo_pro_") })
        assertTrue(proKeys.intersect(videoKeys).isEmpty())
        assertTrue(proKeys.intersect(photoKeys).isEmpty())

        val vm = CameraStudioViewModel(preferencesManager = null, projectRepository = null, initialProjectId = null)
        assertEquals(PhotoControlMode.AUTO, vm.uiState.value.proSettings.controlMode)

        vm.updateProSettings {
            it.copy(
                controlMode = PhotoControlMode.PRO,
                manualIso = 400,
                manualShutterNs = 4_000_000L,
                manualFocusDiopters = 1.5f,
                whiteBalance = PhotoWhiteBalanceMode.DAYLIGHT,
                aeLocked = false,
                afLocked = false
            )
        }

        val state = vm.uiState.value
        assertEquals(PhotoControlMode.PRO, state.proSettings.controlMode)
        assertEquals(400, state.proSettings.manualIso)
        // Video & Auto Photo preferences stay completely untouched
        assertEquals(WhiteBalanceMode.AUTO, state.videoSettings.whiteBalance)
        assertEquals(PhotoFlashMode.AUTO, state.photoSettings.flashMode)
    }

    @Test
    fun testPhotoProLocalizationAcrossAllFiveLanguages() {
        val proKeys = listOf(
            "wb_auto",
            "wb_daylight",
            "wb_cloudy",
            "wb_shade",
            "wb_tungsten",
            "wb_fluorescent",
            "wb_warm_fluorescent",
            "wb_twilight",
            "pro_mode_auto",
            "pro_mode_pro",
            "pro_iso",
            "pro_shutter",
            "pro_focus",
            "pro_wb",
            "pro_ae_lock",
            "pro_af_lock",
            "pro_reset_auto",
            "pro_manual_confirmed",
            "pro_manual_unconfirmed",
            "pro_kelvin_unsupported",
            "pro_fixed_focus",
            "pro_sensor_manual_unavailable",
            "pro_auto_label",
            "pro_hardware_level"
        )

        AppLanguage.entries.forEach { lang ->
            proKeys.forEach { key ->
                val translated = Strings.get(lang, key)
                assertTrue("Blank translation for '$key' in ${lang.name}", translated.isNotBlank())
                assertNotEquals("Missing translation for '$key' in ${lang.name}", key, translated)
            }
        }
    }
}
