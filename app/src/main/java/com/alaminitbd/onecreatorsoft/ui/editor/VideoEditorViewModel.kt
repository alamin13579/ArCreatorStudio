package com.alaminitbd.onecreatorsoft.ui.editor

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.ProjectRepository
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class VideoEditorViewModel(
    private val context: Context,
    private val projectId: String,
    private val database: AppDatabase
) : ViewModel() {

    private val repository = VideoEditorRepository(context, database)
    private val projectRepository = ProjectRepository(
        context = context,
        projectDao = database.projectDao(),
        scriptDao = database.scriptDao()
    )
    private val renderEngine = VideoRenderEngine(context)

    private val _state = MutableStateFlow(VideoEditorState(projectId = projectId, projectName = "Loading..."))
    val state: StateFlow<VideoEditorState> = _state.asStateFlow()

    val projectMediaAssets = database.projectDao().getMediaAssetsForProject(projectId)

    init {
        loadProjectData()
    }

    private fun loadProjectData() {
        viewModelScope.launch {
            if (projectId.isNotBlank()) {
                runCatching { database.projectDao().markProjectOpened(projectId) }
            }
            val project = database.projectDao().getProjectById(projectId)
            val fullData = repository.loadFullTimeline(projectId)
            val normalizedClips = TimelinePlanValidator.recalculateTimelineOffsets(fullData.clips)
            val totalDur = normalizedClips.sumOf { it.durationMs }

            _state.update {
                it.copy(
                    projectName = project?.name ?: "AR Creator Project",
                    clips = normalizedClips,
                    textOverlays = fullData.textOverlays,
                    imageOverlays = fullData.imageOverlays,
                    subtitles = fullData.subtitles,
                    audioTracks = fullData.audioTracks,
                    selectedClipId = normalizedClips.firstOrNull()?.id,
                    totalDurationMs = totalDur
                )
            }
        }
    }

    fun addClipToTimeline(asset: MediaAssetEntity) {
        viewModelScope.launch {
            val inspectedDuration = if (asset.duration > 0L) asset.duration else {
                withContext(Dispatchers.IO) { MediaInspector.inspect(context, asset.localUri)?.durationMs ?: 5000L }
            }
            val safeDuration = inspectedDuration.coerceAtLeast(500L)
            val currentClips = _state.value.clips
            val newClip = TimelineClip(
                id = UUID.randomUUID().toString(),
                mediaAssetId = asset.id,
                mediaUri = asset.localUri,
                displayName = asset.displayName,
                mediaType = asset.mediaType,
                startTimeMs = 0L,
                endTimeMs = safeDuration,
                timelineStartMs = currentClips.sumOf { it.durationMs },
                durationMs = safeDuration
            )
            pushUndo(currentClips)
            updateClipsAndSave(currentClips + newClip)
            _state.update { it.copy(selectedClipId = newClip.id) }
        }
    }

    fun importVideoUriToTimeline(uri: Uri) {
        viewModelScope.launch {
            val inspection = withContext(Dispatchers.IO) { MediaInspector.inspect(context, uri.toString()) }
            val name = inspection?.displayName ?: resolveDisplayName(uri)
            val asset = projectRepository.importMedia(
                projectId = projectId,
                sourceUri = uri,
                fileName = name,
                mediaType = MediaType.VIDEO,
                mimeType = inspection?.videoMime ?: "video/mp4",
                fileSize = inspection?.fileSizeBytes ?: 0L,
                duration = inspection?.durationMs ?: 5000L,
                width = inspection?.orientedWidth ?: 0,
                height = inspection?.orientedHeight ?: 0
            )
            addClipToTimeline(asset)
        }
    }

    fun removeClip(clipId: String) {
        viewModelScope.launch {
            val currentClips = _state.value.clips
            val updated = currentClips.filter { it.id != clipId }
            pushUndo(currentClips)
            updateClipsAndSave(updated)
            _state.update { s ->
                if (s.selectedClipId == clipId) s.copy(selectedClipId = updated.firstOrNull()?.id) else s
            }
        }
    }

    fun reorderClips(newClips: List<TimelineClip>) {
        viewModelScope.launch {
            pushUndo(_state.value.clips)
            updateClipsAndSave(newClips)
        }
    }

    fun trimClip(clipId: String, newStartMs: Long, newEndMs: Long) {
        viewModelScope.launch {
            val currentClips = _state.value.clips
            val updated = currentClips.map { clip ->
                if (clip.id == clipId) {
                    val safeStart = newStartMs.coerceAtLeast(0L)
                    val safeEnd = newEndMs.coerceAtLeast(safeStart + 500L)
                    val newDur = ((safeEnd - safeStart) / clip.speed.coerceIn(0.25f, 4.0f)).toLong().coerceAtLeast(250L)
                    clip.copy(startTimeMs = safeStart, endTimeMs = safeEnd, durationMs = newDur)
                } else clip
            }
            pushUndo(currentClips)
            updateClipsAndSave(updated)
        }
    }

    fun splitClip(clipId: String, splitPositionMs: Long) {
        viewModelScope.launch {
            val currentClips = TimelinePlanValidator.recalculateTimelineOffsets(_state.value.clips)
            val clipIndex = currentClips.indexOfFirst { it.id == clipId }
            if (clipIndex == -1) return@launch
            val clip = currentClips[clipIndex]

            val relTimelinePos = splitPositionMs - clip.timelineStartMs
            val effectiveRel = if (relTimelinePos in 300L..(clip.durationMs - 300L)) {
                relTimelinePos
            } else {
                clip.durationMs / 2L
            }
            if (effectiveRel < 250L || (clip.durationMs - effectiveRel) < 250L) return@launch

            val sourceDeltaMs = (effectiveRel * clip.speed.coerceIn(0.25f, 4.0f)).toLong()
            val sourceSplitMs = (clip.startTimeMs + sourceDeltaMs).coerceIn(clip.startTimeMs + 250L, clip.endTimeMs - 250L)

            val firstPart = clip.copy(
                id = UUID.randomUUID().toString(),
                endTimeMs = sourceSplitMs,
                durationMs = effectiveRel
            )
            val secondPart = clip.copy(
                id = UUID.randomUUID().toString(),
                startTimeMs = sourceSplitMs,
                durationMs = (clip.durationMs - effectiveRel).coerceAtLeast(250L)
            )

            val updated = currentClips.toMutableList().apply {
                removeAt(clipIndex)
                add(clipIndex, secondPart)
                add(clipIndex, firstPart)
            }

            pushUndo(currentClips)
            updateClipsAndSave(updated)
            _state.update { it.copy(selectedClipId = firstPart.id) }
        }
    }

    fun updateClipSpeed(clipId: String, speed: Float) {
        viewModelScope.launch {
            val clampedSpeed = speed.coerceIn(0.25f, 4.0f)
            val currentClips = _state.value.clips
            val updated = currentClips.map { clip ->
                if (clip.id == clipId) {
                    val sourceSpan = (clip.endTimeMs - clip.startTimeMs).coerceAtLeast(500L)
                    val adjustedDur = (sourceSpan / clampedSpeed).toLong().coerceAtLeast(250L)
                    clip.copy(speed = clampedSpeed, durationMs = adjustedDur)
                } else clip
            }
            pushUndo(currentClips)
            updateClipsAndSave(updated)
        }
    }

    fun updateClipRotation(clipId: String, rotation: Int) {
        viewModelScope.launch {
            val currentClips = _state.value.clips
            val updated = currentClips.map { clip ->
                if (clip.id == clipId) clip.copy(rotation = ((rotation % 360) + 360) % 360) else clip
            }
            pushUndo(currentClips)
            updateClipsAndSave(updated)
        }
    }

    fun updateClipCrop(clipId: String, ratio: String) {
        viewModelScope.launch {
            val currentClips = _state.value.clips
            val updated = currentClips.map { clip ->
                if (clip.id == clipId) clip.copy(cropRatio = ratio) else clip
            }
            pushUndo(currentClips)
            updateClipsAndSave(updated)
        }
    }

    fun updateClipAudio(clipId: String, volume: Float, isMuted: Boolean) {
        viewModelScope.launch {
            val currentClips = _state.value.clips
            val updated = currentClips.map { clip ->
                if (clip.id == clipId) clip.copy(volume = volume.coerceIn(0f, 1.5f), isMuted = isMuted) else clip
            }
            pushUndo(currentClips)
            updateClipsAndSave(updated)
        }
    }

    fun updateClipEffects(
        clipId: String,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        colorFilter: String
    ) {
        viewModelScope.launch {
            val currentClips = _state.value.clips
            val updated = currentClips.map { clip ->
                if (clip.id == clipId) {
                    clip.copy(
                        brightness = brightness.coerceIn(-0.5f, 0.5f),
                        contrast = contrast.coerceIn(-0.5f, 0.5f),
                        saturation = saturation.coerceIn(-100f, 100f),
                        colorFilter = colorFilter
                    )
                } else clip
            }
            pushUndo(currentClips)
            updateClipsAndSave(updated)
        }
    }

    fun updateClipTransition(clipId: String, transition: String, durationMs: Long = 500L) {
        viewModelScope.launch {
            val currentClips = _state.value.clips
            val updated = currentClips.map { clip ->
                if (clip.id == clipId) {
                    clip.copy(
                        transition = transition,
                        transitionDurationMs = durationMs.coerceIn(200L, 2000L)
                    )
                } else clip
            }
            pushUndo(currentClips)
            updateClipsAndSave(updated)
        }
    }

    fun selectClip(clipId: String?) {
        _state.update { it.copy(selectedClipId = clipId) }
    }

    fun selectTool(tool: String) {
        _state.update { it.copy(selectedTool = tool) }
    }

    fun seekTo(positionMs: Long) {
        _state.update { it.copy(currentPositionMs = positionMs.coerceIn(0L, it.totalDurationMs.coerceAtLeast(0L))) }
    }

    fun togglePlayPause() {
        _state.update { it.copy(isPlaying = !it.isPlaying) }
    }

    fun addTextOverlay(
        text: String,
        startMs: Long,
        endMs: Long,
        xPos: Float = 0.5f,
        yPos: Float = 0.8f,
        fontSize: Float = 24f,
        textColor: Long = 0xFFFFFFFF
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart + 500L)
        val overlay = TextOverlay(
            id = UUID.randomUUID().toString(),
            text = cleanText,
            startMs = safeStart,
            endMs = safeEnd,
            xPos = xPos.coerceIn(0.1f, 0.9f),
            yPos = yPos.coerceIn(0.1f, 0.9f),
            fontSize = fontSize.coerceIn(14f, 48f),
            textColor = textColor
        )
        viewModelScope.launch {
            val updated = _state.value.textOverlays + overlay
            _state.update { it.copy(textOverlays = updated, selectedTextOverlayId = overlay.id) }
            persistExtendedState()
        }
    }

    fun removeTextOverlay(id: String) {
        viewModelScope.launch {
            val updated = _state.value.textOverlays.filter { it.id != id }
            _state.update { it.copy(textOverlays = updated) }
            persistExtendedState()
        }
    }

    fun importImageOverlay(uri: Uri) {
        viewModelScope.launch {
            val name = resolveDisplayName(uri)
            val asset = projectRepository.importMedia(
                projectId = projectId,
                sourceUri = uri,
                fileName = name,
                mediaType = MediaType.IMAGE,
                mimeType = context.contentResolver.getType(uri) ?: "image/png"
            )
            addProjectAssetAsImageOverlay(asset)
        }
    }

    fun addProjectAssetAsImageOverlay(asset: MediaAssetEntity) {
        viewModelScope.launch {
            val endTime = _state.value.totalDurationMs.coerceAtLeast(3000L)
            val item = ImageOverlayItem(
                id = UUID.randomUUID().toString(),
                imageUri = asset.localUri,
                displayName = asset.displayName,
                startMs = 0L,
                endMs = endTime
            )
            val updated = _state.value.imageOverlays + item
            _state.update { it.copy(imageOverlays = updated, selectedImageOverlayId = item.id) }
            persistExtendedState()
        }
    }

    fun updateImageOverlay(overlay: ImageOverlayItem) {
        viewModelScope.launch {
            val updated = _state.value.imageOverlays.map { if (it.id == overlay.id) overlay else it }
            _state.update { it.copy(imageOverlays = updated) }
            persistExtendedState()
        }
    }

    fun removeImageOverlay(id: String) {
        viewModelScope.launch {
            val updated = _state.value.imageOverlays.filter { it.id != id }
            _state.update { it.copy(imageOverlays = updated) }
            persistExtendedState()
        }
    }

    fun addSubtitle(text: String, startMs: Long, endMs: Long) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart + 500L)
        val seg = SubtitleSegment(
            id = UUID.randomUUID().toString(),
            text = clean,
            startMs = safeStart,
            endMs = safeEnd
        )
        viewModelScope.launch {
            val updated = _state.value.subtitles + seg
            _state.update { it.copy(subtitles = updated) }
            persistExtendedState()
        }
    }

    fun removeSubtitle(id: String) {
        viewModelScope.launch {
            val updated = _state.value.subtitles.filter { it.id != id }
            _state.update { it.copy(subtitles = updated) }
            persistExtendedState()
        }
    }

    fun importBgmUri(uri: Uri) {
        viewModelScope.launch {
            val inspection = withContext(Dispatchers.IO) { MediaInspector.inspect(context, uri.toString()) }
            val name = inspection?.displayName ?: resolveDisplayName(uri)
            val asset = projectRepository.importMedia(
                projectId = projectId,
                sourceUri = uri,
                fileName = name,
                mediaType = MediaType.AUDIO,
                mimeType = inspection?.audioMime ?: "audio/mp4",
                fileSize = inspection?.fileSizeBytes ?: 0L,
                duration = inspection?.durationMs ?: 5000L
            )
            addProjectAudioAsBgm(asset)
        }
    }

    fun addProjectAudioAsBgm(asset: MediaAssetEntity) {
        viewModelScope.launch {
            val dur = if (asset.duration > 0L) asset.duration else {
                withContext(Dispatchers.IO) { MediaInspector.inspect(context, asset.localUri)?.durationMs ?: 5000L }
            }
            val track = AudioTrackItem(
                id = UUID.randomUUID().toString(),
                mediaUri = asset.localUri,
                displayName = asset.displayName,
                timelineStartMs = 0L,
                durationMs = dur,
                volume = 0.65f,
                isMuted = false,
                trimStartMs = 0L,
                trimEndMs = dur,
                loopToMatchTimeline = true
            )
            val updated = _state.value.audioTracks + track
            _state.update { it.copy(audioTracks = updated, selectedAudioTrackId = track.id) }
            persistExtendedState()
        }
    }

    fun updateBgmTrack(track: AudioTrackItem) {
        viewModelScope.launch {
            val updated = _state.value.audioTracks.map { if (it.id == track.id) track else it }
            _state.update { it.copy(audioTracks = updated) }
            persistExtendedState()
        }
    }

    fun removeBgmTrack(id: String) {
        viewModelScope.launch {
            val updated = _state.value.audioTracks.filter { it.id != id }
            _state.update { it.copy(audioTracks = updated) }
            persistExtendedState()
        }
    }

    fun buildExportParityReport(
        resolutionLabel: String,
        quality: CompressionQualityPreset = CompressionQualityPreset.BALANCED
    ): TimelineParityReport {
        val current = _state.value
        val request = VideoExportRequest(
            projectId = projectId,
            clips = current.clips,
            textOverlays = current.textOverlays,
            imageOverlays = current.imageOverlays,
            subtitles = current.subtitles,
            audioTracks = current.audioTracks,
            resolutionLabel = resolutionLabel,
            qualityPreset = quality
        )
        return TimelinePlanValidator.validateExportRequest(
            request = request,
            availableBytes = ProjectStorageManager.getAvailableStorageBytes(context),
            isUriAccessible = { ProjectStorageManager.isMediaAccessible(context, it) }
        )
    }

    fun undo() {
        val undoStack = _state.value.undoStack
        if (undoStack.isEmpty()) return
        val previous = TimelinePlanValidator.recalculateTimelineOffsets(undoStack.last())
        val current = _state.value.clips
        _state.update {
            it.copy(
                clips = previous,
                undoStack = undoStack.dropLast(1),
                redoStack = listOf(current) + it.redoStack,
                totalDurationMs = previous.sumOf { c -> c.durationMs }
            )
        }
        viewModelScope.launch { persistExtendedState() }
    }

    fun redo() {
        val redoStack = _state.value.redoStack
        if (redoStack.isEmpty()) return
        val next = TimelinePlanValidator.recalculateTimelineOffsets(redoStack.first())
        val current = _state.value.clips
        _state.update {
            it.copy(
                clips = next,
                redoStack = redoStack.drop(1),
                undoStack = it.undoStack + listOf(current),
                totalDurationMs = next.sumOf { c -> c.durationMs }
            )
        }
        viewModelScope.launch { persistExtendedState() }
    }

    private fun pushUndo(clips: List<TimelineClip>) {
        _state.update { it.copy(undoStack = it.undoStack + listOf(clips), redoStack = emptyList()) }
    }

    private suspend fun updateClipsAndSave(clips: List<TimelineClip>) {
        val normalized = TimelinePlanValidator.recalculateTimelineOffsets(clips)
        val totalDur = normalized.sumOf { it.durationMs }
        _state.update { it.copy(clips = normalized, totalDurationMs = totalDur) }
        persistExtendedState(normalized)
    }

    private suspend fun persistExtendedState(clipsOverride: List<TimelineClip>? = null) {
        val current = _state.value
        repository.saveFullTimeline(
            projectId = projectId,
            clips = clipsOverride ?: current.clips,
            textOverlays = current.textOverlays,
            imageOverlays = current.imageOverlays,
            subtitles = current.subtitles,
            audioTracks = current.audioTracks
        )
    }

    fun exportVideo(
        resolution: String,
        quality: CompressionQualityPreset = CompressionQualityPreset.BALANCED,
        onComplete: (File?) -> Unit
    ) {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            _state.update { it.copy(isExporting = false, errorMessage = "Authentication required to export video.") }
            onComplete(null)
            return
        }
        viewModelScope.launch {
            val current = _state.value
            _state.update {
                it.copy(
                    isExporting = true,
                    exportProgress = 0f,
                    exportStatusMessage = "Preparing Media3 export...",
                    errorMessage = "",
                    lastExportedFilePath = null,
                    lastExportParityWarnings = emptyList()
                )
            }

            val request = VideoExportRequest(
                projectId = projectId,
                clips = current.clips,
                textOverlays = current.textOverlays,
                imageOverlays = current.imageOverlays,
                subtitles = current.subtitles,
                audioTracks = current.audioTracks,
                resolutionLabel = resolution,
                qualityPreset = quality,
                allowLegacyFallbackIfSimple = true
            )

            val outcome = renderEngine.renderExportWithOutcome(request) { progress, msg ->
                _state.update { it.copy(exportProgress = progress, exportStatusMessage = msg) }
            }

            val file = outcome.outputFile
            if (file != null && file.exists() && file.length() > 0L) {
                val finalDur = outcome.durationMs.takeIf { it > 0L } ?: current.totalDurationMs
                repository.registerExport(
                    projectId = projectId,
                    file = file,
                    resolution = resolution,
                    durationMs = finalDur,
                    exportFormatTag = "VIDEO_MP4",
                    pipelineLabel = outcome.pipelineUsed.label
                )
                _state.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = 1.0f,
                        exportStatusMessage = "Export saved via ${outcome.pipelineUsed.label}!",
                        lastExportedFilePath = file.absolutePath,
                        lastExportPipelineUsed = outcome.pipelineUsed.label,
                        lastExportParityWarnings = outcome.warnings,
                        errorMessage = ""
                    )
                }
                onComplete(file)
            } else {
                _state.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = 0f,
                        exportStatusMessage = if (outcome.wasCancelled) "Export cancelled" else "",
                        lastExportParityWarnings = outcome.warnings,
                        errorMessage = outcome.errorMessage ?: "Export rendering failed."
                    )
                }
                onComplete(null)
            }
        }
    }

    fun cancelExport() {
        renderEngine.cancelExport()
        _state.update {
            it.copy(
                isExporting = false,
                exportProgress = 0f,
                exportStatusMessage = "Export cancelled by user"
            )
        }
    }

    fun release() {
        renderEngine.cancelExport()
    }

    override fun onCleared() {
        super.onCleared()
        release()
    }

    private fun resolveDisplayName(uri: Uri): String {
        if (uri.scheme == "file") return File(uri.path ?: "media").name
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment ?: "imported_media"
        } catch (_: Throwable) {
            uri.lastPathSegment ?: "imported_media"
        }
    }
}
