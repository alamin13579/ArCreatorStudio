package com.alaminitbd.onecreatorsoft.ui.script

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectRepository
import com.alaminitbd.onecreatorsoft.ui.camera.RecordedVideoResult
import com.alaminitbd.onecreatorsoft.ui.camera.RecordingState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

data class TeleprompterStudioUiState(
    val isCameraModeEnabled: Boolean = false,
    val syncScrollWithRecording: Boolean = true,
    val isAutoScrolling: Boolean = false,
    val isCountingDown: Boolean = false,
    val countdownValue: Int = 0,
    val selectedProjectId: String? = null,
    val reviewResult: RecordedVideoResult? = null,
    val showDiscardConfirmation: Boolean = false,
    val isSavingMedia: Boolean = false,
    val lastSavedProjectId: String? = null
)

/**
 * Pure ViewModel for Teleprompter Studio reading + dedicated recording coordination.
 * Completely independent from CameraStudioScreen / CameraStudioViewModel.
 */
class TeleprompterStudioViewModel(
    private val projectRepository: ProjectRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(TeleprompterStudioUiState())
    val uiState: StateFlow<TeleprompterStudioUiState> = _uiState.asStateFlow()

    fun setCameraModeEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isCameraModeEnabled = enabled) }
    }

    fun setSyncScrollWithRecording(sync: Boolean) {
        _uiState.update { it.copy(syncScrollWithRecording = sync) }
    }

    fun setAutoScrolling(scrolling: Boolean) {
        _uiState.update { it.copy(isAutoScrolling = scrolling) }
    }

    fun toggleAutoScrolling() {
        _uiState.update { it.copy(isAutoScrolling = !it.isAutoScrolling) }
    }

    fun selectProject(projectId: String?) {
        _uiState.update { it.copy(selectedProjectId = projectId) }
    }

    fun syncAvailableProjects(projects: List<ProjectEntity>) {
        if (_uiState.value.selectedProjectId == null && projects.isNotEmpty()) {
            _uiState.update { it.copy(selectedProjectId = projects.first().id) }
        }
    }

    suspend fun resolveOrCreateTeleprompterProjectId(
        defaultProjectName: String,
        languageCode: String
    ): String? {
        val current = _uiState.value.selectedProjectId
        if (!current.isNullOrBlank()) return current
        val repo = projectRepository ?: return null
        val created = repo.createProject(
            name = defaultProjectName,
            description = "",
            projectType = "video",
            language = languageCode
        )
        _uiState.update { it.copy(selectedProjectId = created.id) }
        return created.id
    }

    fun setCountdownState(isCountingDown: Boolean, countdownValue: Int) {
        _uiState.update {
            it.copy(
                isCountingDown = isCountingDown,
                countdownValue = countdownValue
            )
        }
    }

    /**
     * Synchronizes teleprompter auto-scroll state with recording lifecycle transitions.
     */
    fun onRecordingLifecycleEvent(newState: RecordingState) {
        val sync = _uiState.value.syncScrollWithRecording
        if (!sync) return
        when (newState) {
            RecordingState.RECORDING -> _uiState.update { it.copy(isAutoScrolling = true) }
            RecordingState.PAUSED,
            RecordingState.FINALIZING,
            RecordingState.IDLE -> _uiState.update { it.copy(isAutoScrolling = false) }
            RecordingState.COUNTDOWN -> Unit
        }
    }

    fun onRecordingCompleted(result: RecordedVideoResult) {
        _uiState.update {
            it.copy(
                isCountingDown = false,
                countdownValue = 0,
                isAutoScrolling = if (it.syncScrollWithRecording) false else it.isAutoScrolling,
                reviewResult = result
            )
        }
    }

    fun onRecordingFailed() {
        _uiState.update {
            it.copy(
                isCountingDown = false,
                countdownValue = 0,
                isAutoScrolling = if (it.syncScrollWithRecording) false else it.isAutoScrolling
            )
        }
    }

    fun requestDiscardConfirmation(show: Boolean) {
        _uiState.update { it.copy(showDiscardConfirmation = show) }
    }

    fun discardReviewedRecording() {
        val res = _uiState.value.reviewResult
        if (res != null) {
            if (res.file.exists()) res.file.delete()
            res.thumbnailUriString?.let { tStr ->
                runCatching {
                    val tUri = Uri.parse(tStr)
                    if (tUri.scheme == "file") {
                        val tFile = File(tUri.path ?: "")
                        if (tFile.exists()) tFile.delete()
                    }
                }
            }
        }
        _uiState.update { it.copy(reviewResult = null, showDiscardConfirmation = false) }
    }

    suspend fun saveReviewedRecording(projectId: String): Boolean {
        val repo = projectRepository ?: return false
        val result = _uiState.value.reviewResult ?: return false
        if (_uiState.value.isSavingMedia) return false
        _uiState.update { it.copy(isSavingMedia = true) }
        return try {
            repo.registerRecordedVideo(
                projectId = projectId,
                videoFile = result.file,
                durationMs = result.durationMs,
                width = result.width,
                height = result.height
            )
            _uiState.update {
                it.copy(
                    reviewResult = null,
                    isSavingMedia = false,
                    lastSavedProjectId = projectId
                )
            }
            true
        } catch (_: Exception) {
            _uiState.update { it.copy(isSavingMedia = false) }
            false
        }
    }

    class Factory(
        private val projectRepository: ProjectRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TeleprompterStudioViewModel(projectRepository = projectRepository) as T
        }
    }
}
