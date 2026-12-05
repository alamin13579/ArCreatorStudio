package com.alaminitbd.onecreatorsoft

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.screenrecord.CompletedScreenRecording
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordAudioMode
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordQuality
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecordState
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderDimensionHelper
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderService
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderStateHolder
import com.alaminitbd.onecreatorsoft.ui.screens.buildHomeTools
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScreenRecorderRobolectricTest {

    @Before
    fun resetHolderBefore() {
        ScreenRecorderStateHolder.clearCompletedAndReset()
    }

    @After
    fun resetHolderAfter() {
        ScreenRecorderStateHolder.clearCompletedAndReset()
    }

    @Test
    fun `dimension helper produces 16-aligned portrait and landscape sizes without upscaling`() {
        val (pW, pH) = ScreenRecorderDimensionHelper.computeAlignedSize(1080, 2400, ScreenRecordQuality.HD_720P)
        assertTrue("Expected portrait height >= width", pH >= pW)
        assertEquals(0, pW % 16)
        assertEquals(0, pH % 16)
        assertTrue(pH <= 1280)

        val (lW, lH) = ScreenRecorderDimensionHelper.computeAlignedSize(2400, 1080, ScreenRecordQuality.SD_480P)
        assertTrue("Expected landscape width >= height", lW >= lH)
        assertEquals(0, lW % 16)
        assertEquals(0, lH % 16)
        assertTrue(lW <= 854)

        val (noUpscaleW, noUpscaleH) = ScreenRecorderDimensionHelper.computeAlignedSize(720, 1280, ScreenRecordQuality.FHD_1080P)
        assertEquals(720, noUpscaleW)
        assertEquals(1280, noUpscaleH)
    }

    @Test
    fun `storage sufficiency guard enforces 50MB minimum`() {
        assertFalse(ScreenRecorderDimensionHelper.hasSufficientStorage(10L * 1024L * 1024L))
        assertTrue(ScreenRecorderDimensionHelper.hasSufficientStorage(ScreenRecorderDimensionHelper.MIN_REQUIRED_STORAGE_BYTES))
    }

    @Test
    fun `state holder prevents duplicate active sessions and resets cleanly`() {
        assertTrue(ScreenRecorderStateHolder.canStartNewSession())
        assertTrue(ScreenRecorderStateHolder.tryAcquireSession("proj-1"))
        assertEquals(ScreenRecordState.PREPARING, ScreenRecorderStateHolder.state.value)

        // Duplicate start blocked during PREPARING, RECORDING, FINALIZING
        assertFalse(ScreenRecorderStateHolder.canStartNewSession())
        assertFalse(ScreenRecorderStateHolder.tryAcquireSession("proj-2"))

        ScreenRecorderStateHolder.markRecording()
        assertFalse(ScreenRecorderStateHolder.tryAcquireSession("proj-2"))

        ScreenRecorderStateHolder.markFinalizing()
        assertFalse(ScreenRecorderStateHolder.tryAcquireSession("proj-2"))

        ScreenRecorderStateHolder.markCompleted(
            CompletedScreenRecording(
                file = File("dummy.mp4"),
                projectId = "proj-1",
                durationMs = 5000L,
                width = 720,
                height = 1280,
                fileSizeBytes = 1024L,
                hadMicrophoneAudio = false
            )
        )
        assertEquals(ScreenRecordState.COMPLETED, ScreenRecorderStateHolder.state.value)
        assertTrue(ScreenRecorderStateHolder.canStartNewSession())

        ScreenRecorderStateHolder.clearCompletedAndReset()
        assertEquals(ScreenRecordState.IDLE, ScreenRecorderStateHolder.state.value)
        assertNull(ScreenRecorderStateHolder.completedRecording.value)
    }

    @Test
    fun `android 14 plus foregroundServiceType omits microphone when ungranted or disabled`() {
        val videoOnly = ScreenRecorderService.resolveForegroundServiceType(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            wantsMicrophone = false,
            hasRecordAudioPermission = true
        )
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION, videoOnly)

        val micDenied = ScreenRecorderService.resolveForegroundServiceType(
            sdkInt = Build.VERSION_CODES.VANILLA_ICE_CREAM,
            wantsMicrophone = true,
            hasRecordAudioPermission = false
        )
        assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION, micDenied)

        val micGranted = ScreenRecorderService.resolveForegroundServiceType(
            sdkInt = Build.VERSION_CODES.VANILLA_ICE_CREAM,
            wantsMicrophone = true,
            hasRecordAudioPermission = true
        )
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            micGranted
        )
    }

    @Test
    fun `service rejects missing consent cleanly and destroys without leak`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = Robolectric.buildService(ScreenRecorderService::class.java)
        val service = controller.create().get()

        // Missing projection consent -> safe error state, no crash
        val badIntent = Intent(context, ScreenRecorderService::class.java).apply {
            action = ScreenRecorderService.ACTION_START
            putExtra(ScreenRecorderService.EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            putExtra(ScreenRecorderService.EXTRA_PROJECT_ID, "proj-1")
            putExtra(ScreenRecorderService.EXTRA_AUDIO_MODE, ScreenRecordAudioMode.VIDEO_ONLY.name)
        }
        service.onStartCommand(badIntent, 0, 1)
        assertEquals(ScreenRecordState.ERROR, ScreenRecorderStateHolder.state.value)
        assertNotNull(ScreenRecorderStateHolder.errorMessage.value)

        // ACTION_STOP when idle is a safe no-op cleanup
        service.onStartCommand(ScreenRecorderService.createStopIntent(context), 0, 2)
        controller.destroy()
    }

    @Test
    fun `phase 052 localization keys exist in all 5 languages and screen recorder is in home tools`() {
        val keys = listOf(
            "script_import_success",
            "script_import_failed",
            "white_balance",
            "unsupported",
            "wb_auto",
            "wb_daylight",
            "wb_cloudy",
            "wb_tungsten",
            "wb_fluorescent",
            "refresh",
            "dismiss",
            "camera_mic_input_title",
            "camera_mic_open_test",
            "camera_mic_none_detected",
            "camera_mic_disconnected_banner",
            "camera_mic_silent",
            "camera_mic_permission_needed",
            "camera_mic_status_builtin",
            "camera_mic_status_external_policy",
            "camera_mic_status_bluetooth_limited",
            "camera_mic_policy_note",
            "camera_mic_bluetooth_limitation",
            "tool_screen_recorder",
            "screen_recorder_title",
            "screen_rec_quality_1080p",
            "screen_rec_quality_720p",
            "screen_rec_quality_480p",
            "screen_rec_audio_none",
            "screen_rec_audio_mic",
            "screen_rec_audio_label",
            "screen_rec_quality_label",
            "screen_rec_pick_or_create_project",
            "screen_rec_ready_title",
            "screen_rec_ready_subtitle",
            "screen_rec_start_btn",
            "screen_rec_stop_btn",
            "screen_rec_preparing",
            "screen_rec_finalizing",
            "screen_rec_already_active",
            "screen_rec_consent_denied",
            "screen_rec_low_storage",
            "screen_rec_mic_fallback",
            "screen_rec_audio_limitation_note"
        )
        for (lang in AppLanguage.values()) {
            val tools = buildHomeTools(lang)
            val srTool = tools.firstOrNull { it.id == "screen_recorder" }
            assertNotNull("Missing screen_recorder tool in $lang", srTool)
            assertFalse(srTool!!.isSoon)
            assertFalse(srTool.isOnline)

            for (key in keys) {
                val resolved = Strings.get(lang, key)
                assertFalse("Empty string for $lang.$key", resolved.isBlank())
                assertNotEquals("Unresolved key $lang.$key", key, resolved)
            }
        }
    }
}
