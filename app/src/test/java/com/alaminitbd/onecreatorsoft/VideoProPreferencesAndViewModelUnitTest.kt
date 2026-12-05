package com.alaminitbd.onecreatorsoft

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.camera.SharedCameraVideoEngine
import com.alaminitbd.onecreatorsoft.camera.VideoControlMode
import com.alaminitbd.onecreatorsoft.camera.VideoProCapabilities
import com.alaminitbd.onecreatorsoft.camera.VideoProControlState
import com.alaminitbd.onecreatorsoft.camera.VideoProControlStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProSettings
import com.alaminitbd.onecreatorsoft.camera.VideoProSupportStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetryConfirmStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetrySnapshot
import com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.data.dataStore
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.CameraStudioManager
import com.alaminitbd.onecreatorsoft.ui.camera.CameraStudioViewModel
import com.alaminitbd.onecreatorsoft.ui.camera.CameraVideoSettings
import com.alaminitbd.onecreatorsoft.ui.camera.FrameRate
import com.alaminitbd.onecreatorsoft.ui.camera.PhotoProSettings
import com.alaminitbd.onecreatorsoft.ui.camera.WhiteBalanceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoProPreferencesAndViewModelUnitTest {

    private class FakeLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry(this).apply {
            currentState = Lifecycle.State.RESUMED
        }
        override val lifecycle: Lifecycle get() = registry
    }

    private lateinit var context: Context
    private lateinit var prefsManager: PreferencesManager
    private val testDispatcher = UnconfinedTestDispatcher()
    private val activeStores = mutableListOf<ViewModelStore>()

    @Before
    fun setUp(): Unit = runBlocking {
        Dispatchers.setMain(testDispatcher)
        withTimeout(10_000L) {
            context = ApplicationProvider.getApplicationContext()
            prefsManager = PreferencesManager(context)
            context.dataStore.edit { it.clear() }
        }
    }

    @After
    fun tearDown(): Unit = runBlocking {
        activeStores.forEach { it.clear() }
        activeStores.clear()
        try {
            withTimeout(10_000L) {
                context.dataStore.edit { it.clear() }
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun createManagedViewModel(): CameraStudioViewModel {
        val store = ViewModelStore()
        activeStores.add(store)
        return ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    return CameraStudioViewModel(preferencesManager = prefsManager) as T
                }
            }
        )[CameraStudioViewModel::class.java]
    }

    private suspend fun awaitCondition(timeoutMs: Long = 3000L, condition: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            delay(15L)
        }
    }

    private suspend fun awaitViewModelLoaded(vm: CameraStudioViewModel) {
        awaitCondition { vm.uiState.value.isDefaultsLoaded }
    }

    // -------------------------------------------------------------------------
    // Preference Keys, Persistence, Sanitization & Isolation
    // -------------------------------------------------------------------------

    @Test
    fun `01 video pro datastore keys are distinct and isolated from other feature keys`() {
        val videoProKeys = setOf(
            PreferencesManager.CAM_VIDEO_PRO_MODE_KEY.name,
            PreferencesManager.CAM_VIDEO_PRO_ISO_KEY.name,
            PreferencesManager.CAM_VIDEO_PRO_SHUTTER_NS_KEY.name,
            PreferencesManager.CAM_VIDEO_PRO_FOCUS_DIOPTERS_KEY.name,
            PreferencesManager.CAM_VIDEO_PRO_WB_KEY.name,
            PreferencesManager.CAM_VIDEO_PRO_AE_LOCK_KEY.name,
            PreferencesManager.CAM_VIDEO_PRO_AF_LOCK_KEY.name
        )
        val quickVideoKeys = setOf(
            PreferencesManager.CAM_LENS_FACING_KEY.name,
            PreferencesManager.CAM_QUALITY_KEY.name,
            PreferencesManager.CAM_FPS_KEY.name,
            PreferencesManager.CAM_WB_KEY.name,
            PreferencesManager.CAM_FRAMING_GUIDE_KEY.name,
            PreferencesManager.CAM_SHOW_GRID_KEY.name,
            PreferencesManager.CAM_AUDIO_ENABLED_KEY.name,
            PreferencesManager.CAM_VIDEO_MIRROR_FRONT_KEY.name,
            PreferencesManager.CAM_VIDEO_GALLERY_EXPORT_ENABLED_KEY.name,
            PreferencesManager.CAM_VIDEO_STABILIZATION_MODE_KEY.name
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
        val photoProKeys = setOf(
            PreferencesManager.CAM_PHOTO_PRO_MODE_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_ISO_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_SHUTTER_NS_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_FOCUS_DIOPTERS_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_WB_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_AE_LOCK_KEY.name,
            PreferencesManager.CAM_PHOTO_PRO_AF_LOCK_KEY.name
        )
        val srKeys = setOf(
            PreferencesManager.SR_RESOLUTION_KEY.name,
            PreferencesManager.SR_FPS_KEY.name,
            PreferencesManager.SR_BITRATE_KEY.name,
            PreferencesManager.SR_AUDIO_MODE_KEY.name,
            PreferencesManager.SR_ORIENTATION_KEY.name,
            PreferencesManager.SR_COUNTDOWN_KEY.name,
            PreferencesManager.SR_INTERNAL_GAIN_KEY.name,
            PreferencesManager.SR_MIC_GAIN_KEY.name
        )

        assertEquals(7, videoProKeys.size)
        assertTrue(videoProKeys.all { it.startsWith("cam_video_pro_") })
        assertTrue(videoProKeys.intersect(quickVideoKeys).isEmpty())
        assertTrue(videoProKeys.intersect(photoKeys).isEmpty())
        assertTrue(videoProKeys.intersect(photoProKeys).isEmpty())
        assertTrue(videoProKeys.intersect(srKeys).isEmpty())
    }

    @Test
    fun `02 default and round-trip VideoProSettings persist and reset without touching sibling prefs`() = runBlocking {
        val initial = prefsManager.cameraVideoProSettingsFlow.first()
        assertEquals(VideoControlMode.AUTO, initial.controlMode)
        assertNull(initial.manualIso)
        assertNull(initial.manualShutterNs)
        assertNull(initial.manualFocusDiopters)
        assertEquals(VideoProWhiteBalanceMode.AUTO, initial.whiteBalance)
        assertFalse(initial.aeLocked)
        assertFalse(initial.afLocked)

        // Seed sibling preferences first
        prefsManager.updateCameraVideoSettings(CameraVideoSettings(frameRate = FrameRate.FPS_24))
        prefsManager.updateCameraPhotoProSettings(PhotoProSettings(manualIso = 200))

        val saved = VideoProSettings(
            controlMode = VideoControlMode.PRO,
            manualIso = 800,
            manualShutterNs = 8_333_333L,
            manualFocusDiopters = 3.5f,
            whiteBalance = VideoProWhiteBalanceMode.DAYLIGHT,
            aeLocked = false,
            afLocked = false
        )
        prefsManager.updateCameraVideoProSettings(saved)

        val restored = prefsManager.cameraVideoProSettingsFlow.first()
        assertEquals(saved, restored)

        // Reset restores safe AUTO and clears optional manual keys
        prefsManager.resetCameraVideoProSettings()
        val afterReset = prefsManager.cameraVideoProSettingsFlow.first()
        assertEquals(VideoProSettings(), afterReset)

        // Sibling preferences stay completely untouched
        assertEquals(FrameRate.FPS_24, prefsManager.cameraVideoSettingsFlow.first().frameRate)
        assertEquals(200, prefsManager.cameraPhotoProSettingsFlow.first().manualIso)
    }

    @Test
    fun `03 invalid corrupt or conflicting preference values are safely sanitized`() = runBlocking {
        val corruptDirect = PreferencesManager.sanitizeVideoProSettings(
            VideoProSettings(
                controlMode = VideoControlMode.PRO,
                manualIso = -100,
                manualShutterNs = 0L,
                manualFocusDiopters = Float.NaN,
                whiteBalance = VideoProWhiteBalanceMode.CLOUDY,
                aeLocked = true,
                afLocked = true
            )
        )
        assertEquals(VideoControlMode.PRO, corruptDirect.controlMode)
        assertNull(corruptDirect.manualIso)
        assertNull(corruptDirect.manualShutterNs)
        assertNull(corruptDirect.manualFocusDiopters)
        assertEquals(VideoProWhiteBalanceMode.CLOUDY, corruptDirect.whiteBalance)
        assertTrue(corruptDirect.aeLocked)
        assertTrue(corruptDirect.afLocked)

        // Manual AE + AE Lock conflict & manual focus + AF Lock conflict
        val conflictSanitized = PreferencesManager.sanitizeVideoProSettings(
            VideoProSettings(
                controlMode = VideoControlMode.PRO,
                manualIso = 400,
                manualFocusDiopters = 2.0f,
                aeLocked = true,
                afLocked = true
            )
        )
        assertFalse(conflictSanitized.aeLocked)
        assertFalse(conflictSanitized.afLocked)

        // Unknown enum strings in DataStore fall back cleanly to AUTO
        context.dataStore.edit { prefs ->
            prefs[PreferencesManager.CAM_VIDEO_PRO_MODE_KEY] = "INVALID_MODE_99"
            prefs[PreferencesManager.CAM_VIDEO_PRO_WB_KEY] = "UNKNOWN_WB_X"
            prefs[PreferencesManager.CAM_VIDEO_PRO_ISO_KEY] = 1600
            prefs[PreferencesManager.CAM_VIDEO_PRO_FOCUS_DIOPTERS_KEY] = -4.0f
        }
        val recovered = prefsManager.cameraVideoProSettingsFlow.first()
        assertEquals(VideoControlMode.AUTO, recovered.controlMode)
        assertEquals(VideoProWhiteBalanceMode.AUTO, recovered.whiteBalance)
        assertNull(recovered.manualIso) // Cleared because controlMode recovered to AUTO
        assertNull(recovered.manualFocusDiopters)

        // Empty preferences also recover to safe defaults
        val fromEmpty = PreferencesManager.parseVideoProSettingsFromPreferences(emptyPreferences())
        assertEquals(VideoProSettings(), fromEmpty)

        // Infinite focus in preferences is rejected
        val infiniteFocus = PreferencesManager.parseVideoProSettingsFromPreferences(
            preferencesOf(
                PreferencesManager.CAM_VIDEO_PRO_MODE_KEY to "PRO",
                PreferencesManager.CAM_VIDEO_PRO_FOCUS_DIOPTERS_KEY to Float.POSITIVE_INFINITY
            )
        )
        assertEquals(VideoControlMode.PRO, infiniteFocus.controlMode)
        assertNull(infiniteFocus.manualFocusDiopters)
    }

    @Test
    fun `04 rapid DataStore updates settle cleanly on latest VideoProSettings`() = runBlocking {
        for (iso in listOf(100, 200, 400, 800, 1600)) {
            prefsManager.updateCameraVideoProSettings(
                VideoProSettings(
                    controlMode = VideoControlMode.PRO,
                    manualIso = iso,
                    whiteBalance = VideoProWhiteBalanceMode.INCANDESCENT
                )
            )
        }
        val latest = prefsManager.cameraVideoProSettingsFlow.first()
        assertEquals(VideoControlMode.PRO, latest.controlMode)
        assertEquals(1600, latest.manualIso)
        assertEquals(VideoProWhiteBalanceMode.INCANDESCENT, latest.whiteBalance)
    }

    // -------------------------------------------------------------------------
    // Manager & SharedCameraVideoEngine Integration
    // -------------------------------------------------------------------------

    @Test
    fun `05 CameraStudioManager applies persisted defaults safely and resets on release`() {
        val manager = CameraStudioManager(context, FakeLifecycleOwner())

        // Pre-probe capabilities should not falsely report probeSucceeded
        assertFalse(manager.videoProCapabilities.value.probeSucceeded)
        assertEquals(VideoControlMode.AUTO, manager.videoProState.value.effectiveSettings.controlMode)

        // Apply persisted quick video defaults (DAYLIGHT) + default AUTO Video Pro: keeps DAYLIGHT
        manager.applyPersistedDefaults(CameraVideoSettings(whiteBalance = WhiteBalanceMode.DAYLIGHT))
        manager.applyPersistedVideoProDefaults(VideoProSettings())
        assertEquals(
            VideoProWhiteBalanceMode.DAYLIGHT,
            manager.videoProState.value.requestedSettings.whiteBalance
        )

        // Apply persisted PRO settings before hardware probe: holds requested while keeping effective AUTO
        val persistedPro = VideoProSettings(
            controlMode = VideoControlMode.PRO,
            manualIso = 800,
            manualShutterNs = 8_000_000L,
            whiteBalance = VideoProWhiteBalanceMode.CLOUDY
        )
        manager.applyPersistedVideoProDefaults(persistedPro)
        assertEquals(persistedPro, manager.videoProState.value.requestedSettings)
        assertEquals(VideoControlMode.AUTO, manager.videoProState.value.effectiveSettings.controlMode)

        // Delegate calls run safely without crashing when unbound
        manager.setVideoControlMode(VideoControlMode.PRO)
        manager.setVideoProAeLocked(true)
        manager.setVideoProAfLocked(true)
        manager.setVideoProManualIso(1600)
        manager.setVideoProManualShutterNs(10_000_000L)
        manager.setVideoProManualFocusDiopters(2.5f)
        manager.setVideoProWhiteBalance(VideoProWhiteBalanceMode.FLUORESCENT)
        manager.resetVideoProToAuto()
        assertEquals(VideoProSettings(), manager.videoProState.value.requestedSettings)

        manager.release()
        assertFalse(manager.videoProCapabilities.value.probeSucceeded)
        assertEquals(VideoProControlState(), manager.videoProState.value)
        assertEquals(VideoProTelemetrySnapshot(), manager.videoProTelemetry.value)
    }

    @Test
    fun `06 Teleprompter non-monitor SharedCameraVideoEngine never activates Video Pro`() {
        val teleprompterEngine = SharedCameraVideoEngine(
            context = context,
            lifecycleOwner = FakeLifecycleOwner(),
            initialLensFacing = CameraLensFacing.FRONT,
            enableContinuousMonitors = false
        )
        teleprompterEngine.applyInitialVideoProPreferences(
            VideoProSettings(controlMode = VideoControlMode.PRO, manualIso = 800)
        )
        teleprompterEngine.setVideoControlMode(VideoControlMode.PRO)
        teleprompterEngine.setVideoProManualIso(1600)

        assertFalse(teleprompterEngine.videoProCapabilities.value.probeSucceeded)
        assertEquals(VideoControlMode.AUTO, teleprompterEngine.videoProState.value.effectiveSettings.controlMode)
        assertNull(teleprompterEngine.videoProState.value.effectiveSettings.manualIso)

        teleprompterEngine.release()
    }

    // -------------------------------------------------------------------------
    // CameraStudioViewModel Persistence, Race Guards, Runtime Binding & Cleanup
    // -------------------------------------------------------------------------

    @Test
    fun `07 ViewModel loads persisted VideoProSettings from DataStore and projects VideoProUiState`() = runBlocking {
        withTimeout(10_000L) {
            val stored = VideoProSettings(
                controlMode = VideoControlMode.PRO,
                manualIso = 640,
                manualShutterNs = 16_000_000L,
                manualFocusDiopters = 1.5f,
                whiteBalance = VideoProWhiteBalanceMode.DAYLIGHT
            )
            prefsManager.updateCameraVideoProSettings(stored)

            val vm = createManagedViewModel()
            awaitViewModelLoaded(vm)

            assertTrue(vm.uiState.value.isDefaultsLoaded)
            assertEquals(stored, vm.uiState.value.videoProSettings)
            assertEquals(VideoControlMode.PRO, vm.uiState.value.videoProUi.requestedControlMode)
            assertEquals(VideoControlMode.AUTO, vm.uiState.value.videoProUi.controlMode) // pre-probe safe AUTO
            assertFalse(vm.uiState.value.videoProUi.isManualExposureConfirmed)
            assertFalse(vm.uiState.value.videoProUi.isManualFocusConfirmed)
        }
    }

    @Test
    fun `08 ViewModel stale initial DataStore load does not overwrite earlier user mutation`() = runBlocking {
        withTimeout(10_000L) {
            // DataStore starts as AUTO
            val vm = createManagedViewModel()

            // Immediately mutate before initial load completes
            vm.setVideoProManualIso(1250)
            vm.setVideoProWhiteBalance(VideoProWhiteBalanceMode.INCANDESCENT)

            awaitViewModelLoaded(vm)
            awaitCondition {
                val p = prefsManager.cameraVideoProSettingsFlow.first()
                p.manualIso == 1250 && p.whiteBalance == VideoProWhiteBalanceMode.INCANDESCENT
            }

            assertEquals(VideoControlMode.PRO, vm.uiState.value.videoProSettings.controlMode)
            assertEquals(1250, vm.uiState.value.videoProSettings.manualIso)
            assertEquals(VideoProWhiteBalanceMode.INCANDESCENT, vm.uiState.value.videoProSettings.whiteBalance)

            // Persisted store also holds the newer mutation, not stale AUTO
            val persisted = prefsManager.cameraVideoProSettingsFlow.first()
            assertEquals(1250, persisted.manualIso)
            assertEquals(VideoProWhiteBalanceMode.INCANDESCENT, persisted.whiteBalance)
        }
    }

    @Test
    fun `09 ViewModel setters enforce mutual exclusion and rapid updates settle on latest`() = runBlocking {
        withTimeout(10_000L) {
            val vm = createManagedViewModel()
            awaitViewModelLoaded(vm)

            vm.setVideoProAeLocked(true)
            assertTrue(vm.uiState.value.videoProSettings.aeLocked)
            vm.setVideoProManualIso(400)
            assertFalse(vm.uiState.value.videoProSettings.aeLocked)
            assertEquals(400, vm.uiState.value.videoProSettings.manualIso)

            vm.setVideoProAfLocked(true)
            assertTrue(vm.uiState.value.videoProSettings.afLocked)
            vm.setVideoProManualFocusDiopters(5.0f)
            assertFalse(vm.uiState.value.videoProSettings.afLocked)
            assertEquals(5.0f, vm.uiState.value.videoProSettings.manualFocusDiopters!!, 0.001f)

            // Rapid ISO updates
            for (iso in listOf(200, 400, 800, 1600, 3200)) {
                vm.setVideoProManualIso(iso)
            }
            awaitCondition { prefsManager.cameraVideoProSettingsFlow.first().manualIso == 3200 }
            assertEquals(3200, vm.uiState.value.videoProSettings.manualIso)
            assertEquals(3200, prefsManager.cameraVideoProSettingsFlow.first().manualIso)

            vm.resetVideoProToAuto()
            awaitCondition { prefsManager.cameraVideoProSettingsFlow.first() == VideoProSettings() }
            assertEquals(VideoProSettings(), vm.uiState.value.videoProSettings)
            assertEquals(VideoProSettings(), prefsManager.cameraVideoProSettingsFlow.first())
        }
    }

    @Test
    fun `10 ViewModel runtime binding tracks confirmed telemetry fallback and lifecycle cancellation`() = runBlocking {
        withTimeout(10_000L) {
            val store = ViewModelStore()
            val vm = ViewModelProvider(
                store,
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        return CameraStudioViewModel(preferencesManager = prefsManager) as T
                    }
                }
            )[CameraStudioViewModel::class.java]

            awaitViewModelLoaded(vm)

            val controlFlow = MutableStateFlow(VideoProControlState())
            val telemetryFlow = MutableStateFlow(VideoProTelemetrySnapshot())
            vm.bindVideoProRuntime(controlFlow, telemetryFlow)

            vm.setVideoProManualIso(800)
            vm.setVideoProManualFocusDiopters(2.0f)
            awaitCondition { prefsManager.cameraVideoProSettingsFlow.first().manualIso == 800 }

            // Requested but NOT yet confirmed -> UI must NOT claim confirmation
            controlFlow.value = VideoProControlState(
                capabilities = VideoProCapabilities(
                    probeSucceeded = true,
                    isoSupport = VideoProSupportStatus.SUPPORTED,
                    isoRange = 100..3200
                ),
                requestedSettings = vm.uiState.value.videoProSettings,
                effectiveSettings = vm.uiState.value.videoProSettings,
                status = VideoProControlStatus.PRO_ACTIVE,
                isApplying = true
            )
            awaitCondition { vm.uiState.value.videoProUi.isApplying }
            assertTrue(vm.uiState.value.videoProUi.isApplying)
            assertFalse(vm.uiState.value.videoProUi.isManualExposureConfirmed)
            assertFalse(vm.uiState.value.videoProUi.isManualFocusConfirmed)

            // Real CaptureResult confirmation updates UI state honestly
            telemetryFlow.value = VideoProTelemetrySnapshot(
                hasReceivedAnyResult = true,
                isoConfirmStatus = VideoProTelemetryConfirmStatus.CONFIRMED,
                shutterConfirmStatus = VideoProTelemetryConfirmStatus.CONFIRMED,
                focusConfirmStatus = VideoProTelemetryConfirmStatus.CONFIRMED
            )
            awaitCondition { vm.uiState.value.videoProUi.isManualExposureConfirmed }
            assertTrue(vm.uiState.value.videoProUi.isManualExposureConfirmed)
            assertTrue(vm.uiState.value.videoProUi.isManualFocusConfirmed)

            // Failure fallback reverts persisted settings to AUTO
            val fallbackEffective = VideoProSettings(controlMode = VideoControlMode.AUTO)
            controlFlow.value = VideoProControlState(
                capabilities = VideoProCapabilities(probeSucceeded = true),
                requestedSettings = fallbackEffective,
                effectiveSettings = fallbackEffective,
                status = VideoProControlStatus.FALLBACK_AUTO,
                didFallbackToAuto = true,
                lastErrorNotice = "HAL rejected"
            )
            awaitCondition {
                vm.uiState.value.videoProUi.didFallbackToAuto &&
                    prefsManager.cameraVideoProSettingsFlow.first().controlMode == VideoControlMode.AUTO
            }
            assertTrue(vm.uiState.value.videoProUi.didFallbackToAuto)
            assertNotNull(vm.uiState.value.videoProUi.lastErrorNotice)
            assertEquals(VideoControlMode.AUTO, vm.uiState.value.videoProSettings.controlMode)
            assertEquals(VideoControlMode.AUTO, prefsManager.cameraVideoProSettingsFlow.first().controlMode)

            // Lifecycle clear cancels runtime jobs without throwing
            store.clear()
            controlFlow.value = VideoProControlState(status = VideoProControlStatus.PRO_ACTIVE)
            delay(30L)
            assertEquals(VideoProControlStatus.FALLBACK_AUTO, vm.uiState.value.videoProUi.controlStatus)
        }
    }

    @Test
    fun `11 null PreferencesManager fallback and Manager quick FPS or WB routes preserve compatibility`() {
        val vm = CameraStudioViewModel(preferencesManager = null, projectRepository = null, initialProjectId = null)
        assertTrue(vm.uiState.value.isDefaultsLoaded)
        assertEquals(VideoControlMode.AUTO, vm.uiState.value.videoProUi.controlMode)
        vm.setVideoProManualIso(800)
        assertEquals(800, vm.uiState.value.videoProSettings.manualIso)
        vm.setVideoControlMode(VideoControlMode.AUTO)
        assertNull(vm.uiState.value.videoProSettings.manualIso)

        val manager = CameraStudioManager(context, FakeLifecycleOwner())
        manager.setFrameRate(FrameRate.FPS_30)
        manager.setWhiteBalance(WhiteBalanceMode.AUTO)
        assertEquals(FrameRate.FPS_30, manager.selectedFrameRate.value)
        assertEquals(WhiteBalanceMode.AUTO, manager.selectedWhiteBalance.value)
        manager.release()
    }
}
