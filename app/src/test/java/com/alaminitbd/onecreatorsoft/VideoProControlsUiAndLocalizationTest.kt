package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.camera.VideoCaptureMetadata
import com.alaminitbd.onecreatorsoft.camera.VideoControlMode
import com.alaminitbd.onecreatorsoft.camera.VideoProCapabilities
import com.alaminitbd.onecreatorsoft.camera.VideoProControlState
import com.alaminitbd.onecreatorsoft.camera.VideoProControlStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProSettings
import com.alaminitbd.onecreatorsoft.camera.VideoProSupportStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetryConfirmStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetrySnapshot
import com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationState
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationStatus
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.data.ProjectRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.camera.Camera2HardwareLevel
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.CameraStudioViewModel
import com.alaminitbd.onecreatorsoft.ui.camera.FrameRate
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoAutoProModeTogglePill
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoControlMode
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoProCapabilities
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoProControlsPanel
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoProSettings
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoSensorTelemetry
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoTelemetryHudStrip
import com.alaminitbd.onecreatorsoft.ui.camera.VideoAutoProModeTogglePill
import com.alaminitbd.onecreatorsoft.ui.camera.VideoProControlsPanel
import com.alaminitbd.onecreatorsoft.ui.camera.VideoProDrawerTab
import com.alaminitbd.onecreatorsoft.ui.camera.VideoProLiveTelemetryHudStrip
import com.alaminitbd.onecreatorsoft.ui.camera.VideoProUiState
import com.alaminitbd.onecreatorsoft.ui.theme.OneCreatorSoftTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoProControlsUiAndLocalizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val videoProLocalizationKeys = listOf(
        "pro_mode_auto",
        "pro_mode_pro",
        "pro_iso",
        "pro_shutter",
        "pro_focus",
        "pro_wb",
        "pro_ae_lock",
        "pro_af_lock",
        "pro_reset_auto",
        "pro_auto_label",
        "pro_hardware_level",
        "pro_kelvin_unsupported",
        "pro_fixed_focus",
        "pro_sensor_manual_unavailable",
        "wb_auto",
        "wb_daylight",
        "wb_cloudy",
        "wb_tungsten",
        "wb_fluorescent",
        "wb_shade",
        "wb_warm_fluorescent",
        "wb_twilight",
        "unsupported",
        "cancel",
        "dismiss",
        "video_pro_title",
        "video_pro_lens_back",
        "video_pro_lens_front",
        "video_pro_probing_caps",
        "video_pro_probe_ready",
        "video_pro_probe_failed",
        "video_pro_no_controls_supported",
        "video_pro_status_confirmed",
        "video_pro_status_pending",
        "video_pro_status_mismatch",
        "video_pro_status_auto",
        "video_pro_status_unknown",
        "video_pro_fps_shutter_ceiling",
        "video_pro_requested_label",
        "video_pro_effective_label",
        "video_pro_confirmed_label",
        "video_pro_auto_assisted_companion",
        "video_pro_manual_focus_unsupported",
        "video_pro_tap_focus_manual_hint",
        "video_pro_tap_focus_aflock_hint",
        "video_pro_ae_lock_disabled_manual",
        "video_pro_af_lock_disabled_manual",
        "video_pro_ae_lock_unsupported",
        "video_pro_af_lock_unsupported",
        "video_pro_wb_auto_only",
        "video_pro_fallback_auto_banner",
        "video_pro_partial_fallback_banner",
        "video_pro_reset_confirm_title",
        "video_pro_reset_confirm_message",
        "video_pro_reset_confirm_cta",
        "video_pro_close_panel",
        "video_pro_open_panel",
        "video_pro_hud_ae",
        "video_pro_hud_af",
        "video_pro_hud_awb",
        "video_pro_hud_stab",
        "video_pro_min_focus_label",
        "video_pro_infinity_label",
        "video_pro_near_label"
    )

    private fun fullCapabilities(activeFps: Int = 30): VideoProCapabilities {
        val maxFpsNs = 1_000_000_000L / activeFps.toLong()
        return VideoProCapabilities(
            lensFacing = CameraLensFacing.BACK,
            cameraId = "0",
            hardwareLevel = Camera2HardwareLevel.FULL,
            probeSucceeded = true,
            hasManualSensorCapability = true,
            isoSupport = VideoProSupportStatus.SUPPORTED,
            isoRange = 100..3200,
            shutterSupport = VideoProSupportStatus.SUPPORTED,
            hardwareExposureTimeRangeNs = 125_000L..100_000_000L,
            activeFrameRateFps = activeFps,
            maxExposureTimeForFpsNs = maxFpsNs,
            effectiveExposureTimeRangeNs = 125_000L..maxFpsNs,
            supportedShutterPresetsNs = listOf(1_000_000L, 8_000_000L, 16_666_666L).filter { it <= maxFpsNs },
            manualFocusSupport = VideoProSupportStatus.SUPPORTED,
            isFixedFocus = false,
            minFocusDistanceDiopters = 10.0f,
            hyperfocalDistanceDiopters = 0.25f,
            whiteBalanceSupport = VideoProSupportStatus.SUPPORTED,
            availableAwbModes = setOf(
                CaptureRequest.CONTROL_AWB_MODE_AUTO,
                CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
                CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT,
                CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT
            ),
            supportedWhiteBalanceModes = listOf(
                VideoProWhiteBalanceMode.AUTO,
                VideoProWhiteBalanceMode.DAYLIGHT,
                VideoProWhiteBalanceMode.CLOUDY,
                VideoProWhiteBalanceMode.INCANDESCENT
            ),
            aeLockSupport = VideoProSupportStatus.SUPPORTED,
            afLockSupport = VideoProSupportStatus.SUPPORTED
        )
    }

    private fun unsupportedLegacyCapabilities(): VideoProCapabilities = VideoProCapabilities(
        lensFacing = CameraLensFacing.FRONT,
        cameraId = "1",
        hardwareLevel = Camera2HardwareLevel.LEGACY,
        probeSucceeded = true,
        hasManualSensorCapability = false,
        isoSupport = VideoProSupportStatus.UNSUPPORTED,
        isoRange = null,
        shutterSupport = VideoProSupportStatus.UNSUPPORTED,
        effectiveExposureTimeRangeNs = null,
        supportedShutterPresetsNs = emptyList(),
        manualFocusSupport = VideoProSupportStatus.UNSUPPORTED,
        isFixedFocus = true,
        minFocusDistanceDiopters = 0f,
        whiteBalanceSupport = VideoProSupportStatus.UNSUPPORTED,
        supportedWhiteBalanceModes = listOf(VideoProWhiteBalanceMode.AUTO),
        aeLockSupport = VideoProSupportStatus.UNSUPPORTED,
        afLockSupport = VideoProSupportStatus.UNSUPPORTED
    )

    private fun stabilizationActive(): VideoStabilizationState = VideoStabilizationState(
        selectedType = VideoStabilizationType.ELECTRONIC,
        effectiveStatus = VideoStabilizationStatus.CONFIRMED
    )

    @Test
    fun allVideoProLocalizationKeysCompleteInAllFiveLanguagesAndRtlFlagsValid() {
        assertTrue(AppLanguage.ARABIC.isRtl)
        assertTrue(AppLanguage.URDU.isRtl)
        assertFalse(AppLanguage.ENGLISH.isRtl)
        assertFalse(AppLanguage.BANGLA.isRtl)
        assertFalse(AppLanguage.HINDI.isRtl)

        for (lang in AppLanguage.entries) {
            for (key in videoProLocalizationKeys) {
                val value = Strings.get(lang, key)
                assertTrue("Blank localization for '$key' in $lang", value.isNotBlank())
                assertNotEquals("Fallback key returned for '$key' in $lang", key, value)
            }
        }
    }

    @Test
    fun autoProModeTogglePillSwitchesBetweenAutoAndProAndTogglesPanel() {
        var mode by mutableStateOf(VideoControlMode.AUTO)
        var expanded by mutableStateOf(false)

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                VideoAutoProModeTogglePill(
                    currentLang = AppLanguage.ENGLISH,
                    controlMode = mode,
                    isPanelExpanded = expanded,
                    enabled = true,
                    onSelectMode = {
                        mode = it
                        expanded = (it == VideoControlMode.PRO)
                    },
                    onTogglePanelExpanded = { expanded = !expanded }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("video_pro_mode_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("video_mode_auto_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("video_mode_pro_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_expand_toggle").assertDoesNotExist()

        composeRule.onNodeWithTag("video_mode_pro_pill").performClick()
        composeRule.waitForIdle()
        assertEquals(VideoControlMode.PRO, mode)
        assertTrue(expanded)
        composeRule.onNodeWithTag("video_pro_expand_toggle").assertIsDisplayed()

        composeRule.onNodeWithTag("video_pro_expand_toggle").performClick()
        composeRule.waitForIdle()
        assertFalse(expanded)

        composeRule.onNodeWithTag("video_mode_auto_pill").performClick()
        composeRule.waitForIdle()
        assertEquals(VideoControlMode.AUTO, mode)
    }

    @Test
    fun isoShutterFocusAndWhiteBalanceDrawersRenderSupportedAndUnsupportedStatesHonestly() {
        var selectedIso: Int? = 800
        var selectedShutter: Long? = 8_000_000L
        var selectedFocus: Float? = 2.0f
        var selectedWb = VideoProWhiteBalanceMode.DAYLIGHT
        var uiState by mutableStateOf(
            VideoProUiState(
                savedSettings = VideoProSettings(
                    controlMode = VideoControlMode.PRO,
                    manualIso = 800,
                    manualShutterNs = 8_000_000L,
                    manualFocusDiopters = 2.0f,
                    whiteBalance = VideoProWhiteBalanceMode.DAYLIGHT
                ),
                capabilities = fullCapabilities(activeFps = 60),
                effectiveSettings = VideoProSettings(
                    controlMode = VideoControlMode.PRO,
                    manualIso = 800,
                    manualShutterNs = 8_000_000L,
                    manualFocusDiopters = 2.0f,
                    whiteBalance = VideoProWhiteBalanceMode.DAYLIGHT
                ),
                controlStatus = VideoProControlStatus.PRO_ACTIVE,
                telemetry = VideoProTelemetrySnapshot(
                    hasReceivedAnyResult = true,
                    observedIso = 800,
                    observedExposureTimeNs = 8_000_000L,
                    observedFocusDiopters = 2.0f,
                    observedAwbMode = CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,
                    isoConfirmStatus = VideoProTelemetryConfirmStatus.CONFIRMED,
                    shutterConfirmStatus = VideoProTelemetryConfirmStatus.REQUESTED_PENDING,
                    focusConfirmStatus = VideoProTelemetryConfirmStatus.MISMATCH,
                    whiteBalanceConfirmStatus = VideoProTelemetryConfirmStatus.CONFIRMED
                )
            )
        )

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                VideoProControlsPanel(
                    currentLang = AppLanguage.ENGLISH,
                    videoProUi = uiState,
                    stabilizationState = stabilizationActive(),
                    activeFrameRate = FrameRate.FPS_60,
                    enabled = true,
                    onSelectControlMode = {},
                    onSelectIso = { selectedIso = it },
                    onSelectShutterNs = { selectedShutter = it },
                    onSelectFocusDiopters = { selectedFocus = it },
                    onSelectWhiteBalance = { selectedWb = it },
                    onToggleAeLock = {},
                    onToggleAfLock = {},
                    onResetToAuto = {},
                    onClosePanel = {},
                    initialDrawerTab = VideoProDrawerTab.ISO
                )
            }
        }
        composeRule.waitForIdle()

        // Supported ISO Drawer + Auto chip
        composeRule.onNodeWithTag("video_pro_drawer_iso").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_iso_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_iso_auto_chip").performScrollTo().performClick()
        assertEquals(null, selectedIso)

        // Shutter Drawer + FPS-bounded notice (60 FPS -> max 1/60s) + presets
        composeRule.onNodeWithTag("video_pro_tabs_row").performScrollTo()
        composeRule.onNodeWithTag("video_pro_tabs_row").performScrollToNode(hasTestTag("video_pro_tab_shutter"))
        composeRule.onNodeWithTag("video_pro_tab_shutter").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_pro_drawer_shutter").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_shutter_fps_notice").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("60 FPS", substring = true)[0].assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_shutter_preset_16666666").performScrollTo().performClick()
        assertEquals(16_666_666L, selectedShutter)

        // Focus Drawer + Auto chip + manual focus tap hint
        composeRule.onNodeWithTag("video_pro_tabs_row").performScrollTo()
        composeRule.onNodeWithTag("video_pro_tabs_row").performScrollToNode(hasTestTag("video_pro_tab_focus"))
        composeRule.onNodeWithTag("video_pro_tab_focus").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_pro_drawer_focus").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_focus_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(Strings.get(AppLanguage.ENGLISH, "video_pro_tap_focus_manual_hint"), substring = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_focus_auto_chip").performScrollTo().performClick()
        assertEquals(null, selectedFocus)

        // White Balance Drawer + supported vs unsupported presets + Kelvin note
        composeRule.onNodeWithTag("video_pro_tabs_row").performScrollTo()
        composeRule.onNodeWithTag("video_pro_tabs_row").performScrollToNode(hasTestTag("video_pro_tab_wb"))
        composeRule.onNodeWithTag("video_pro_tab_wb").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_pro_drawer_wb").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_kelvin_unavailable_note").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_wb_presets_row").performScrollTo()
        composeRule.onNodeWithTag("video_pro_wb_presets_row").performScrollToNode(hasTestTag("video_pro_wb_DAYLIGHT"))
        composeRule.onNodeWithTag("video_pro_wb_DAYLIGHT").assertIsEnabled()
        composeRule.onNodeWithTag("video_pro_wb_presets_row").performScrollToNode(hasTestTag("video_pro_wb_SHADE"))
        composeRule.onNodeWithTag("video_pro_wb_SHADE").assertIsNotEnabled()
        composeRule.onNodeWithTag("video_pro_wb_presets_row").performScrollToNode(hasTestTag("video_pro_wb_CLOUDY"))
        composeRule.onNodeWithTag("video_pro_wb_CLOUDY").performClick()
        assertEquals(VideoProWhiteBalanceMode.CLOUDY, selectedWb)

        // Switch to unsupported legacy capabilities and verify honest disabled explanations
        uiState = VideoProUiState(
            savedSettings = VideoProSettings(controlMode = VideoControlMode.PRO),
            capabilities = unsupportedLegacyCapabilities(),
            effectiveSettings = VideoProSettings(controlMode = VideoControlMode.PRO),
            controlStatus = VideoProControlStatus.PRO_ACTIVE
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_pro_unsupported_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_tabs_row").performScrollTo()
        composeRule.onNodeWithTag("video_pro_tabs_row").performScrollToNode(hasTestTag("video_pro_tab_iso"))
        composeRule.onNodeWithTag("video_pro_tab_iso").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_pro_iso_unsupported_notice").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_tabs_row").performScrollTo()
        composeRule.onNodeWithTag("video_pro_tabs_row").performScrollToNode(hasTestTag("video_pro_tab_focus"))
        composeRule.onNodeWithTag("video_pro_tab_focus").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_pro_focus_unsupported_notice").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun probingAndFallbackStatesRenderHonestBannersWithoutFakeConfirmation() {
        var uiState by mutableStateOf(
            VideoProUiState(
                capabilities = VideoProCapabilities(probeSucceeded = false),
                controlStatus = VideoProControlStatus.AUTO
            )
        )

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                VideoProControlsPanel(
                    currentLang = AppLanguage.ENGLISH,
                    videoProUi = uiState,
                    stabilizationState = stabilizationActive(),
                    activeFrameRate = FrameRate.FPS_30,
                    enabled = true,
                    onSelectControlMode = {},
                    onSelectIso = {},
                    onSelectShutterNs = {},
                    onSelectFocusDiopters = {},
                    onSelectWhiteBalance = {},
                    onToggleAeLock = {},
                    onToggleAfLock = {},
                    onResetToAuto = {},
                    onClosePanel = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Uncompleted probe displays probing notice
        composeRule.onNodeWithTag("video_pro_probing_notice").assertIsDisplayed()

        // AUTO fallback state displays explicit warning banner
        uiState = VideoProUiState(
            capabilities = fullCapabilities(),
            controlStatus = VideoProControlStatus.FALLBACK_AUTO,
            didFallbackToAuto = true,
            lastErrorNotice = "Fallback notice: unsupported camera state."
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_pro_fallback_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Fallback notice: unsupported camera state.").assertIsDisplayed()
    }

    @Test
    fun locksMutualExclusionAndResetConfirmationDialogBehaveCorrectly() {
        var aeLockedArg: Boolean? = null
        var afLockedArg: Boolean? = null
        var resetCalls = 0
        var uiState by mutableStateOf(
            VideoProUiState(
                savedSettings = VideoProSettings(
                    controlMode = VideoControlMode.PRO,
                    manualIso = 400,
                    manualFocusDiopters = 1.5f
                ),
                capabilities = fullCapabilities(),
                effectiveSettings = VideoProSettings(
                    controlMode = VideoControlMode.PRO,
                    manualIso = 400,
                    manualFocusDiopters = 1.5f
                ),
                controlStatus = VideoProControlStatus.PRO_ACTIVE
            )
        )

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                VideoProControlsPanel(
                    currentLang = AppLanguage.ENGLISH,
                    videoProUi = uiState,
                    stabilizationState = stabilizationActive(),
                    activeFrameRate = FrameRate.FPS_30,
                    enabled = true,
                    onSelectControlMode = {},
                    onSelectIso = {},
                    onSelectShutterNs = {},
                    onSelectFocusDiopters = {},
                    onSelectWhiteBalance = {},
                    onToggleAeLock = { aeLockedArg = it },
                    onToggleAfLock = { afLockedArg = it },
                    onResetToAuto = { resetCalls++ },
                    onClosePanel = {}
                )
            }
        }
        composeRule.waitForIdle()

        // While manual ISO & manual Focus are active, both locks are disabled with explanations
        composeRule.onNodeWithTag("video_pro_ae_lock_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("video_pro_af_lock_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("video_pro_lock_explanations").assertIsDisplayed()

        // Clear manual ISO & manual Focus -> locks become enabled & clickable
        uiState = uiState.copy(
            effectiveSettings = VideoProSettings(controlMode = VideoControlMode.PRO)
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_pro_ae_lock_button").assertIsEnabled().performClick()
        composeRule.onNodeWithTag("video_pro_af_lock_button").assertIsEnabled().performClick()
        assertEquals(true, aeLockedArg)
        assertEquals(true, afLockedArg)

        // Reset button shows confirmation dialog -> Cancel does not reset -> Confirm resets
        composeRule.onNodeWithTag("video_pro_reset_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_pro_reset_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("video_pro_reset_cancel_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0, resetCalls)

        composeRule.onNodeWithTag("video_pro_reset_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_pro_reset_confirm_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, resetCalls)
    }

    @Test
    fun telemetryHudTruthfullyDisplaysPendingConfirmedAndMismatchStatuses() {
        var uiState by mutableStateOf(
            VideoProUiState(
                capabilities = fullCapabilities(),
                effectiveSettings = VideoProSettings(
                    controlMode = VideoControlMode.PRO,
                    manualIso = 640
                ),
                controlStatus = VideoProControlStatus.PRO_ACTIVE,
                telemetry = VideoProTelemetrySnapshot(
                    hasReceivedAnyResult = true,
                    observedIso = 200,
                    observedAeMode = CaptureRequest.CONTROL_AE_MODE_ON,
                    isoConfirmStatus = VideoProTelemetryConfirmStatus.REQUESTED_PENDING
                )
            )
        )

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                VideoProLiveTelemetryHudStrip(
                    currentLang = AppLanguage.ENGLISH,
                    videoProUi = uiState,
                    stabilizationState = stabilizationActive()
                )
            }
        }
        composeRule.waitForIdle()

        // Pending state must NOT claim Confirmed
        composeRule.onAllNodesWithText(Strings.get(AppLanguage.ENGLISH, "video_pro_status_pending"))[0]
            .assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText(Strings.get(AppLanguage.ENGLISH, "video_pro_status_confirmed"))
                .fetchSemanticsNodes().isEmpty()
        )

        // Mismatch state displays Mismatch
        uiState = uiState.copy(
            telemetry = VideoProTelemetrySnapshot(
                hasReceivedAnyResult = true,
                observedIso = 100,
                observedAeMode = CaptureRequest.CONTROL_AE_MODE_OFF,
                isoConfirmStatus = VideoProTelemetryConfirmStatus.MISMATCH
            )
        )
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(Strings.get(AppLanguage.ENGLISH, "video_pro_status_mismatch"))[0]
            .assertIsDisplayed()

        // Confirmed state displays Confirmed
        uiState = uiState.copy(
            telemetry = VideoProTelemetrySnapshot(
                hasReceivedAnyResult = true,
                observedIso = 640,
                observedAeMode = CaptureRequest.CONTROL_AE_MODE_OFF,
                observedAfState = CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED,
                isoConfirmStatus = VideoProTelemetryConfirmStatus.CONFIRMED
            )
        )
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(Strings.get(AppLanguage.ENGLISH, "video_pro_status_confirmed"))[0]
            .assertIsDisplayed()
    }

    @Test
    fun arabicAndUrduRtlComposeLayoutsRenderCleanlyWithoutErrors() {
        var lang by mutableStateOf(AppLanguage.ARABIC)
        val uiState = VideoProUiState(
            savedSettings = VideoProSettings(controlMode = VideoControlMode.PRO, manualIso = 400),
            capabilities = fullCapabilities(),
            effectiveSettings = VideoProSettings(controlMode = VideoControlMode.PRO, manualIso = 400),
            controlStatus = VideoProControlStatus.PRO_ACTIVE,
            telemetry = VideoProTelemetrySnapshot(
                hasReceivedAnyResult = true,
                observedIso = 400,
                isoConfirmStatus = VideoProTelemetryConfirmStatus.CONFIRMED
            )
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                OneCreatorSoftTheme(themeMode = "dark") {
                    androidx.compose.foundation.layout.Column {
                        VideoProLiveTelemetryHudStrip(
                            currentLang = lang,
                            videoProUi = uiState,
                            stabilizationState = stabilizationActive()
                        )
                        VideoProControlsPanel(
                            currentLang = lang,
                            videoProUi = uiState,
                            stabilizationState = stabilizationActive(),
                            activeFrameRate = FrameRate.FPS_30,
                            enabled = true,
                            onSelectControlMode = {},
                            onSelectIso = {},
                            onSelectShutterNs = {},
                            onSelectFocusDiopters = {},
                            onSelectWhiteBalance = {},
                            onToggleAeLock = {},
                            onToggleAfLock = {},
                            onResetToAuto = {},
                            onClosePanel = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText(Strings.get(AppLanguage.ARABIC, "video_pro_title")).assertIsDisplayed()
        composeRule.onAllNodesWithText(Strings.get(AppLanguage.ARABIC, "video_pro_status_confirmed"))[0]
            .assertIsDisplayed()

        lang = AppLanguage.URDU
        composeRule.waitForIdle()
        composeRule.onNodeWithText(Strings.get(AppLanguage.URDU, "video_pro_title")).assertIsDisplayed()
        composeRule.onAllNodesWithText(Strings.get(AppLanguage.URDU, "video_pro_status_confirmed"))[0]
            .assertIsDisplayed()
    }

    @Test
    fun photoModeAndPhotoProControlsRemainIntact() {
        var photoMode by mutableStateOf(PhotoControlMode.PRO)
        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                androidx.compose.foundation.layout.Column {
                    PhotoAutoProModeTogglePill(
                        currentLang = AppLanguage.ENGLISH,
                        controlMode = photoMode,
                        enabled = true,
                        onSelectMode = { photoMode = it }
                    )
                    PhotoTelemetryHudStrip(
                        currentLang = AppLanguage.ENGLISH,
                        capabilities = PhotoProCapabilities(hardwareLevel = Camera2HardwareLevel.FULL),
                        settings = PhotoProSettings(controlMode = PhotoControlMode.PRO, manualIso = 200),
                        telemetry = PhotoSensorTelemetry(appliedIso = 200, isManualExposureConfirmed = true)
                    )
                    PhotoProControlsPanel(
                        currentLang = AppLanguage.ENGLISH,
                        capabilities = PhotoProCapabilities(
                            hardwareLevel = Camera2HardwareLevel.FULL,
                            isManualIsoSupported = true,
                            isoRange = 100..1600
                        ),
                        settings = PhotoProSettings(controlMode = PhotoControlMode.PRO, manualIso = 200),
                        telemetry = PhotoSensorTelemetry(appliedIso = 200, isManualExposureConfirmed = true),
                        enabled = true,
                        onSelectIso = {},
                        onSelectShutterNs = {},
                        onSelectFocusDiopters = {},
                        onSelectWhiteBalance = {},
                        onToggleAeLock = {},
                        onToggleAfLock = {},
                        onResetToAuto = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("photo_pro_telemetry_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("pro_iso_chip").assertIsDisplayed()
        composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))[1]
            .performScrollToNode(hasTestTag("pro_reset_button"))
        composeRule.onNodeWithTag("pro_reset_button").assertIsDisplayed()
        composeRule.onNodeWithTag("photo_mode_auto_pill").performClick()
        assertEquals(PhotoControlMode.AUTO, photoMode)
    }

    @Test
    fun metadataSchemaVersion3AndRoomVersion6AndViewModelProjectionIntact(): Unit = runBlocking {
        assertEquals(3, VideoCaptureMetadata.CURRENT_SCHEMA_VERSION)

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = PreferencesManager(context.applicationContext)
        val repo = ProjectRepository(context, db.projectDao(), db.scriptDao())
        val runtimeState = MutableStateFlow(
            VideoProControlState(
                capabilities = fullCapabilities(),
                effectiveSettings = VideoProSettings(controlMode = VideoControlMode.PRO, manualIso = 400),
                status = VideoProControlStatus.PRO_ACTIVE
            )
        )
        val runtimeTelemetry = MutableStateFlow(
            VideoProTelemetrySnapshot(
                hasReceivedAnyResult = true,
                observedIso = 400,
                isoConfirmStatus = VideoProTelemetryConfirmStatus.CONFIRMED
            )
        )
        val vm = CameraStudioViewModel(prefs, repo)
        try {
            withTimeout(10_000L) {
                assertEquals(6, db.openHelper.readableDatabase.version)
                vm.bindVideoProRuntime(runtimeState, runtimeTelemetry)
                vm.setVideoControlMode(VideoControlMode.PRO)
                vm.setVideoProManualIso(400)
                val projected = vm.uiState.value.videoProUi
                assertEquals(VideoControlMode.PRO, projected.controlMode)
                assertEquals(400, projected.effectiveSettings.manualIso)
                assertEquals(VideoProTelemetryConfirmStatus.CONFIRMED, projected.telemetry.isoConfirmStatus)

                vm.resetVideoProToAuto()
                assertEquals(VideoControlMode.AUTO, vm.uiState.value.videoProSettings.controlMode)
            }
        } finally {
            db.close()
        }
    }
}
