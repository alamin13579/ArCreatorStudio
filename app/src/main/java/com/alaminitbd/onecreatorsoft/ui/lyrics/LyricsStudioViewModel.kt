package com.alaminitbd.onecreatorsoft.ui.lyrics

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.alaminitbd.onecreatorsoft.audio.mastering.ShareIntentResult
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ChordPlacement
import com.alaminitbd.onecreatorsoft.data.ChordPlacementCodec
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentAggregate
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentEntity
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentStatus
import com.alaminitbd.onecreatorsoft.data.LyricsLineEntity
import com.alaminitbd.onecreatorsoft.data.LyricsPracticeNoteEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionType
import com.alaminitbd.onecreatorsoft.data.LyricsSectionWithLines
import com.alaminitbd.onecreatorsoft.data.VocalCueEntity
import com.alaminitbd.onecreatorsoft.data.VocalCueType
import com.alaminitbd.onecreatorsoft.services.NetworkService
import com.alaminitbd.onecreatorsoft.ui.script.ScriptImportExportUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID

enum class LyricsStudioTab {
    MY_LYRICS,
    CLOUD,
    CHORDS,
    NASHEED,
    TELEPROMPTER,
    VOCAL_GUIDE,
    EXPORT
}

enum class AutosaveStatus {
    SAVED,
    DIRTY,
    SAVING,
    ERROR
}

data class TeleprompterSettings(
    val fontSizeSp: Float = 26f,
    val lineSpacingMultiplier: Float = 1.45f,
    val scrollSpeedPxPerSec: Float = 36f,
    val topBottomMarginDp: Float = 48f,
    val highContrast: Boolean = false,
    val darkBackground: Boolean = true,
    val isFullScreen: Boolean = false,
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val activeSectionId: String? = null
)

data class LyricsStudioUiState(
    val activeTab: LyricsStudioTab = LyricsStudioTab.MY_LYRICS,
    val selectedDocumentId: String? = null,
    val activeAggregate: LyricsDocumentAggregate? = null,
    val searchQuery: String = "",
    val languageFilter: String? = null,
    val categoryFilter: String? = null,
    val favoritesOnly: Boolean = false,
    val sortOption: LyricsSortOption = LyricsSortOption.UPDATED_DESC,
    val customCategories: List<String> = emptyList(),
    val autosaveStatus: AutosaveStatus = AutosaveStatus.SAVED,
    val isCloudBusy: Boolean = false,
    val cloudStatusMessage: String? = null,
    val showRulesProposalDialog: Boolean = false,
    val pendingConflict: CloudSyncOutcome.Conflict? = null,
    val teleprompter: TeleprompterSettings = TeleprompterSettings(),
    val exportOptions: ExportFormattingOptions = ExportFormattingOptions(),
    val pdfMissingGlyphs: List<String> = emptyList(),
    val snackbarMessage: String? = null,
    val showTrashDialog: Boolean = false
)

