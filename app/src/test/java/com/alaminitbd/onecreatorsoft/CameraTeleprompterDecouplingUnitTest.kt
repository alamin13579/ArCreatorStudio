package com.alaminitbd.onecreatorsoft

import com.alaminitbd.onecreatorsoft.auth.AuthGateDecision
import com.alaminitbd.onecreatorsoft.auth.AuthGateManager
import com.alaminitbd.onecreatorsoft.auth.ProtectedOperation
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.CameraQuality
import com.alaminitbd.onecreatorsoft.ui.camera.CameraStudioMode
import com.alaminitbd.onecreatorsoft.ui.camera.CameraStudioViewModel
import com.alaminitbd.onecreatorsoft.ui.camera.FrameRate
import com.alaminitbd.onecreatorsoft.ui.camera.FramingGuide
import com.alaminitbd.onecreatorsoft.ui.camera.RecordedVideoResult
import com.alaminitbd.onecreatorsoft.ui.camera.RecordingState
import com.alaminitbd.onecreatorsoft.ui.camera.WhiteBalanceMode
import com.alaminitbd.onecreatorsoft.ui.components.buildFeatureDiscoveryInfo
import com.alaminitbd.onecreatorsoft.ui.screens.buildHomeTools
import com.alaminitbd.onecreatorsoft.ui.screens.buildWorkspaceToolCatalog
import com.alaminitbd.onecreatorsoft.ui.script.TeleprompterStudioViewModel
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CameraTeleprompterDecouplingUnitTest {

    @After
    fun tearDown() {
        AuthGateManager.resetDefaultProviders()
    }

    @Test
    fun testAuthGateRoutesCameraAndTeleprompterIndependently() {
        AuthGateManager.sessionProvider = { false }

        assertEquals("camera_studio", AuthGateManager.mapToolIdToRoute("camera"))
        assertEquals("camera_studio", AuthGateManager.mapToolIdToRoute("camera_studio"))
        assertEquals("script_library", AuthGateManager.mapToolIdToRoute("teleprompter"))
        assertEquals("script_library", AuthGateManager.mapToolIdToRoute("script_lib"))

        assertEquals(ProtectedOperation.CAMERA_RECORD, AuthGateManager.mapToolIdToOperation("camera"))
        assertEquals(ProtectedOperation.CAMERA_RECORD, AuthGateManager.mapToolIdToOperation("camera_studio"))
        assertEquals(ProtectedOperation.SAVED_CONTENT, AuthGateManager.mapToolIdToOperation("teleprompter"))

        assertTrue(AuthGateManager.checkNavigation("camera_studio") is AuthGateDecision.Blocked)
        assertTrue(AuthGateManager.checkNavigation("script_library") is AuthGateDecision.Blocked)
        assertTrue(AuthGateManager.checkNavigation("smart_prompter/s1") is AuthGateDecision.Blocked)

        AuthGateManager.sessionProvider = { true }
        assertEquals(AuthGateDecision.Allowed, AuthGateManager.checkNavigation("camera_studio"))
        assertEquals(AuthGateDecision.Allowed, AuthGateManager.checkNavigation("script_library"))
        assertEquals(AuthGateDecision.Allowed, AuthGateManager.checkNavigation("smart_prompter/s1"))
    }

    @Test
    fun testHomeAndWorkspaceCatalogSeparateCameraAndTeleprompter() {
        val homeTools = buildHomeTools(AppLanguage.ENGLISH)
        val cameraHome = homeTools.firstOrNull { it.id == "camera" }
        val teleprompterHome = homeTools.firstOrNull { it.id == "teleprompter" }
        assertNotNull(cameraHome)
        assertNotNull(teleprompterHome)
        assertNotEquals(cameraHome!!.title, teleprompterHome!!.title)

        val catalog = buildWorkspaceToolCatalog(AppLanguage.ENGLISH)
        val cameraCatalog = catalog.firstOrNull { it.id == "camera" }
        val teleprompterCatalog = catalog.firstOrNull { it.id == "teleprompter" }
        assertNotNull(cameraCatalog)
        assertNotNull(teleprompterCatalog)
        assertFalse(cameraCatalog!!.subtitle.lowercase().contains("teleprompter"))
        assertFalse(cameraCatalog.subtitle.lowercase().contains("prompter"))
        assertTrue(teleprompterCatalog!!.subtitle.lowercase().contains("prompter"))
        assertTrue(teleprompterCatalog.subtitle.lowercase().contains("script"))

        val cameraDiscovery = buildFeatureDiscoveryInfo("camera", AppLanguage.ENGLISH)
        val teleprompterDiscovery = buildFeatureDiscoveryInfo("teleprompter", AppLanguage.ENGLISH)
        assertNotEquals(cameraDiscovery.description, teleprompterDiscovery.description)
        assertFalse(cameraDiscovery.description.lowercase().contains("teleprompter"))
    }

    @Test
    fun testCameraStudioViewModelStandaloneSettingsAndBoundary() {
        val viewModel = CameraStudioViewModel(
            preferencesManager = null,
            projectRepository = null,
            initialProjectId = null
        )

        val initial = viewModel.uiState.value
        assertEquals(CameraStudioMode.VIDEO, initial.settingsSnapshot.activeMode)
        assertTrue(initial.isDefaultsLoaded)
        assertNull(initial.selectedProjectId)
        assertEquals(CameraLensFacing.BACK, initial.settingsSnapshot.videoSettings.lensFacing)

        viewModel.syncHardwareSelections(
            lensFacing = CameraLensFacing.FRONT,
            quality = CameraQuality.UHD_4K,
            frameRate = FrameRate.FPS_60,
            whiteBalance = WhiteBalanceMode.DAYLIGHT,
            isAudioEnabled = false
        )
        viewModel.setFramingGuide(FramingGuide.GUIDE_16_9)
        viewModel.setShowGrid(true)

        val updated = viewModel.uiState.value
        assertEquals(CameraLensFacing.FRONT, updated.settingsSnapshot.videoSettings.lensFacing)
        assertEquals(CameraQuality.UHD_4K, updated.settingsSnapshot.videoSettings.quality)
        assertEquals(FrameRate.FPS_60, updated.settingsSnapshot.videoSettings.frameRate)
        assertEquals(WhiteBalanceMode.DAYLIGHT, updated.settingsSnapshot.videoSettings.whiteBalance)
        assertFalse(updated.settingsSnapshot.videoSettings.isAudioEnabled)
        assertEquals(FramingGuide.GUIDE_16_9, updated.settingsSnapshot.videoSettings.framingGuide)
        assertTrue(updated.settingsSnapshot.videoSettings.showGrid)

        // Photo settings boundary remains cleanly isolated and unmodified by video capture tweaks
        assertEquals(CameraLensFacing.BACK, updated.settingsSnapshot.photoSettingsBoundary.lensFacing)

        // Project sync resolves initialProjectId or falls back to first active project
        val projects = listOf(
            ProjectEntity(id = "p1", name = "First"),
            ProjectEntity(id = "p2", name = "Second")
        )
        viewModel.syncAvailableProjects(projects, initialProjectId = "p2")
        assertEquals("p2", viewModel.uiState.value.selectedProjectId)

        // Recording review + discard cleanup
        val tempFile = File.createTempFile("cam_vm_test", ".mp4")
        tempFile.writeBytes(ByteArray(256))
        assertTrue(tempFile.exists())

        viewModel.onRecordingCompleted(
            RecordedVideoResult(
                file = tempFile,
                uriString = "file://${tempFile.absolutePath}",
                durationMs = 4000L,
                fileSize = 256L,
                width = 1920,
                height = 1080,
                thumbnailUriString = null
            )
        )
        assertNotNull(viewModel.uiState.value.reviewResult)

        viewModel.requestDiscardConfirmation(true)
        assertTrue(viewModel.uiState.value.showDiscardConfirmation)

        viewModel.discardReviewedRecording()
        val deadlineMs = System.currentTimeMillis() + 1000L
        while (tempFile.exists() && System.currentTimeMillis() < deadlineMs) {
            Thread.sleep(10L)
        }
        assertFalse(tempFile.exists())
        assertNull(viewModel.uiState.value.reviewResult)
        assertFalse(viewModel.uiState.value.showDiscardConfirmation)
    }

    @Test
    fun testTeleprompterStudioViewModelRecordingSyncAndDiscard() {
        val viewModel = TeleprompterStudioViewModel(projectRepository = null)

        val initial = viewModel.uiState.value
        assertFalse(initial.isCameraModeEnabled)
        assertTrue(initial.syncScrollWithRecording)
        assertFalse(initial.isAutoScrolling)

        viewModel.setCameraModeEnabled(true)
        assertTrue(viewModel.uiState.value.isCameraModeEnabled)

        // Synchronized auto-scroll starts on RECORDING and pauses on PAUSED / IDLE
        viewModel.onRecordingLifecycleEvent(RecordingState.RECORDING)
        assertTrue(viewModel.uiState.value.isAutoScrolling)

        viewModel.onRecordingLifecycleEvent(RecordingState.PAUSED)
        assertFalse(viewModel.uiState.value.isAutoScrolling)

        viewModel.onRecordingLifecycleEvent(RecordingState.RECORDING)
        assertTrue(viewModel.uiState.value.isAutoScrolling)

        viewModel.onRecordingLifecycleEvent(RecordingState.IDLE)
        assertFalse(viewModel.uiState.value.isAutoScrolling)

        // When syncScrollWithRecording is disabled, recording transitions do not override manual scroll
        viewModel.setSyncScrollWithRecording(false)
        viewModel.setAutoScrolling(true)
        viewModel.onRecordingLifecycleEvent(RecordingState.PAUSED)
        assertTrue(viewModel.uiState.value.isAutoScrolling)

        // Recording completion & discard cleanup
        val tempFile = File.createTempFile("prompter_vm_test", ".mp4")
        tempFile.writeBytes(ByteArray(512))
        assertTrue(tempFile.exists())

        viewModel.setSyncScrollWithRecording(true)
        viewModel.setCountdownState(isCountingDown = true, countdownValue = 2)
        viewModel.onRecordingCompleted(
            RecordedVideoResult(
                file = tempFile,
                uriString = "file://${tempFile.absolutePath}",
                durationMs = 8000L,
                fileSize = 512L,
                width = 1920,
                height = 1080,
                thumbnailUriString = null
            )
        )
        assertFalse(viewModel.uiState.value.isCountingDown)
        assertFalse(viewModel.uiState.value.isAutoScrolling)
        assertNotNull(viewModel.uiState.value.reviewResult)

        viewModel.discardReviewedRecording()
        assertFalse(tempFile.exists())
        assertNull(viewModel.uiState.value.reviewResult)
    }

    @Test
    fun testDecouplingLocalizationAcrossAllFiveLanguages() {
        val keys = listOf(
            "feature_desc_camera",
            "feature_desc_teleprompter",
            "tool_sub_camera",
            "tool_sub_teleprompter",
            "teleprompter_camera_mode",
            "teleprompter_start_recording",
            "teleprompter_stop_recording",
            "teleprompter_sync_scroll",
            "teleprompter_overlay_opacity",
            "teleprompter_save_and_edit",
            "teleprompter_capture_project",
            "teleprompter_camera_permission_hint",
            "camera_capture_project",
            "camera_standalone_ready"
        )

        AppLanguage.entries.forEach { lang ->
            keys.forEach { key ->
                val resolved = Strings.get(lang, key)
                assertTrue("Missing or blank key '$key' for ${lang.name}", resolved.isNotBlank())
                assertNotEquals("Fallback key returned for '$key' in ${lang.name}", key, resolved)
            }
            assertNotEquals(
                "Camera and teleprompter discovery descriptions should differ for ${lang.name}",
                Strings.get(lang, "feature_desc_camera"),
                Strings.get(lang, "feature_desc_teleprompter")
            )
        }

        assertFalse(
            Strings.get(AppLanguage.ENGLISH, "tool_sub_camera").lowercase().contains("teleprompter")
        )
    }
}
