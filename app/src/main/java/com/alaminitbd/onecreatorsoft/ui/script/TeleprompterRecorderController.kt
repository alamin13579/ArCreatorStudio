package com.alaminitbd.onecreatorsoft.ui.script

import android.content.Context
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.alaminitbd.onecreatorsoft.camera.SharedCameraVideoEngine
import com.alaminitbd.onecreatorsoft.ui.camera.CameraLensFacing
import com.alaminitbd.onecreatorsoft.ui.camera.RecordedVideoResult
import com.alaminitbd.onecreatorsoft.ui.camera.RecordingState
import kotlinx.coroutines.flow.StateFlow

/**
 * Independent hardware controller for Teleprompter Studio video recording.
 * Uses the shared low-level SharedCameraVideoEngine with Teleprompter-owned
 * lifecycle and state (defaulting to FRONT camera for script delivery).
 */
class TeleprompterRecorderController(
    context: Context,
    lifecycleOwner: LifecycleOwner
) {
    private val engine = SharedCameraVideoEngine(
        context = context,
        lifecycleOwner = lifecycleOwner,
        initialLensFacing = CameraLensFacing.FRONT
    )

    val recordingState: StateFlow<RecordingState> = engine.recordingState
    val recordedDurationMs: StateFlow<Long> = engine.recordedDurationMs
    val currentLensFacing: StateFlow<CameraLensFacing> = engine.currentLensFacing
    val isAudioEnabled: StateFlow<Boolean> = engine.isAudioEnabled
    val storageWarning: StateFlow<String?> = engine.storageWarning

    fun initializePreview(previewView: PreviewView, onComplete: () -> Unit = {}) {
        engine.initializeCamera(previewView, onComplete)
    }

    fun flipCamera(previewView: PreviewView) {
        engine.flipCamera(previewView)
    }

    fun toggleAudio() {
        engine.toggleAudio()
    }

    fun startRecording(
        projectId: String,
        hasAudioPermission: Boolean,
        onRecordingStarted: () -> Unit = {},
        onRecordingPaused: () -> Unit = {},
        onRecordingResumed: () -> Unit = {},
        onRecordingCompleted: (RecordedVideoResult) -> Unit,
        onRecordingError: (String) -> Unit
    ) {
        engine.startRecording(
            projectId = projectId,
            hasAudioPermission = hasAudioPermission,
            filePrefix = "prompter_rec",
            onRecordingStarted = onRecordingStarted,
            onRecordingPaused = onRecordingPaused,
            onRecordingResumed = onRecordingResumed,
            onRecordingCompleted = onRecordingCompleted,
            onRecordingError = onRecordingError
        )
    }

    fun pauseRecording() = engine.pauseRecording()

    fun resumeRecording() = engine.resumeRecording()

    fun stopRecording() = engine.stopRecording()

    fun deactivateCameraPreview() = engine.unbindPreviewOnly()

    fun release() = engine.release()
}
