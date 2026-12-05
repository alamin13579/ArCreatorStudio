package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ExportHistoryEntity
import com.alaminitbd.onecreatorsoft.data.ExportType
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectExportEntity
import com.alaminitbd.onecreatorsoft.data.ProjectRepository
import com.alaminitbd.onecreatorsoft.data.ProjectStatus
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.alaminitbd.onecreatorsoft.ui.editor.CompressionQualityPreset
import com.alaminitbd.onecreatorsoft.ui.editor.ExportResolutionPreset
import com.alaminitbd.onecreatorsoft.ui.editor.Media3VideoExporter
import com.alaminitbd.onecreatorsoft.ui.editor.MediaInspectionResult
import com.alaminitbd.onecreatorsoft.ui.editor.MediaInspector
import com.alaminitbd.onecreatorsoft.ui.editor.MediaSizeEstimator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class VideoCompressorState(
    val selectedProjectId: String? = null,
    val selectedUriString: String = "",
    val inspection: MediaInspectionResult? = null,
    val resolutionPreset: ExportResolutionPreset = ExportResolutionPreset.P720,
    val qualityPreset: CompressionQualityPreset = CompressionQualityPreset.BALANCED,
    val stripAudio: Boolean = false,
    val estimatedOutputBytes: Long = 0L,
    val targetWidth: Int = 0,
    val targetHeight: Int = 0,
    val targetBitrateBps: Int = 0,
    val isInspecting: Boolean = false,
    val isCompressing: Boolean = false,
    val progress: Float = 0f,
    val statusMessage: String = "",
    val errorMessage: String = "",
    val outputFile: File? = null
)

