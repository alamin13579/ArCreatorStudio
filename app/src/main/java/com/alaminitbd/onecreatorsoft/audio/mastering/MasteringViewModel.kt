package com.alaminitbd.onecreatorsoft.audio.mastering

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alaminitbd.onecreatorsoft.audio.dsp.LoudnessAnalysisResult
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ExportHistoryEntity
import com.alaminitbd.onecreatorsoft.data.RecycleBinEntity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

data class MasteringUiState(
    val projectId: String = "",
    val projectName: String = "AR Creator Studio",
    val sources: List<MasteringAudioSource> = emptyList(),
    val selectedSource: MasteringAudioSource? = null,
    val builtInPresets: List<MasteringPreset> = MasteringPreset.getBuiltInPresets(),
    val customPresets: List<MasteringPreset> = emptyList(),
    val config: MasteringConfiguration = MasteringPreset.getBuiltInPresets().first().config,
    val codecSupport: CodecSupportStatus = AudioCodecCapabilities.probeSupport(),
    val destinationType: ExportDestinationType = ExportDestinationType.PROJECT,
    val sourceAnalysis: LoudnessAnalysisResult? = null,
    val previewSummary: MasteringAnalysisSummary? = null,
    val previewWavFile: File? = null,
    val isRenderingPreview: Boolean = false,
    val previewMode: PlaybackPreviewMode = PlaybackPreviewMode.MASTER,
    val isPlayingPreview: Boolean = false,
    val previewPositionMs: Long = 0L,
    val previewDurationMs: Long = 0L,
    val exportStage: ExportStage = ExportStage.IDLE,
    val exportProgress: Float = 0f,
    val isExporting: Boolean = false,
    val latestExportOutcome: AudioExportOutcome? = null,
    val exportHistory: List<ExportHistoryEntity> = emptyList(),
    val recycleBinItems: List<RecycleBinEntity> = emptyList(),
    val playingHistoryId: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class MasteringViewModel(
    private val context: Context,
    private val projectId: String = "",
    private val database: AppDatabase = AppDatabase.getDatabase(context)
) : ViewModel() {

    private val masteringRepo = MasteringRepository(context, database)
    private val recycleRepo = RecycleBinRepository(context, database)
    private val projectDao = database.projectDao()

    private val _uiState = MutableStateFlow(MasteringUiState(projectId = projectId))
    val uiState: StateFlow<MasteringUiState> = _uiState.asStateFlow()

    private var activeCancelFlag = AtomicBoolean(false)
    private var previewJob: Job? = null
    private var exportJob: Job? = null
    private var progressTickJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null

    private var cachedOrigFile: File? = null
    private var cachedProcFile: File? = null
    private var cachedMasterSourceFile: File? = null

    init {
        refreshCodecSupport()
        observeSharedFlows()
        if (projectId.isNotBlank()) {
            loadProjectSources(projectId)
        }
    }

    private fun refreshCodecSupport() {
        _uiState.update { it.copy(codecSupport = AudioCodecCapabilities.probeSupport()) }
    }

    private fun observeSharedFlows() {
        viewModelScope.launch {
            masteringRepo.observeCustomPresets().collectLatest { entities ->
                val customList = entities.mapNotNull { ent ->
                    val cfg = masteringRepo.decodeConfig(ent.settingsJson) ?: return@mapNotNull null
                    MasteringPreset(
                        id = ent.id,
                        titleKey = "",
                        descriptionKey = "",
                        customName = ent.name,
                        isBuiltIn = false,
                        config = cfg
                    )
                }
                _uiState.update { it.copy(customPresets = customList) }
            }
        }
        viewModelScope.launch {
            masteringRepo.observeAllExportHistory().collectLatest { history ->
                _uiState.update { it.copy(exportHistory = history) }
            }
        }
        viewModelScope.launch {
            recycleRepo.observeRecycleBinItems().collectLatest { items ->
                _uiState.update { it.copy(recycleBinItems = items) }
            }
        }
    }

    fun loadProjectSources(targetProjectId: String) {
        viewModelScope.launch {
            val project = projectDao.getProjectById(targetProjectId)
            val sources = masteringRepo.loadProjectAudioSources(targetProjectId)
            val preferred = sources.firstOrNull { it.versionLevel == AudioVersionLevel.PROCESSED }
                ?: sources.firstOrNull { it.versionLevel == AudioVersionLevel.ORIGINAL }
                ?: sources.firstOrNull()

            _uiState.update {
                it.copy(
                    projectId = targetProjectId,
                    projectName = project?.name ?: "Audio Mastering",
                    sources = sources,
                    selectedSource = preferred
                )
            }
            if (preferred != null) {
                refreshSourceComparisonAndAnalysis(preferred)
            }
        }
    }

    fun selectSource(source: MasteringAudioSource) {
        stopAudioPlayback()
        _uiState.update {
            it.copy(
                selectedSource = source,
                previewWavFile = null,
                previewSummary = null,
                latestExportOutcome = null,
                errorMessage = null
            )
        }
        refreshSourceComparisonAndAnalysis(source)
    }

    private fun refreshSourceComparisonAndAnalysis(source: MasteringAudioSource) {
        viewModelScope.launch {
            val files = masteringRepo.resolvePlayableComparisonFiles(source)
            cachedOrigFile = files.first
            cachedProcFile = files.second
            cachedMasterSourceFile = files.third

            val analysis = masteringRepo.analyzeSource(source, _uiState.value.config)
            _uiState.update { it.copy(sourceAnalysis = analysis) }
            renderPreview()
        }
    }

    fun applyPreset(preset: MasteringPreset) {
        val currentCfg = _uiState.value.config
        val updated = preset.config.copy(
            presetId = preset.id,
            exportFormat = currentCfg.exportFormat,
            targetSampleRate = currentCfg.targetSampleRate,
            channelMode = currentCfg.channelMode,
            aacBitrateKbps = currentCfg.aacBitrateKbps,
            customFileName = currentCfg.customFileName
        )
        _uiState.update { it.copy(config = updated, errorMessage = null) }
    }

    fun updateConfig(transform: (MasteringConfiguration) -> MasteringConfiguration) {
        _uiState.update {
            it.copy(
                config = transform(it.config).clamped(),
                errorMessage = null
            )
        }
    }

    fun resetToConservativeDefault() {
        val defaultPreset = MasteringPreset.getBuiltInPresets().first()
        val currentCfg = _uiState.value.config
        _uiState.update {
            it.copy(
                config = defaultPreset.config.copy(
                    exportFormat = currentCfg.exportFormat,
                    targetSampleRate = currentCfg.targetSampleRate,
                    channelMode = currentCfg.channelMode,
                    aacBitrateKbps = currentCfg.aacBitrateKbps,
                    customFileName = currentCfg.customFileName
                ),
                errorMessage = null
            )
        }
        renderPreview()
    }

    fun setDestinationType(type: ExportDestinationType) {
        _uiState.update { it.copy(destinationType = type, errorMessage = null) }
    }

    fun saveCustomPreset(name: String) {
        viewModelScope.launch {
            masteringRepo.saveCustomPreset(name, _uiState.value.config)
            _uiState.update { it.copy(statusMessage = "Custom preset saved") }
        }
    }

    fun deleteCustomPreset(id: String) {
        viewModelScope.launch {
            masteringRepo.deleteCustomPreset(id)
        }
    }

    fun renderPreview() {
        val source = _uiState.value.selectedSource ?: return
        previewJob?.cancel()
        activeCancelFlag.set(true)
        val localCancel = AtomicBoolean(false)
        activeCancelFlag = localCancel

        previewJob = viewModelScope.launch {
            _uiState.update { it.copy(isRenderingPreview = true, errorMessage = null) }
            val result = masteringRepo.renderMasterPreview(
                source = source,
                config = _uiState.value.config,
                maxDurationMs = 45_000L,
                cancelFlag = localCancel
            )
            if (!localCancel.get() && result != null) {
                _uiState.update {
                    it.copy(
                        isRenderingPreview = false,
                        previewWavFile = result.masterWavFile,
                        previewSummary = result.summary
                    )
                }
            } else {
                _uiState.update { it.copy(isRenderingPreview = false) }
            }
        }
    }

    fun setPreviewMode(mode: PlaybackPreviewMode) {
        val wasPlaying = _uiState.value.isPlayingPreview
        val resumePos = _uiState.value.previewPositionMs.toInt()
        _uiState.update { it.copy(previewMode = mode) }
        if (wasPlaying) {
            playCurrentMode(resumeAtMs = resumePos)
        }
    }

    fun togglePreviewPlayback() {
        if (_uiState.value.isPlayingPreview) {
            stopAudioPlayback()
        } else {
            playCurrentMode(resumeAtMs = 0)
        }
    }

    private fun playCurrentMode(resumeAtMs: Int) {
        val targetFile: File? = when (_uiState.value.previewMode) {
            PlaybackPreviewMode.ORIGINAL -> cachedOrigFile ?: cachedProcFile ?: cachedMasterSourceFile
            PlaybackPreviewMode.PROCESSED -> cachedProcFile ?: cachedOrigFile ?: cachedMasterSourceFile
            PlaybackPreviewMode.MASTER -> _uiState.value.previewWavFile ?: cachedMasterSourceFile ?: cachedProcFile ?: cachedOrigFile
        }
        if (targetFile == null || !targetFile.exists()) {
            _uiState.update { it.copy(errorMessage = "Audio version not available yet for playback") }
            return
        }
        playUriInternal(
            uri = Uri.fromFile(targetFile),
            historyId = null,
            seekMs = resumeAtMs
        )
    }

    fun togglePlayHistoryItem(entry: ExportHistoryEntity) {
        if (_uiState.value.playingHistoryId == entry.id) {
            stopAudioPlayback()
            return
        }
        val uri = try { Uri.parse(entry.fileUri) } catch (_: Throwable) { null }
        if (uri == null) {
            _uiState.update { it.copy(errorMessage = "Invalid audio URI") }
            return
        }
        playUriInternal(uri = uri, historyId = entry.id, seekMs = 0)
    }

    private fun playUriInternal(uri: Uri, historyId: String?, seekMs: Int) {
        stopAudioPlayback()
        var player: MediaPlayer? = null
        try {
            player = MediaPlayer()
            if (uri.scheme == "file" || uri.scheme.isNullOrBlank()) {
                player.setDataSource(uri.path ?: "")
            } else {
                player.setDataSource(context, uri)
            }
            player.prepare()
            val dur = player.duration.coerceAtLeast(1)
            if (seekMs in 1 until dur) {
                player.seekTo(seekMs)
            }
            player.setOnCompletionListener {
                stopAudioPlayback()
            }
            player.start()
            mediaPlayer = player
            _uiState.update {
                it.copy(
                    isPlayingPreview = historyId == null,
                    playingHistoryId = historyId,
                    previewDurationMs = dur.toLong(),
                    previewPositionMs = seekMs.toLong(),
                    errorMessage = null
                )
            }
            startProgressTicker()
        } catch (t: Throwable) {
            try { player?.release() } catch (_: Throwable) {}
            _uiState.update { it.copy(errorMessage = "Playback failed: ${t.message}") }
        }
    }

    private fun startProgressTicker() {
        progressTickJob?.cancel()
        progressTickJob = viewModelScope.launch {
            while (mediaPlayer != null) {
                val p = mediaPlayer
                val pos = try { if (p?.isPlaying == true) p.currentPosition.toLong() else 0L } catch (_: Throwable) { 0L }
                _uiState.update { it.copy(previewPositionMs = pos) }
                delay(150L)
            }
        }
    }

    fun stopAudioPlayback() {
        progressTickJob?.cancel()
        progressTickJob = null
        try {
            mediaPlayer?.let { p ->
                if (p.isPlaying) p.stop()
                p.release()
            }
        } catch (_: Throwable) {}
        mediaPlayer = null
        _uiState.update {
            it.copy(
                isPlayingPreview = false,
                playingHistoryId = null,
                previewPositionMs = 0L
            )
        }
    }

    fun startExport(destinationType: ExportDestinationType, safTargetUri: Uri? = null) {
        val state = _uiState.value
        val source = state.selectedSource ?: run {
            _uiState.update { it.copy(errorMessage = "No audio source selected") }
            return
        }
        if (state.isExporting) return

        exportJob?.cancel()
        val cancelFlag = AtomicBoolean(false)
        activeCancelFlag = cancelFlag

        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExporting = true,
                    exportProgress = 0.02f,
                    exportStage = ExportStage.PREPARING,
                    latestExportOutcome = null,
                    errorMessage = null,
                    statusMessage = null
                )
            }

            val result = masteringRepo.executeMasterExport(
                projectId = state.projectId,
                source = source,
                config = state.config,
                destinationType = destinationType,
                safTargetUri = safTargetUri,
                cancelFlag = cancelFlag,
                onProgress = { progress, stage ->
                    _uiState.update {
                        it.copy(exportProgress = progress.coerceIn(0f, 1f), exportStage = stage)
                    }
                }
            )

            when (result) {
                is MasterExportCallResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            exportProgress = 1.0f,
                            exportStage = ExportStage.COMPLETED,
                            latestExportOutcome = result.outcome,
                            previewSummary = result.analysisSummary,
                            statusMessage = "Export completed & validated: ${result.outcome.exportHistory.fileName}"
                        )
                    }
                    loadProjectSources(state.projectId)
                }
                MasterExportCallResult.Cancelled -> {
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            exportProgress = 0f,
                            exportStage = ExportStage.CANCELLED,
                            statusMessage = "Export cancelled safely"
                        )
                    }
                }
                is MasterExportCallResult.Failed -> {
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            exportProgress = 0f,
                            exportStage = ExportStage.FAILED,
                            errorMessage = result.reason
                        )
                    }
                }
            }
        }
    }

    fun cancelExport() {
        activeCancelFlag.set(true)
    }

    fun softDeleteExportHistory(entry: ExportHistoryEntity) {
        viewModelScope.launch {
            if (_uiState.value.playingHistoryId == entry.id) {
                stopAudioPlayback()
            }
            when (val outcome = recycleRepo.softDeleteExportHistory(entry)) {
                is DeleteActionOutcome.MovedToRecycleBin -> {
                    _uiState.update { it.copy(statusMessage = "Moved to 30-day Recycle Bin") }
                    if (_uiState.value.projectId.isNotBlank()) {
                        loadProjectSources(_uiState.value.projectId)
                    }
                }
                is DeleteActionOutcome.BlockedProtectedOriginal -> {
                    _uiState.update { it.copy(errorMessage = outcome.reason) }
                }
                is DeleteActionOutcome.Failed -> {
                    _uiState.update { it.copy(errorMessage = outcome.reason) }
                }
                else -> Unit
            }
        }
    }

    fun restoreFromRecycleBin(item: RecycleBinEntity) {
        viewModelScope.launch {
            when (val outcome = recycleRepo.restoreItem(item.id)) {
                DeleteActionOutcome.Restored -> {
                    _uiState.update { it.copy(statusMessage = "Restored to project: ${item.projectName}") }
                    if (_uiState.value.projectId.isNotBlank()) {
                        loadProjectSources(_uiState.value.projectId)
                    }
                }
                is DeleteActionOutcome.Failed -> {
                    _uiState.update { it.copy(errorMessage = outcome.reason) }
                }
                else -> Unit
            }
        }
    }

    fun permanentlyDeleteRecycleItem(item: RecycleBinEntity) {
        viewModelScope.launch {
            when (val outcome = recycleRepo.permanentlyDeleteItem(item.id)) {
                DeleteActionOutcome.PermanentlyDeleted -> {
                    _uiState.update { it.copy(statusMessage = "Permanently deleted: ${item.displayName}") }
                }
                is DeleteActionOutcome.BlockedProtectedOriginal -> {
                    _uiState.update { it.copy(errorMessage = outcome.reason) }
                }
                is DeleteActionOutcome.Failed -> {
                    _uiState.update { it.copy(errorMessage = outcome.reason) }
                }
                else -> Unit
            }
        }
    }

    fun runManualExpiredCleanup() {
        viewModelScope.launch {
            val summary = recycleRepo.purgeExpiredItems()
            _uiState.update {
                it.copy(
                    statusMessage = "Cleanup checked ${summary.inspectedExpiredCount} expired items, purged ${summary.purgedCount}, protected ${summary.skippedProtectedCount}"
                )
            }
        }
    }

    fun clearFeedbackMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        activeCancelFlag.set(true)
        stopAudioPlayback()
    }
}
