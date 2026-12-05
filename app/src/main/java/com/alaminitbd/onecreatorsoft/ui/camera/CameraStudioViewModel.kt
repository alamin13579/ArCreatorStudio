package com.alaminitbd.onecreatorsoft.ui.camera

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.alaminitbd.onecreatorsoft.camera.VideoControlMode
import com.alaminitbd.onecreatorsoft.camera.VideoProControlState
import com.alaminitbd.onecreatorsoft.camera.VideoProSettings
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetrySnapshot
import com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectRepository
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.alaminitbd.onecreatorsoft.screenrecord.GalleryExportResult
import com.alaminitbd.onecreatorsoft.screenrecord.VideoGalleryExportHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * ViewModel for independent Camera Studio UI state, separate Video & Photo settings persistence,
 * standalone project resolution, and post-capture review/registration.
 * Does NOT hold LifecycleOwner, PreviewView, or Context references, and has zero Teleprompter dependencies.
 */
class CameraStudioViewModel(
    private val preferencesManager: PreferencesManager? = null,
    private val projectRepository: ProjectRepository? = null,
    initialProjectId: String? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CameraStudioUiState(selectedProjectId = initialProjectId)
    )
    val uiState: StateFlow<CameraStudioUiState> = _uiState.asStateFlow()

    private val videoProMutationLock = Any()
    private val videoProUserMutationVersion = AtomicLong(0L)
    private val videoProPersistPending = AtomicBoolean(false)
    private val videoProPersistRunning = AtomicBoolean(false)
    private var videoProRuntimeJob: Job? = null

    init {
        loadPersistedDefaults()
    }

    private fun loadPersistedDefaults() {
        val prefs = preferencesManager
        if (prefs == null) {
            _uiState.update { it.copy(isDefaultsLoaded = true) }
            return
        }
        val initialVideoProVersion = videoProUserMutationVersion.get()
        viewModelScope.launch {
            val savedVideo = runCatching { prefs.cameraVideoSettingsFlow.first() }
                .getOrDefault(CameraVideoSettings())
            val savedPhoto = runCatching { prefs.cameraPhotoSettingsFlow.first() }
                .getOrDefault(CameraPhotoSettings())
            val savedPro = runCatching { prefs.cameraPhotoProSettingsFlow.first() }
                .getOrDefault(PhotoProSettings())
            val savedVideoPro = runCatching { prefs.cameraVideoProSettingsFlow.first() }
                .getOrDefault(VideoProSettings())
                .let { PreferencesManager.sanitizeVideoProSettings(it) }
            synchronized(videoProMutationLock) {
                _uiState.update { state ->
                    val effectiveVideoPro = if (videoProUserMutationVersion.get() == initialVideoProVersion) {
                        savedVideoPro
                    } else {
                        state.settingsSnapshot.videoProSettings
                    }
                    state.copy(
                        settingsSnapshot = state.settingsSnapshot.copy(
                            videoSettings = savedVideo,
                            photoSettings = savedPhoto,
                            proSettings = savedPro,
                            videoProSettings = effectiveVideoPro
                        ),
                        isDefaultsLoaded = true
                    )
                }
            }
        }
    }

    fun setMode(mode: CameraStudioMode) {
        _uiState.update { state ->
            state.copy(
                settingsSnapshot = state.settingsSnapshot.copy(activeMode = mode)
            )
        }
    }

    fun selectProject(projectId: String?) {
        _uiState.update { it.copy(selectedProjectId = projectId) }
    }

    fun syncAvailableProjects(projects: List<ProjectEntity>, initialProjectId: String?) {
        val currentId = _uiState.value.selectedProjectId
        if (currentId == null && projects.isNotEmpty()) {
            val resolved = initialProjectId?.takeIf { id -> projects.any { it.id == id } }
                ?: projects.first().id
            _uiState.update { it.copy(selectedProjectId = resolved) }
        }
    }

    /**
     * Ensures Camera Studio can capture standalone even when no project exists yet,
     * without forcing an intrusive project creation dialog on screen launch.
     */
    suspend fun resolveOrCreateStandaloneProjectId(
        defaultProjectName: String,
        languageCode: String
    ): String? {
        val currentId = _uiState.value.selectedProjectId
        if (!currentId.isNullOrBlank()) return currentId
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

    // --- Independent Video Settings ---

    fun updateVideoSettings(transform: (CameraVideoSettings) -> CameraVideoSettings) {
        val updated = transform(_uiState.value.settingsSnapshot.videoSettings)
        _uiState.update { state ->
            state.copy(
                settingsSnapshot = state.settingsSnapshot.copy(videoSettings = updated)
            )
        }
        preferencesManager?.let { prefs ->
            viewModelScope.launch {
                runCatching { prefs.updateCameraVideoSettings(updated) }
            }
        }
    }

    fun setFramingGuide(guide: FramingGuide) {
        updateVideoSettings { it.copy(framingGuide = guide) }
    }

    fun setShowGrid(show: Boolean) {
        updateVideoSettings { it.copy(showGrid = show) }
    }

    fun toggleGrid() {
        updateVideoSettings { it.copy(showGrid = !it.showGrid) }
    }

    fun syncHardwareSelections(
        lensFacing: CameraLensFacing? = null,
        quality: CameraQuality? = null,
        frameRate: FrameRate? = null,
        whiteBalance: WhiteBalanceMode? = null,
        isAudioEnabled: Boolean? = null,
        mirrorFrontCamera: Boolean? = null,
        autoExportToGallery: Boolean? = null,
        stabilizationType: com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType? = null
    ) {
        updateVideoSettings { current ->
            current.copy(
                lensFacing = lensFacing ?: current.lensFacing,
                quality = quality ?: current.quality,
                frameRate = frameRate ?: current.frameRate,
                whiteBalance = whiteBalance ?: current.whiteBalance,
                isAudioEnabled = isAudioEnabled ?: current.isAudioEnabled,
                mirrorFrontCamera = mirrorFrontCamera ?: current.mirrorFrontCamera,
                autoExportToGallery = autoExportToGallery ?: current.autoExportToGallery,
                stabilizationType = stabilizationType ?: current.stabilizationType
            )
        }
    }

    fun setMirrorFrontCamera(enabled: Boolean) {
        updateVideoSettings { it.copy(mirrorFrontCamera = enabled) }
    }

    fun setAutoExportToGallery(enabled: Boolean) {
        updateVideoSettings { it.copy(autoExportToGallery = enabled) }
    }

    fun setVideoStabilizationType(type: com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType) {
        updateVideoSettings { it.copy(stabilizationType = type) }
    }

    // --- Independent Photo Settings ---

    fun updatePhotoSettings(transform: (CameraPhotoSettings) -> CameraPhotoSettings) {
        val updated = transform(_uiState.value.settingsSnapshot.photoSettings)
        _uiState.update { state ->
            state.copy(
                settingsSnapshot = state.settingsSnapshot.copy(photoSettings = updated)
            )
        }
        preferencesManager?.let { prefs ->
            viewModelScope.launch {
                runCatching { prefs.updateCameraPhotoSettings(updated) }
            }
        }
    }

    fun togglePhotoGrid() {
        updatePhotoSettings { it.copy(showGrid = !it.showGrid) }
    }

    fun setPhotoGrid(show: Boolean) {
        updatePhotoSettings { it.copy(showGrid = show) }
    }

    fun setPhotoFramingGuide(guide: FramingGuide) {
        updatePhotoSettings { it.copy(framingGuide = guide) }
    }

    fun setPhotoTimer(timer: PhotoTimerOption) {
        updatePhotoSettings { it.copy(timer = timer) }
    }

    fun setPhotoSaveDestination(dest: PhotoSaveDestination) {
        updatePhotoSettings { it.copy(saveDestination = dest) }
    }

    fun syncPhotoHardwareSelections(
        lensFacing: CameraLensFacing? = null,
        resolutionKey: String? = null,
        aspectRatio: PhotoAspectRatio? = null,
        flashMode: PhotoFlashMode? = null,
        captureQuality: PhotoCaptureQuality? = null
    ) {
        updatePhotoSettings { current ->
            current.copy(
                lensFacing = lensFacing ?: current.lensFacing,
                resolutionKey = resolutionKey ?: current.resolutionKey,
                aspectRatio = aspectRatio ?: current.aspectRatio,
                flashMode = flashMode ?: current.flashMode,
                captureQuality = captureQuality ?: current.captureQuality
            )
        }
    }

    // --- Independent Photo Pro Settings ---

    fun updateProSettings(transform: (PhotoProSettings) -> PhotoProSettings) {
        val current = _uiState.value.settingsSnapshot.proSettings
        val updated = transform(current)
        if (updated == current) return
        _uiState.update { state ->
            state.copy(
                settingsSnapshot = state.settingsSnapshot.copy(proSettings = updated)
            )
        }
        preferencesManager?.let { prefs ->
            viewModelScope.launch {
                runCatching { prefs.updateCameraPhotoProSettings(updated) }
            }
        }
    }

    fun syncProSettings(updated: PhotoProSettings) {
        updateProSettings { updated }
    }

    // --- Independent Video Pro Settings & Runtime Synchronization ---

    fun updateVideoProSettings(transform: (VideoProSettings) -> VideoProSettings) {
        synchronized(videoProMutationLock) {
            val current = _uiState.value.settingsSnapshot.videoProSettings
            val next = PreferencesManager.sanitizeVideoProSettings(transform(current))
            if (next == current) return
            videoProUserMutationVersion.incrementAndGet()
            _uiState.update { state ->
                state.copy(
                    settingsSnapshot = state.settingsSnapshot.copy(videoProSettings = next)
                )
            }
        }
        scheduleVideoProPersist()
    }

    private fun scheduleVideoProPersist() {
        val prefs = preferencesManager ?: return
        videoProPersistPending.set(true)
        if (!videoProPersistRunning.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                while (videoProPersistPending.getAndSet(false)) {
                    val latestToPersist = _uiState.value.settingsSnapshot.videoProSettings
                    try {
                        prefs.updateCameraVideoProSettings(latestToPersist)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        // Fail safely: UI state keeps sanitized settings in memory without crashing
                    }
                }
            } finally {
                videoProPersistRunning.set(false)
                if (videoProPersistPending.get() && isActive) {
                    scheduleVideoProPersist()
                }
            }
        }
    }

    fun setVideoControlMode(mode: VideoControlMode) {
        updateVideoProSettings { current ->
            if (mode == VideoControlMode.AUTO) {
                current.copy(
                    controlMode = VideoControlMode.AUTO,
                    manualIso = null,
                    manualShutterNs = null,
                    manualFocusDiopters = null,
                    aeLocked = false,
                    afLocked = false
                )
            } else {
                current.copy(controlMode = VideoControlMode.PRO)
            }
        }
    }

    fun setVideoProManualIso(iso: Int?) {
        updateVideoProSettings { current ->
            current.copy(
                controlMode = if (iso != null) VideoControlMode.PRO else current.controlMode,
                manualIso = iso,
                aeLocked = if (iso != null) false else current.aeLocked
            )
        }
    }

    fun setVideoProManualShutterNs(shutterNs: Long?) {
        updateVideoProSettings { current ->
            current.copy(
                controlMode = if (shutterNs != null) VideoControlMode.PRO else current.controlMode,
                manualShutterNs = shutterNs,
                aeLocked = if (shutterNs != null) false else current.aeLocked
            )
        }
    }

    fun setVideoProManualFocusDiopters(diopters: Float?) {
        updateVideoProSettings { current ->
            current.copy(
                controlMode = if (diopters != null) VideoControlMode.PRO else current.controlMode,
                manualFocusDiopters = diopters,
                afLocked = if (diopters != null) false else current.afLocked
            )
        }
    }

    fun setVideoProWhiteBalance(mode: VideoProWhiteBalanceMode) {
        updateVideoProSettings { current ->
            current.copy(whiteBalance = mode)
        }
    }

    fun setVideoProAeLocked(locked: Boolean) {
        updateVideoProSettings { current ->
            if (locked) {
                current.copy(
                    controlMode = VideoControlMode.PRO,
                    manualIso = null,
                    manualShutterNs = null,
                    aeLocked = true
                )
            } else {
                current.copy(aeLocked = false)
            }
        }
    }

    fun setVideoProAfLocked(locked: Boolean) {
        updateVideoProSettings { current ->
            if (locked) {
                current.copy(
                    controlMode = VideoControlMode.PRO,
                    manualFocusDiopters = null,
                    afLocked = true
                )
            } else {
                current.copy(afLocked = false)
            }
        }
    }

    fun resetVideoProToAuto() {
        updateVideoProSettings { VideoProSettings() }
    }

    fun bindVideoProRuntime(
        controlStateFlow: StateFlow<VideoProControlState>,
        telemetryFlow: StateFlow<VideoProTelemetrySnapshot>
    ) {
        videoProRuntimeJob?.cancel()
        videoProRuntimeJob = viewModelScope.launch {
            launch {
                controlStateFlow.collect { controlState ->
                    syncVideoProControlState(controlState)
                }
            }
            launch {
                telemetryFlow.collect { telemetry ->
                    syncVideoProTelemetry(telemetry)
                }
            }
        }
    }

    fun syncVideoProControlState(controlState: VideoProControlState) {
        _uiState.update { it.copy(videoProControlState = controlState) }
        if (controlState.didFallbackToAuto &&
            _uiState.value.settingsSnapshot.videoProSettings.controlMode == VideoControlMode.PRO
        ) {
            updateVideoProSettings { controlState.effectiveSettings }
        }
    }

    fun syncVideoProTelemetry(telemetry: VideoProTelemetrySnapshot) {
        _uiState.update { it.copy(videoProTelemetry = telemetry) }
    }

    // --- Countdown & Review States ---

    fun setCountdownState(isCountingDown: Boolean, value: Int) {
        _uiState.update { it.copy(isCountingDown = isCountingDown, countdownValue = value) }
    }

    fun onRecordingCompleted(result: RecordedVideoResult) {
        _uiState.update { it.copy(reviewResult = result, isCountingDown = false, countdownValue = 0) }
    }

    fun requestDiscardConfirmation(show: Boolean) {
        _uiState.update { it.copy(showDiscardConfirmation = show) }
    }

    fun discardReviewedRecording() {
        val res = _uiState.value.reviewResult
        _uiState.update { it.copy(reviewResult = null, showDiscardConfirmation = false) }
        if (res != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    if (res.file.exists()) res.file.delete()
                }
                deleteFileFromUriString(res.thumbnailUriString)
            }
        }
    }

    suspend fun saveReviewedRecording(projectId: String): Boolean {
        return saveReviewedRecordingWithOutcome(
            projectId = projectId,
            appContext = null,
            exportToGallery = false
        ).savedToProject
    }

    suspend fun saveReviewedRecordingWithOutcome(
        projectId: String,
        appContext: Context? = null,
        exportToGallery: Boolean = false
    ): VideoSaveOutcome {
        val repo = projectRepository ?: return VideoSaveOutcome(savedToProject = false)
        val result = _uiState.value.reviewResult ?: return VideoSaveOutcome(savedToProject = false)
        if (_uiState.value.isSavingMedia) return VideoSaveOutcome(savedToProject = false)
        _uiState.update { it.copy(isSavingMedia = true) }
        return try {
            val asset = repo.registerRecordedVideo(
                projectId = projectId,
                videoFile = result.file,
                durationMs = result.durationMs,
                width = result.width,
                height = result.height,
                metadataJson = result.metadataJson ?: "{}",
                precomputedThumbnailUri = result.thumbnailUriString
            )

            var galleryResult: GalleryExportResult? = null
            if (exportToGallery && appContext != null && result.file.exists()) {
                galleryResult = VideoGalleryExportHelper.exportCameraVideoToGallery(
                    context = appContext,
                    sourceFile = result.file,
                    displayName = result.file.name,
                    durationMs = result.durationMs
                )
            }

            _uiState.update { it.copy(reviewResult = null, isSavingMedia = false) }
            VideoSaveOutcome(
                savedToProject = true,
                assetId = asset.id,
                galleryExportResult = galleryResult
            )
        } catch (_: Exception) {
            _uiState.update { it.copy(isSavingMedia = false) }
            VideoSaveOutcome(savedToProject = false)
        }
    }

    suspend fun exportReviewedRecordingToGalleryOnly(appContext: Context): GalleryExportResult {
        val result = _uiState.value.reviewResult
            ?: return GalleryExportResult.Failure("No recorded video available to export.")
        return VideoGalleryExportHelper.exportCameraVideoToGallery(
            context = appContext,
            sourceFile = result.file,
            displayName = result.file.name,
            durationMs = result.durationMs
        )
    }

    // --- Photo Review, Project Registration & Optional MediaStore Export ---

    fun onPhotoCaptured(result: CapturedPhotoResult) {
        _uiState.update {
            it.copy(
                photoReviewResult = result,
                isCountingDown = false,
                countdownValue = 0
            )
        }
    }

    fun requestPhotoDiscardConfirmation(show: Boolean) {
        _uiState.update { it.copy(showPhotoDiscardConfirmation = show) }
    }

    fun discardReviewedPhoto() {
        val res = _uiState.value.photoReviewResult
        if (res != null) {
            if (res.file.exists()) res.file.delete()
            deleteFileFromUriString(res.thumbnailUriString)
        }
        _uiState.update { it.copy(photoReviewResult = null, showPhotoDiscardConfirmation = false) }
    }

    suspend fun saveReviewedPhoto(
        projectId: String,
        appContext: Context? = null,
        exportToGallery: Boolean = false
    ): PhotoSaveOutcome {
        val repo = projectRepository ?: return PhotoSaveOutcome(savedToProject = false)
        val result = _uiState.value.photoReviewResult ?: return PhotoSaveOutcome(savedToProject = false)
        if (_uiState.value.isSavingMedia) return PhotoSaveOutcome(savedToProject = false)

        _uiState.update { it.copy(isSavingMedia = true) }
        return try {
            val metadataJson = JSONObject().apply {
                put("source", "camera_studio_photo")
                put("aspectRatio", result.aspectRatio.label)
                put("flashMode", result.flashMode.name)
                put("orientationDegrees", result.orientationDegrees)
                put("format", result.format.label)
                put("controlMode", result.controlMode.name)
                result.appliedIso?.let { put("appliedIso", it) }
                result.appliedShutterNs?.let { put("appliedShutterNs", it) }
                result.appliedFocusDiopters?.let { put("appliedFocusDiopters", it.toDouble()) }
                put("appliedWhiteBalance", result.appliedWhiteBalance.name)
                put("isManualCaptureConfirmed", result.isManualCaptureConfirmed)
            }.toString()

            val asset = repo.registerCapturedPhoto(
                projectId = projectId,
                photoFile = result.file,
                width = result.width,
                height = result.height,
                metadataJson = metadataJson
            )
            // Clean up pending thumbnail cache now that project thumbnail is generated
            deleteFileFromUriString(result.thumbnailUriString)

            var galleryResult: GalleryExportResult? = null
            if (exportToGallery && appContext != null) {
                val committedPath = runCatching { Uri.parse(asset.localUri).path }.getOrNull()
                val committedFile = if (!committedPath.isNullOrBlank()) File(committedPath) else null
                if (committedFile != null && committedFile.exists()) {
                    galleryResult = withContext(Dispatchers.IO) {
                        ProjectStorageManager.exportPhotoToMediaStore(
                            context = appContext,
                            sourceFile = committedFile,
                            displayName = committedFile.name
                        )
                    }
                }
            }

            _uiState.update {
                it.copy(
                    photoReviewResult = null,
                    showPhotoDiscardConfirmation = false,
                    lastCapturedPhotoThumbnailUri = asset.thumbnailUri ?: asset.localUri,
                    isSavingMedia = false
                )
            }
            PhotoSaveOutcome(
                savedToProject = true,
                assetId = asset.id,
                galleryExportResult = galleryResult
            )
        } catch (_: Exception) {
            _uiState.update { it.copy(isSavingMedia = false) }
            PhotoSaveOutcome(savedToProject = false)
        }
    }

    private fun deleteFileFromUriString(uriString: String?) {
        uriString ?: return
        runCatching {
            val path = if (uriString.startsWith("file://")) {
                java.net.URI(uriString).path
            } else {
                Uri.parse(uriString)?.takeIf { it.scheme == "file" }?.path
            }
            if (!path.isNullOrBlank()) {
                val f = File(path)
                if (f.exists()) f.delete()
            }
        }
    }

    class Factory(
        private val preferencesManager: PreferencesManager,
        private val projectRepository: ProjectRepository,
        private val initialProjectId: String?
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CameraStudioViewModel(
                preferencesManager = preferencesManager,
                projectRepository = projectRepository,
                initialProjectId = initialProjectId
            ) as T
        }
    }
}

data class PhotoSaveOutcome(
    val savedToProject: Boolean,
    val assetId: String? = null,
    val galleryExportResult: GalleryExportResult? = null
)

data class VideoSaveOutcome(
    val savedToProject: Boolean,
    val assetId: String? = null,
    val galleryExportResult: GalleryExportResult? = null
)
