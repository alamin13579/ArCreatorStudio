package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alaminitbd.onecreatorsoft.audio.mastering.AudioCodecCapabilities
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

data class AudioExtractorState(
    val selectedProjectId: String? = null,
    val selectedUriString: String = "",
    val inspection: MediaInspectionResult? = null,
    val bitrateKbps: Int = 192,
    val aacSupported: Boolean = true,
    val estimatedOutputBytes: Long = 0L,
    val isInspecting: Boolean = false,
    val isExtracting: Boolean = false,
    val progress: Float = 0f,
    val statusMessage: String = "",
    val errorMessage: String = "",
    val outputFile: File? = null
)

class AudioExtractorViewModel(
    private val context: Context,
    private val database: AppDatabase
) : ViewModel() {

    private val projectDao = database.projectDao()
    private val masteringDao = database.masteringDao()
    private val projectRepository = ProjectRepository(context, projectDao, database.scriptDao())
    private val exporter = Media3VideoExporter(context)

    private val codecStatus = AudioCodecCapabilities.probeSupport()

    private val _state = MutableStateFlow(
        AudioExtractorState(aacSupported = codecStatus.aacM4aSupported)
    )
    val state: StateFlow<AudioExtractorState> = _state.asStateFlow()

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
            if (info == null) {
                _state.update {
                    it.copy(
                        isInspecting = false,
                        inspection = null,
                        errorMessage = "Unable to read selected video file."
                    )
                }
                return@launch
            }
            if (!info.hasAudio) {
                _state.update {
                    it.copy(
                        isInspecting = false,
                        inspection = info,
                        estimatedOutputBytes = 0L,
                        errorMessage = "Selected video contains no audio track."
                    )
                }
                return@launch
            }
            _state.update { s ->
                s.copy(
                    isInspecting = false,
                    inspection = info,
                    estimatedOutputBytes = MediaSizeEstimator.estimateExtractedAudioSizeBytes(info.durationMs, s.bitrateKbps),
                    errorMessage = ""
                )
            }
        }
    }

    fun setBitrateKbps(kbps: Int) {
        _state.update { s ->
            val est = s.inspection?.let { MediaSizeEstimator.estimateExtractedAudioSizeBytes(it.durationMs, kbps) } ?: 0L
            s.copy(bitrateKbps = kbps, estimatedOutputBytes = est)
        }
    }

    fun startExtraction() {
        val current = _state.value
        val info = current.inspection ?: return
        if (!info.hasAudio || current.isExtracting) return

        viewModelScope.launch {
            val available = ProjectStorageManager.getAvailableStorageBytes(context)
            if (available < 15L * 1024 * 1024) {
                _state.update { it.copy(errorMessage = "Insufficient free storage for extracted audio.") }
                return@launch
            }

            _state.update {
                it.copy(
                    isExtracting = true,
                    progress = 0.05f,
                    statusMessage = "Extracting audio track...",
                    errorMessage = "",
                    outputFile = null
                )
            }

            val projectId = current.selectedProjectId ?: run {
                val created = projectRepository.createProject(
                    name = "Toolbox Exports",
                    description = "Compressed Videos & Extracted Audio",
                    projectType = "audio",
                    language = "en"
                )
                selectProject(created.id)
                created.id
            }

            val audioDir = ProjectStorageManager.getProjectFolderDir(
                context,
                projectId,
                ProjectStorageManager.FOLDER_AUDIO
            )
            val baseName = File(info.displayName).nameWithoutExtension.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
            val destFile = File(audioDir, "${baseName}_AUDIO_${System.currentTimeMillis()}.m4a")

            val outcome = exporter.extractAudio(
                sourceUriString = current.selectedUriString,
                outputFile = destFile,
                audioBitrateKbps = current.bitrateKbps
            ) { pct, msg ->
                _state.update { it.copy(progress = pct, statusMessage = msg) }
            }

            val out = outcome.outputFile
            if (out != null && out.exists() && out.length() > 0L) {
                registerExtractedAudio(projectId, out, info, current)
                _state.update {
                    it.copy(
                        isExtracting = false,
                        progress = 1f,
                        outputFile = out,
                        statusMessage = "Audio extracted (${out.name})"
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        isExtracting = false,
                        progress = 0f,
                        statusMessage = if (outcome.wasCancelled) "Extraction cancelled" else "",
                        errorMessage = if (outcome.wasCancelled) "" else (outcome.errorMessage ?: "Audio extraction failed")
                    )
                }
            }
        }
    }

    fun cancelExtraction() {
        exporter.cancel()
        _state.update {
            it.copy(
                isExtracting = false,
                progress = 0f,
                statusMessage = "Extraction cancelled"
            )
        }
    }

    private suspend fun registerExtractedAudio(
        projectId: String,
        outputFile: File,
        sourceInfo: MediaInspectionResult,
        snapshot: AudioExtractorState
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val uriStr = Uri.fromFile(outputFile).toString()
        val project = projectDao.getProjectById(projectId)

        // Register in Project Media Assets so Audio Studio can use it immediately
        val assetEntity = MediaAssetEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            displayName = outputFile.name,
            originalFileName = outputFile.name,
            mediaType = MediaType.AUDIO,
            mimeType = "audio/mp4",
            localUri = uriStr,
            fileSize = outputFile.length(),
            duration = sourceInfo.durationMs,
            createdAt = now,
            updatedAt = now
        )
        projectDao.insertMediaAsset(assetEntity)

        projectDao.insertExport(
            ProjectExportEntity(
                id = UUID.randomUUID().toString(),
                projectId = projectId,
                fileUri = uriStr,
                fileName = outputFile.name,
                exportType = ExportType.AUDIO_M4A,
                resolution = "${snapshot.bitrateKbps} kbps AAC",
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
                    sourceAssetId = assetEntity.id,
                    originalAssetId = assetEntity.id,
                    processedAssetId = null,
                    masterAssetId = null,
                    versionType = "EXTRACTED",
                    fileName = outputFile.name,
                    exportFormat = "EXTRACTED_AAC_M4A",
                    mimeType = "audio/mp4",
                    sampleRate = sourceInfo.audioSampleRate.takeIf { it > 0 } ?: 44100,
                    channelCount = sourceInfo.audioChannelCount.takeIf { it > 0 } ?: 2,
                    bitDepth = 16,
                    bitrateKbps = snapshot.bitrateKbps,
                    durationMs = sourceInfo.durationMs,
                    fileSize = outputFile.length(),
                    destinationType = "PROJECT",
                    fileUri = uriStr,
                    status = "COMPLETED",
                    masteringConfigJson = JSONObject().apply {
                        put("sourceVideo", sourceInfo.displayName)
                        put("codec", "AAC-LC (.m4a)")
                        put("bitrateKbps", snapshot.bitrateKbps)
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