class VideoCompressorViewModel(
    private val context: Context,
    private val database: AppDatabase
) : ViewModel() {

    private val projectDao = database.projectDao()
    private val masteringDao = database.masteringDao()
    private val projectRepository = ProjectRepository(context, projectDao, database.scriptDao())
    private val exporter = Media3VideoExporter(context)

    private val _state = MutableStateFlow(VideoCompressorState())
    val state: StateFlow<VideoCompressorState> = _state.asStateFlow()

    val activeProjects: StateFlow<List<ProjectEntity>> = projectDao.getProjectsByStatus(ProjectStatus.ACTIVE)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val selectedProjectIdFlow = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val projectVideoAssets: StateFlow<List<MediaAssetEntity>> = selectedProjectIdFlow
        .flatMapLatest { pid ->
            if (pid.isNullOrBlank()) flowOf(emptyList())
            else projectDao.getMediaAssetsByType(pid, MediaType.VIDEO)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            activeProjects.collect { list ->
                if (_state.value.selectedProjectId == null && list.isNotEmpty()) {
                    selectProject(list.first().id)
                }
            }
        }
    }

    fun selectProject(projectId: String?) {
        selectedProjectIdFlow.value = projectId
        _state.update { it.copy(selectedProjectId = projectId) }
    }

    fun selectVideoUri(uri: Uri) {
        inspectSource(uri.toString())
    }

    fun selectProjectVideoAsset(asset: MediaAssetEntity) {
        inspectSource(asset.localUri)
    }

    fun preselectAsset(projectId: String?, assetId: String?) {
        if (!projectId.isNullOrBlank()) {
            selectProject(projectId)
        }
        if (!assetId.isNullOrBlank()) {
            viewModelScope.launch {
                val asset = withContext(Dispatchers.IO) { projectDao.getMediaAssetById(assetId) }
                if (asset != null) {
                    if (projectId.isNullOrBlank()) selectProject(asset.projectId)
                    inspectSource(asset.localUri)
                }
            }
        }
    }

    private fun inspectSource(uriString: String) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    selectedUriString = uriString,
                    isInspecting = true,
                    errorMessage = "",
                    outputFile = null,
                    statusMessage = ""
                )
            }
            val info = withContext(Dispatchers.IO) { MediaInspector.inspect(context, uriString) }
            if (info == null || !info.hasVideo) {
                _state.update {
                    it.copy(
                        isInspecting = false,
                        inspection = info,
                        errorMessage = "Selected file does not contain a readable video track."
                    )
                }
            } else {
                _state.update { current ->
                    recomputeEstimates(current.copy(isInspecting = false, inspection = info))
                }
            }
        }
    }

    fun setResolutionPreset(preset: ExportResolutionPreset) {
        _state.update { recomputeEstimates(it.copy(resolutionPreset = preset)) }
    }

    fun setQualityPreset(preset: CompressionQualityPreset) {
        _state.update { recomputeEstimates(it.copy(qualityPreset = preset)) }
    }

    fun setStripAudio(strip: Boolean) {
        _state.update { recomputeEstimates(it.copy(stripAudio = strip)) }
    }

    private fun recomputeEstimates(current: VideoCompressorState): VideoCompressorState {
        val info = current.inspection ?: return current
        val srcW = info.orientedWidth.takeIf { it > 0 } ?: 1280
        val srcH = info.orientedHeight.takeIf { it > 0 } ?: 720
        val (outW, outH) = MediaSizeEstimator.computeCompressorDimensions(current.resolutionPreset, srcW, srcH)
        val videoBps = MediaSizeEstimator.computeTargetVideoBitrateBps(
            preset = current.resolutionPreset,
            quality = current.qualityPreset,
            sourceBitrateBps = info.bitrateBps
        )
        val estBytes = MediaSizeEstimator.estimateCompressedVideoSizeBytes(
            durationMs = info.durationMs,
            targetVideoBitrateBps = videoBps,
            targetAudioBitrateBps = current.qualityPreset.audioBitrateBps,
            hasAudio = info.hasAudio && !current.stripAudio
        )
        return current.copy(
            targetWidth = outW,
            targetHeight = outH,
            targetBitrateBps = videoBps,
            estimatedOutputBytes = estBytes
        )
    }

    fun startCompression() {
        val current = _state.value
        val info = current.inspection ?: return
        if (current.isCompressing) return

        viewModelScope.launch {
            val available = ProjectStorageManager.getAvailableStorageBytes(context)
            val needed = maxOf(25L * 1024 * 1024, current.estimatedOutputBytes + 10L * 1024 * 1024)
            if (available < needed) {
                _state.update { it.copy(errorMessage = "Insufficient free storage for compressed output.") }
                return@launch
            }

            _state.update {
                it.copy(
                    isCompressing = true,
                    progress = 0.02f,
                    statusMessage = "Preparing compression...",
                    errorMessage = "",
                    outputFile = null
                )
            }

            val projectId = current.selectedProjectId ?: run {
                val created = projectRepository.createProject(
                    name = "Toolbox Exports",
                    description = "Compressed Videos & Extracted Audio",
                    projectType = "video",
                    language = "en"
                )
                selectProject(created.id)
                created.id
            }

            val exportsDir = ProjectStorageManager.getProjectFolderDir(
                context,
                projectId,
                ProjectStorageManager.FOLDER_EXPORTS
            )
            val baseName = File(info.displayName).nameWithoutExtension.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
            val destFile = File(exportsDir, "${baseName}_COMP_${current.resolutionPreset.label}_${System.currentTimeMillis()}.mp4")

            val outcome = exporter.compressVideo(
                sourceUriString = current.selectedUriString,
                outputFile = destFile,
                resolutionPreset = current.resolutionPreset,
                qualityPreset = current.qualityPreset,
                stripAudio = current.stripAudio
            ) { pct, msg ->
                _state.update { it.copy(progress = pct, statusMessage = msg) }
            }

            val out = outcome.outputFile
            if (out != null && out.exists() && out.length() > 0L) {
                registerCompressedExport(projectId, out, info, current)
                _state.update {
                    it.copy(
                        isCompressing = false,
                        progress = 1f,
                        outputFile = out,
                        statusMessage = "Compression finished (${out.name})"
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        isCompressing = false,
                        progress = 0f,
                        statusMessage = if (outcome.wasCancelled) "Compression cancelled" else "",
                        errorMessage = if (outcome.wasCancelled) "" else (outcome.errorMessage ?: "Compression failed")
                    )
                }
            }
        }
    }

    fun cancelCompression() {
        exporter.cancel()
        _state.update {
            it.copy(
                isCompressing = false,
                progress = 0f,
                statusMessage = "Compression cancelled"
            )
        }
    }

    private suspend fun registerCompressedExport(
        projectId: String,
        outputFile: File,
        sourceInfo: MediaInspectionResult,
        snapshot: VideoCompressorState
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val uriStr = Uri.fromFile(outputFile).toString()
        val project = projectDao.getProjectById(projectId)

        projectDao.insertExport(
            ProjectExportEntity(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                fileUri = uriStr,
                fileName = outputFile.name,
                exportType = ExportType.VIDEO_MP4,
                resolution = "${snapshot.targetWidth}x${snapshot.targetHeight}",
                duration = sourceInfo.durationMs,
                fileSize = outputFile.length(),
                createdAt = now,
                status = "COMPLETED"
            )
        )

        if (project != null) {
            masteringDao.insertExportHistory(
                ExportHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    projectId = projectId,
                    projectName = project.name,
                    sourceAssetId = null,
                    originalAssetId = null,
                    processedAssetId = null,
                    masterAssetId = null,
                    versionType = "COMPRESSED",
                    fileName = outputFile.name,
                    exportFormat = "COMPRESSED_MP4",
                    mimeType = "video/mp4",
                    sampleRate = sourceInfo.audioSampleRate.takeIf { it > 0 } ?: 48000,
                    channelCount = sourceInfo.audioChannelCount.takeIf { it > 0 } ?: 2,
                    bitDepth = 16,
                    bitrateKbps = snapshot.targetBitrateBps / 1000,
                    durationMs = sourceInfo.durationMs,
                    fileSize = outputFile.length(),
                    destinationType = "PROJECT",
                    fileUri = uriStr,
                    status = "COMPLETED",
                    masteringConfigJson = JSONObject().apply {
                        put("preset", snapshot.resolutionPreset.label)
                        put("quality", snapshot.qualityPreset.id)
                        put("sourceBytes", sourceInfo.fileSizeBytes)
                        put("targetDimensions", "${snapshot.targetWidth}x${snapshot.targetHeight}")
                    }.toString(),
                    createdAt = now
                )
            )
        }
    }

    fun saveCopyToUri(targetUri: Uri): Boolean {
        val file = _state.value.outputFile ?: return false
        if (!file.exists()) return false
        return try {
            context.contentResolver.openOutputStream(targetUri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } != null
        } catch (_: Throwable) {
            false
        }
    }

    override fun onCleared() {
        super.onCleared()
        exporter.cancel()
    }
}