@OptIn(FlowPreview::class)
class LyricsStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context = application.applicationContext
    private val db = AppDatabase.getDatabase(context)
    private val cloudAdapter = LyricsCloudSyncAdapter(
        lyricsDao = db.lyricsDao(),
        remoteGateway = FirestoreLyricsRemoteGateway(),
        isOnlineProvider = { NetworkService.isOnline(context) }
    )
    val repository = LyricsRepository(db.lyricsDao(), cloudAdapter)
    val vocalGuideController = LyricsVocalGuideController(context)

    private val _uiState = MutableStateFlow(LyricsStudioUiState())
    val uiState: StateFlow<LyricsStudioUiState> = _uiState.asStateFlow()

    private val _searchInput = MutableStateFlow("")
    private val debouncedSearch = _searchInput.debounce(250L)

    val activeDocuments: StateFlow<List<LyricsDocumentEntity>> =
        repository.observeActiveDocuments()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val deletedDocuments: StateFlow<List<LyricsDocumentEntity>> =
        repository.observeDeletedDocuments()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val recentDocuments: StateFlow<List<LyricsDocumentEntity>> =
        repository.observeRecentDocuments(8)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val nasheedDocuments: StateFlow<List<LyricsDocumentEntity>> =
        repository.observeNasheedDocuments()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val filteredDocuments: StateFlow<List<LyricsDocumentEntity>> = combine(
        activeDocuments,
        debouncedSearch,
        _uiState
    ) { docs, q, state ->
        repository.filterAndSort(
            documents = docs,
            query = q,
            languageFilter = state.languageFilter,
            categoryFilter = state.categoryFilter,
            favoritesOnly = state.favoritesOnly,
            sortOption = state.sortOption
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private var autosaveJob: Job? = null

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.seedInitialSamplesIfEmpty()
            }
            val first = activeDocuments.value.firstOrNull()
                ?: withContext(Dispatchers.IO) { repository.loadActivePage(1, 0).firstOrNull() }
            if (first != null && _uiState.value.selectedDocumentId == null) {
                selectDocument(first.id)
            }
        }
    }

    fun selectTab(tab: LyricsStudioTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == LyricsStudioTab.EXPORT) {
            refreshExportGlyphCheck()
        }
    }

    fun selectDocument(documentId: String) {
        viewModelScope.launch {
            flushAutosaveNow()
            val agg = withContext(Dispatchers.IO) {
                repository.markOpened(documentId)
                repository.getAggregate(documentId)
            } ?: return@launch
            _uiState.update { state ->
                state.copy(
                    selectedDocumentId = documentId,
                    activeAggregate = agg,
                    autosaveStatus = AutosaveStatus.SAVED,
                    teleprompter = state.teleprompter.copy(
                        isPlaying = false,
                        isPaused = false,
                        activeSectionId = agg.document.lastSectionId ?: agg.sections.firstOrNull()?.section?.id
                    )
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchInput.value = query
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setLanguageFilter(langCode: String?) {
        _uiState.update { it.copy(languageFilter = langCode) }
    }

    fun setCategoryFilter(category: String?) {
        _uiState.update { it.copy(categoryFilter = category) }
    }

    fun toggleFavoritesOnly() {
        _uiState.update { it.copy(favoritesOnly = !it.favoritesOnly) }
    }

    fun setSortOption(option: LyricsSortOption) {
        _uiState.update { it.copy(sortOption = option) }
    }

    fun addCustomCategory(categoryName: String) {
        val clean = categoryName.trim()
        if (clean.isBlank()) return
        _uiState.update { state ->
            val updated = (state.customCategories + clean).distinct()
            state.copy(customCategories = updated)
        }
    }

    fun createNewDocument(
        title: String,
        artistAuthor: String = "",
        language: String = "bn",
        category: String = "Song",
        isNasheed: Boolean = false
    ) {
        viewModelScope.launch {
            flushAutosaveNow()
            val created = withContext(Dispatchers.IO) {
                repository.createDocument(
                    title = title,
                    artistAuthor = artistAuthor,
                    language = language,
                    category = category,
                    isNasheed = isNasheed
                )
            }
            _uiState.update {
                it.copy(
                    selectedDocumentId = created.document.id,
                    activeAggregate = created,
                    autosaveStatus = AutosaveStatus.SAVED,
                    activeTab = if (isNasheed) LyricsStudioTab.NASHEED else it.activeTab
                )
            }
        }
    }

    fun duplicateSelectedDocument() {
        val currentId = _uiState.value.selectedDocumentId ?: return
        viewModelScope.launch {
            flushAutosaveNow()
            val copy = withContext(Dispatchers.IO) {
                repository.duplicateDocument(currentId)
            }
            if (copy != null) {
                _uiState.update {
                    it.copy(
                        selectedDocumentId = copy.document.id,
                        activeAggregate = copy,
                        snackbarMessage = "Duplicated: ${copy.document.title}"
                    )
                }
            }
        }
    }

    fun toggleFavorite(docId: String, currentValue: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.toggleFavorite(docId, currentValue)
            if (_uiState.value.selectedDocumentId == docId) {
                val refreshed = repository.getAggregate(docId)
                if (refreshed != null) {
                    _uiState.update { it.copy(activeAggregate = refreshed) }
                }
            }
        }
    }

    fun softDeleteDocument(docId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.softDelete(docId) }
            if (_uiState.value.selectedDocumentId == docId) {
                val next = withContext(Dispatchers.IO) { repository.loadActivePage(1, 0).firstOrNull() }
                if (next != null) {
                    selectDocument(next.id)
                } else {
                    _uiState.update { it.copy(selectedDocumentId = null, activeAggregate = null) }
                }
            }
            _uiState.update { it.copy(snackbarMessage = "Moved to Trash") }
        }
    }

    fun restoreDocument(docId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.restoreFromTrash(docId) }
            _uiState.update { it.copy(snackbarMessage = "Restored") }
            if (_uiState.value.selectedDocumentId == null) {
                selectDocument(docId)
            }
        }
    }

    fun hardDeleteDocument(docId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.hardDelete(docId)
        }
    }

    fun setTrashDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showTrashDialog = visible) }
    }

    // --- Live Aggregate Edits + 800ms Debounced Autosave ---

    private fun updateActiveAggregate(transform: (LyricsDocumentAggregate) -> LyricsDocumentAggregate) {
        val current = _uiState.value.activeAggregate ?: return
        val updated = transform(current)
        _uiState.update {
            it.copy(
                activeAggregate = updated,
                autosaveStatus = AutosaveStatus.DIRTY
            )
        }
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(800L)
            persistCurrentAggregate()
        }
    }

    fun flushAutosaveNow() {
        autosaveJob?.cancel()
        if (_uiState.value.autosaveStatus == AutosaveStatus.DIRTY) {
            viewModelScope.launch { persistCurrentAggregate() }
        }
    }

    private suspend fun persistCurrentAggregate() {
        val agg = _uiState.value.activeAggregate ?: return
        _uiState.update { it.copy(autosaveStatus = AutosaveStatus.SAVING) }
        try {
            withContext(Dispatchers.IO) {
                repository.saveAggregate(agg)
            }
            _uiState.update { it.copy(autosaveStatus = AutosaveStatus.SAVED) }
        } catch (_: Throwable) {
            _uiState.update { it.copy(autosaveStatus = AutosaveStatus.ERROR) }
        }
    }

    fun updateMetadata(
        title: String? = null,
        artistAuthor: String? = null,
        language: String? = null,
        category: String? = null,
        description: String? = null,
        status: LyricsDocumentStatus? = null,
        songKey: String? = null,
        originalKey: String? = null,
        capo: Int? = null
    ) {
        updateActiveAggregate { agg ->
            val doc = agg.document
            val nextCategory = category ?: doc.category
            agg.copy(
                document = doc.copy(
                    title = title ?: doc.title,
                    artistAuthor = artistAuthor ?: doc.artistAuthor,
                    language = language ?: doc.language,
                    category = nextCategory,
                    isNasheed = doc.isNasheed || NasheedCategories.isNasheedCategory(nextCategory),
                    description = description ?: doc.description,
                    status = status?.code ?: doc.status,
                    songKey = songKey ?: doc.songKey,
                    originalKey = originalKey ?: doc.originalKey,
                    capo = capo?.coerceIn(0, 11) ?: doc.capo
                )
            )
        }
    }

    // --- Section & Line & Chord Operations ---

    fun addSection(type: LyricsSectionType, customTitle: String? = null) {
        updateActiveAggregate { agg ->
            val docId = agg.document.id
            val secId = UUID.randomUUID().toString()
            val countOfType = agg.sections.count { it.section.sectionType == type.code } + 1
            val title = customTitle?.trim()?.takeIf { it.isNotBlank() }
                ?: if (type == LyricsSectionType.VERSE) "Verse $countOfType" else type.defaultLabel
            val newSec = LyricsSectionEntity(
                id = secId,
                documentId = docId,
                sectionType = type.code,
                title = title,
                sortOrder = agg.sections.size
            )
            val defaultLine = LyricsLineEntity(
                id = UUID.randomUUID().toString(),
                documentId = docId,
                sectionId = secId,
                sortOrder = 0,
                text = ""
            )
            agg.copy(sections = agg.sections + LyricsSectionWithLines(newSec, listOf(defaultLine)))
        }
    }

    fun moveSection(sectionIndex: Int, delta: Int) {
        updateActiveAggregate { agg ->
            val list = agg.sections.toMutableList()
            val target = sectionIndex + delta
            if (sectionIndex !in list.indices || target !in list.indices) return@updateActiveAggregate agg
            val item = list.removeAt(sectionIndex)
            list.add(target, item)
            val reindexed = list.mapIndexed { idx, swl ->
                swl.copy(section = swl.section.copy(sortOrder = idx))
            }
            agg.copy(sections = reindexed)
        }
    }

    fun removeSection(sectionId: String) {
        updateActiveAggregate { agg ->
            agg.copy(
                sections = agg.sections.filterNot { it.section.id == sectionId },
                vocalCues = agg.vocalCues.filterNot { it.sectionId == sectionId }
            )
        }
    }

    fun updateSectionDetails(
        sectionId: String,
        title: String? = null,
        translation: String? = null,
        transliteration: String? = null,
        vocalNote: String? = null,
        transitionInstruction: String? = null
    ) {
        updateActiveAggregate { agg ->
            val updated = agg.sections.map { swl ->
                if (swl.section.id == sectionId) {
                    val s = swl.section
                    swl.copy(
                        section = s.copy(
                            title = title ?: s.title,
                            translation = translation ?: s.translation,
                            transliteration = transliteration ?: s.transliteration,
                            vocalNote = vocalNote ?: s.vocalNote,
                            transitionInstruction = transitionInstruction ?: s.transitionInstruction
                        )
                    )
                } else swl
            }
            agg.copy(sections = updated)
        }
    }

    fun addLineToSection(sectionId: String) {
        updateActiveAggregate { agg ->
            val docId = agg.document.id
            val updated = agg.sections.map { swl ->
                if (swl.section.id == sectionId) {
                    val newLine = LyricsLineEntity(
                        id = UUID.randomUUID().toString(),
                        documentId = docId,
                        sectionId = sectionId,
                        sortOrder = swl.lines.size,
                        text = ""
                    )
                    swl.copy(lines = swl.lines + newLine)
                } else swl
            }
            agg.copy(sections = updated)
        }
    }

    fun updateLine(
        sectionId: String,
        lineId: String,
        text: String? = null,
        translation: String? = null,
        transliteration: String? = null
    ) {
        updateActiveAggregate { agg ->
            val updated = agg.sections.map { swl ->
                if (swl.section.id == sectionId) {
                    swl.copy(
                        lines = swl.lines.map { line ->
                            if (line.id == lineId) {
                                line.copy(
                                    text = text ?: line.text,
                                    translation = translation ?: line.translation,
                                    transliteration = transliteration ?: line.transliteration
                                )
                            } else line
                        }
                    )
                } else swl
            }
            agg.copy(sections = updated)
        }
    }

    fun removeLine(sectionId: String, lineId: String) {
        updateActiveAggregate { agg ->
            val updated = agg.sections.map { swl ->
                if (swl.section.id == sectionId) {
                    swl.copy(lines = swl.lines.filterNot { it.id == lineId })
                } else swl
            }
            agg.copy(
                sections = updated,
                vocalCues = agg.vocalCues.filterNot { it.lineId == lineId }
            )
        }
    }

    fun addChordToLine(sectionId: String, lineId: String, chordSymbol: String, charOffset: Int) {
        val parsed = ChordMusicEngine.parseChord(chordSymbol) ?: return
        val normalizedSymbol = parsed.format()
        updateActiveAggregate { agg ->
            val updated = agg.sections.map { swl ->
                if (swl.section.id == sectionId) {
                    swl.copy(
                        lines = swl.lines.map { line ->
                            if (line.id == lineId) {
                                val existing = ChordPlacementCodec.decode(line.chordsJson)
                                val added = existing + ChordPlacement(
                                    chordSymbol = normalizedSymbol,
                                    charOffset = charOffset.coerceAtLeast(0)
                                )
                                line.copy(chordsJson = ChordPlacementCodec.encode(added))
                            } else line
                        }
                    )
                } else swl
            }
            agg.copy(sections = updated)
        }
    }

    fun removeChordFromLine(sectionId: String, lineId: String, chordId: String) {
        updateActiveAggregate { agg ->
            val updated = agg.sections.map { swl ->
                if (swl.section.id == sectionId) {
                    swl.copy(
                        lines = swl.lines.map { line ->
                            if (line.id == lineId) {
                                val remaining = ChordPlacementCodec.decode(line.chordsJson)
                                    .filterNot { it.id == chordId }
                                line.copy(chordsJson = ChordPlacementCodec.encode(remaining))
                            } else line
                        }
                    )
                } else swl
            }
            agg.copy(sections = updated)
        }
    }

    fun transposeChords(semitones: Int) {
        updateActiveAggregate { agg ->
            ChordMusicEngine.transposeAggregateChords(agg, semitones)
        }
    }

    // --- Vocal Guide Cues & Practice Notes ---

    fun addVocalCue(
        sectionId: String?,
        lineId: String?,
        cueType: VocalCueType,
        label: String
    ) {
        val clean = label.trim()
        if (clean.isBlank()) return
        updateActiveAggregate { agg ->
            val cue = VocalCueEntity(
                id = UUID.randomUUID().toString(),
                documentId = agg.document.id,
                sectionId = sectionId,
                lineId = lineId,
                cueType = cueType.code,
                label = clean,
                sortOrder = agg.vocalCues.size
            )
            agg.copy(vocalCues = agg.vocalCues + cue)
        }
    }

    fun removeVocalCue(cueId: String) {
        updateActiveAggregate { agg ->
            agg.copy(vocalCues = agg.vocalCues.filterNot { it.id == cueId })
        }
    }

    fun addTextPracticeNote(noteText: String) {
        val docId = _uiState.value.selectedDocumentId ?: return
        val clean = noteText.trim()
        if (clean.isBlank()) return
        val note = LyricsPracticeNoteEntity(
            documentId = docId,
            noteText = clean
        )
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.addPracticeNote(note) }
            val refreshed = withContext(Dispatchers.IO) { repository.getAggregate(docId) }
            if (refreshed != null) {
                _uiState.update { it.copy(activeAggregate = refreshed) }
            }
        }
    }

    fun stopAndSavePracticeRecording(labelNote: String) {
        val docId = _uiState.value.selectedDocumentId ?: return
        viewModelScope.launch {
            val (wavFile, durationMs) = vocalGuideController.stopPracticeRecording()
            if (wavFile != null && wavFile.exists()) {
                val note = LyricsPracticeNoteEntity(
                    documentId = docId,
                    noteText = labelNote.trim().ifBlank { "Vocal practice take (${durationMs / 1000}s)" },
                    recordingFileUri = Uri.fromFile(wavFile).toString(),
                    recordingDurationMs = durationMs
                )
                withContext(Dispatchers.IO) { repository.addPracticeNote(note) }
                val refreshed = withContext(Dispatchers.IO) { repository.getAggregate(docId) }
                if (refreshed != null) {
                    _uiState.update {
                        it.copy(
                            activeAggregate = refreshed,
                            snackbarMessage = "Practice recording saved"
                        )
                    }
                }
            }
        }
    }

    fun deletePracticeNote(note: LyricsPracticeNoteEntity) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.deletePracticeNote(note.id)
                note.recordingFileUri?.let { uriStr ->
                    runCatching {
                        val file = File(uriStr.removePrefix("file://"))
                        if (file.exists()) file.delete()
                    }
                }
            }
            val docId = _uiState.value.selectedDocumentId ?: return@launch
            val refreshed = withContext(Dispatchers.IO) { repository.getAggregate(docId) }
            if (refreshed != null) {
                _uiState.update { it.copy(activeAggregate = refreshed) }
            }
        }
    }

    // --- Teleprompter Controls & Persistence ---

    fun updateTeleprompterSettings(transform: (TeleprompterSettings) -> TeleprompterSettings) {
        _uiState.update { it.copy(teleprompter = transform(it.teleprompter)) }
    }

    fun persistTeleprompterPosition(progressFraction: Float, sectionId: String?) {
        val docId = _uiState.value.selectedDocumentId ?: return
        _uiState.update { state ->
            val updatedDoc = state.activeAggregate?.document?.copy(
                lastScrollPosition = progressFraction,
                lastSectionId = sectionId
            )
            state.copy(
                activeAggregate = if (updatedDoc != null) {
                    state.activeAggregate.copy(document = updatedDoc)
                } else state.activeAggregate,
                teleprompter = state.teleprompter.copy(activeSectionId = sectionId)
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveTeleprompterPosition(docId, progressFraction, sectionId)
        }
    }

    // --- Cloud Library Sync ---

    fun isCloudSignedIn(): Boolean = cloudAdapter.isSignedIn()

    fun syncCurrentToCloud() {
        val docId = _uiState.value.selectedDocumentId ?: return
        viewModelScope.launch {
            persistCurrentAggregate()
            _uiState.update { it.copy(isCloudBusy = true, cloudStatusMessage = null) }
            val outcome = withContext(Dispatchers.IO) { cloudAdapter.syncDocument(docId) }
            handleCloudOutcome(docId, outcome)
        }
    }

    fun pullCloudLibrary() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCloudBusy = true) }
            val result = withContext(Dispatchers.IO) { cloudAdapter.pullCloudLibrary() }
            val selId = _uiState.value.selectedDocumentId
            val refreshed = if (selId != null) withContext(Dispatchers.IO) { repository.getAggregate(selId) } else null
            _uiState.update { state ->
                state.copy(
                    isCloudBusy = false,
                    activeAggregate = refreshed ?: state.activeAggregate,
                    cloudStatusMessage = result.fold(
                        onSuccess = { count -> "Refreshed from Cloud ($count updated)" },
                        onFailure = { err -> err.localizedMessage ?: "Cloud refresh failed" }
                    )
                )
            }
        }
    }

    fun retryPendingCloudSync() {
        viewModelScope.launch {
            persistCurrentAggregate()
            _uiState.update { it.copy(isCloudBusy = true) }
            val outcomes = withContext(Dispatchers.IO) { cloudAdapter.retryFailedAndPending() }
            val selId = _uiState.value.selectedDocumentId
            val refreshed = if (selId != null) withContext(Dispatchers.IO) { repository.getAggregate(selId) } else null
            val okCount = outcomes.count { it is CloudSyncOutcome.Success }
            val blocked = outcomes.any { it is CloudSyncOutcome.Failure && it.permissionRuleBlocked }
            _uiState.update {
                it.copy(
                    isCloudBusy = false,
                    activeAggregate = refreshed ?: it.activeAggregate,
                    showRulesProposalDialog = blocked,
                    cloudStatusMessage = "Retried ${outcomes.size} item(s): $okCount synced"
                )
            }
        }
    }

    fun resolveCloudConflict(strategy: ConflictResolutionStrategy) {
        val conflict = _uiState.value.pendingConflict ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isCloudBusy = true, pendingConflict = null) }
            val outcome = withContext(Dispatchers.IO) {
                cloudAdapter.resolveConflict(conflict.documentId, strategy)
            }
            handleCloudOutcome(conflict.documentId, outcome)
        }
    }

    fun setRulesProposalDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showRulesProposalDialog = visible) }
    }

    private suspend fun handleCloudOutcome(docId: String, outcome: CloudSyncOutcome) {
        val refreshed = withContext(Dispatchers.IO) { repository.getAggregate(docId) }
        _uiState.update { state ->
            when (outcome) {
                is CloudSyncOutcome.Success -> state.copy(
                    isCloudBusy = false,
                    activeAggregate = refreshed ?: state.activeAggregate,
                    cloudStatusMessage = "Synced v${outcome.cloudVersion}",
                    snackbarMessage = "Cloud sync complete"
                )
                is CloudSyncOutcome.Conflict -> state.copy(
                    isCloudBusy = false,
                    activeAggregate = refreshed ?: state.activeAggregate,
                    pendingConflict = outcome,
                    cloudStatusMessage = "Sync conflict detected"
                )
                is CloudSyncOutcome.Failure -> state.copy(
                    isCloudBusy = false,
                    activeAggregate = refreshed ?: state.activeAggregate,
                    cloudStatusMessage = outcome.message,
                    showRulesProposalDialog = outcome.permissionRuleBlocked
                )
            }
        }
    }

    // --- Export, Import, & Share ---

    fun updateExportOptions(transform: (ExportFormattingOptions) -> ExportFormattingOptions) {
        _uiState.update { it.copy(exportOptions = transform(it.exportOptions)) }
        refreshExportGlyphCheck()
    }

    fun refreshExportGlyphCheck() {
        val agg = _uiState.value.activeAggregate ?: return
        val formatted = LyricsExportEngine.formatAsPlainText(agg, _uiState.value.exportOptions)
        val missing = LyricsExportEngine.inspectMissingGlyphs(formatted)
        _uiState.update { it.copy(pdfMissingGlyphs = missing) }
    }

    fun importTxtFromUri(uri: Uri) {
        viewModelScope.launch {
            val fileName = withContext(Dispatchers.IO) {
                ScriptImportExportUtil.resolveDisplayName(context, uri, "Imported_Lyrics.txt")
            }
            val title = fileName.substringBeforeLast('.')
            val result = repository.importTxtFromUri(context, uri, title)
            result.fold(
                onSuccess = { imported ->
                    _uiState.update {
                        it.copy(
                            selectedDocumentId = imported.document.id,
                            activeAggregate = imported,
                            snackbarMessage = "Imported: ${imported.document.title}"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(snackbarMessage = err.localizedMessage ?: "TXT import failed") }
                }
            )
        }
    }

    fun importJsonBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes().toString(StandardCharsets.UTF_8)
                    } ?: throw IllegalStateException("Unable to read JSON file")
                    val parsed = LyricsExportEngine.parseBackupJson(json).getOrThrow()
                    parsed.forEach { agg -> repository.saveAggregate(agg) }
                    parsed
                }
            }
            result.fold(
                onSuccess = { items ->
                    val first = items.firstOrNull()
                    _uiState.update { state ->
                        state.copy(
                            selectedDocumentId = first?.document?.id ?: state.selectedDocumentId,
                            activeAggregate = first ?: state.activeAggregate,
                            snackbarMessage = "Restored ${items.size} document(s) from JSON backup"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(snackbarMessage = err.localizedMessage ?: "Invalid JSON backup") }
                }
            )
        }
    }

    fun exportCurrentToSafTxt(targetUri: Uri) {
        val agg = _uiState.value.activeAggregate ?: return
        val opts = _uiState.value.exportOptions
        viewModelScope.launch {
            val content = LyricsExportEngine.formatAsPlainText(agg, opts)
            val res = withContext(Dispatchers.IO) {
                LyricsExportEngine.writeTxtToUri(context, targetUri, content)
            }
            _uiState.update {
                it.copy(snackbarMessage = if (res.isSuccess) "TXT exported successfully" else "TXT export failed")
            }
        }
    }

    fun exportCurrentToSafPdf(targetUri: Uri) {
        val agg = _uiState.value.activeAggregate ?: return
        val opts = _uiState.value.exportOptions
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                LyricsExportEngine.exportPdfFile(context, agg, opts).mapCatching { pdfRes ->
                    LyricsExportEngine.copyFileToUri(context, pdfRes.file, targetUri).getOrThrow()
                    pdfRes
                }
            }
            result.fold(
                onSuccess = { pdfRes ->
                    _uiState.update {
                        it.copy(
                            pdfMissingGlyphs = pdfRes.missingGlyphSampleChars,
                            snackbarMessage = "PDF exported (${if (pdfRes.isRtl) "RTL" else "LTR"})"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(snackbarMessage = err.localizedMessage ?: "PDF export failed") }
                }
            )
        }
    }

    fun exportToSafJson(targetUri: Uri, allDocuments: Boolean) {
        val current = _uiState.value.activeAggregate
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val list = if (allDocuments) {
                    activeDocuments.value.mapNotNull { repository.getAggregate(it.id) }
                } else {
                    listOfNotNull(current)
                }
                if (list.isEmpty()) {
                    Result.failure(IllegalStateException("Nothing to back up"))
                } else {
                    val json = LyricsExportEngine.exportBackupJson(list)
                    LyricsExportEngine.writeTxtToUri(context, targetUri, json)
                }
            }
            _uiState.update {
                it.copy(snackbarMessage = if (res.isSuccess) "JSON backup saved" else "JSON backup failed")
            }
        }
    }

    fun prepareShareTxt(onShareIntent: (ShareIntentResult) -> Unit) {
        val agg = _uiState.value.activeAggregate ?: return
        val opts = _uiState.value.exportOptions
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val file = LyricsExportEngine.exportTxtTempFile(context, agg, opts)
                LyricsExportEngine.buildShareFileIntent(
                    context = context,
                    file = file,
                    mimeType = "text/plain",
                    subjectTitle = agg.document.title,
                    chooserTitle = agg.document.title
                )
            }
            onShareIntent(res)
        }
    }

    fun prepareSharePdf(onShareIntent: (ShareIntentResult) -> Unit) {
        val agg = _uiState.value.activeAggregate ?: return
        val opts = _uiState.value.exportOptions
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                LyricsExportEngine.exportPdfFile(context, agg, opts).fold(
                    onSuccess = { pdfRes ->
                        LyricsExportEngine.buildShareFileIntent(
                            context = context,
                            file = pdfRes.file,
                            mimeType = "application/pdf",
                            subjectTitle = agg.document.title,
                            chooserTitle = agg.document.title
                        )
                    },
                    onFailure = { err ->
                        ShareIntentResult.Invalid(err.localizedMessage ?: "PDF export failed")
                    }
                )
            }
            onShareIntent(res)
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        autosaveJob?.cancel()
        vocalGuideController.release()
    }
}
