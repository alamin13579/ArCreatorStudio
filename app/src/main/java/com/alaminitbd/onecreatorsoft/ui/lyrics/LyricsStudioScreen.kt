package com.alaminitbd.onecreatorsoft.ui.lyrics

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alaminitbd.onecreatorsoft.audio.mastering.AudioShareManager
import com.alaminitbd.onecreatorsoft.audio.mastering.ShareIntentResult
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsStudioScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit,
    onCreateQuoteGraphic: (String) -> Unit = {},
    studioViewModel: LyricsStudioViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by studioViewModel.uiState.collectAsState()
    val filteredDocuments by studioViewModel.filteredDocuments.collectAsState()
    val activeDocuments by studioViewModel.activeDocuments.collectAsState()
    val deletedDocuments by studioViewModel.deletedDocuments.collectAsState()
    val recentDocuments by studioViewModel.recentDocuments.collectAsState()
    val nasheedDocuments by studioViewModel.nasheedDocuments.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    var showNewDocDialog by remember { mutableStateOf(false) }
    var newDocNasheedMode by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        studioViewModel.clearSnackbar()
    }

    // Flush pending autosave when leaving screen
    DisposableEffect(Unit) {
        onDispose { studioViewModel.flushAutosaveNow() }
    }

    // SAF Import & Export Launchers
    val importTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) studioViewModel.importTxtFromUri(uri)
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) studioViewModel.importJsonBackupFromUri(uri)
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) studioViewModel.exportCurrentToSafTxt(uri)
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) studioViewModel.exportCurrentToSafPdf(uri)
    }

    var jsonBackupAll by remember { mutableStateOf(false) }
    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) studioViewModel.exportToSafJson(uri, jsonBackupAll)
    }

    fun launchShare(res: ShareIntentResult) {
        if (res is ShareIntentResult.Ready) {
            try {
                context.startActivity(res.chooserIntent)
            } catch (_: Throwable) {}
        }
    }

    val inTeleprompterFullScreen =
        uiState.activeTab == LyricsStudioTab.TELEPROMPTER && uiState.teleprompter.isFullScreen

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (!inTeleprompterFullScreen) {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = Strings.get(currentLang, "lyrics_studio_title"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val docTitle = uiState.activeAggregate?.document?.title
                            if (!docTitle.isNullOrBlank()) {
                                Text(
                                    text = "$docTitle • ${autosaveLabel(currentLang, uiState.autosaveStatus)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                studioViewModel.flushAutosaveNow()
                                onBack()
                            },
                            modifier = Modifier.size(48.dp).testTag("lyrics_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = Strings.get(currentLang, "back")
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { studioViewModel.setTrashDialogVisible(true) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = Strings.get(currentLang, "lyrics_trash_btn")
                            )
                        }
                        IconButton(
                            onClick = {
                                newDocNasheedMode = uiState.activeTab == LyricsStudioTab.NASHEED
                                showNewDocDialog = true
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddCircleOutline,
                                contentDescription = Strings.get(currentLang, "lyrics_new_document")
                            )
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!inTeleprompterFullScreen) {
                val tabs = listOf(
                    LyricsStudioTab.MY_LYRICS to Strings.get(currentLang, "lyrics_tab_my_lyrics"),
                    LyricsStudioTab.CLOUD to Strings.get(currentLang, "lyrics_tab_cloud"),
                    LyricsStudioTab.CHORDS to Strings.get(currentLang, "lyrics_tab_chords"),
                    LyricsStudioTab.NASHEED to Strings.get(currentLang, "lyrics_tab_nasheed"),
                    LyricsStudioTab.TELEPROMPTER to Strings.get(currentLang, "lyrics_tab_teleprompter"),
                    LyricsStudioTab.VOCAL_GUIDE to Strings.get(currentLang, "lyrics_tab_vocal_guide"),
                    LyricsStudioTab.EXPORT to Strings.get(currentLang, "lyrics_tab_export")
                )
                ScrollableTabRow(
                    selectedTabIndex = tabs.indexOfFirst { it.first == uiState.activeTab }.coerceAtLeast(0),
                    edgePadding = 8.dp
                ) {
                    tabs.forEach { (tab, title) ->
                        Tab(
                            selected = uiState.activeTab == tab,
                            onClick = { studioViewModel.selectTab(tab) },
                            text = { Text(title, maxLines = 1) },
                            modifier = Modifier.testTag("lyrics_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (uiState.activeTab) {
                    LyricsStudioTab.MY_LYRICS -> MyLyricsManagerTab(
                        currentLang = currentLang,
                        uiState = uiState,
                        filteredDocuments = filteredDocuments,
                        recentDocuments = recentDocuments,
                        onSearchChange = studioViewModel::updateSearchQuery,
                        onLanguageFilterChange = studioViewModel::setLanguageFilter,
                        onToggleFavoritesOnly = studioViewModel::toggleFavoritesOnly,
                        onSortChange = studioViewModel::setSortOption,
                        onSelectDocument = studioViewModel::selectDocument,
                        onToggleFavorite = studioViewModel::toggleFavorite,
                        onDuplicateSelected = studioViewModel::duplicateSelectedDocument,
                        onSoftDeleteDocument = studioViewModel::softDeleteDocument,
                        onOpenNewDialog = { isNasheed ->
                            newDocNasheedMode = isNasheed
                            showNewDocDialog = true
                        },
                        onTriggerImportTxt = { importTxtLauncher.launch(arrayOf("text/plain", "text/*")) },
                        onTriggerImportJson = { importJsonLauncher.launch(arrayOf("application/json", "text/*")) },
                        onOpenTrash = { studioViewModel.setTrashDialogVisible(true) },
                        onUpdateMetadata = { t, a, l, c, d, s ->
                            studioViewModel.updateMetadata(
                                title = t,
                                artistAuthor = a,
                                language = l,
                                category = c,
                                description = d,
                                status = s
                            )
                        }
                    )

                    LyricsStudioTab.CLOUD -> CloudLyricsLibraryTab(
                        currentLang = currentLang,
                        uiState = uiState,
                        documents = activeDocuments,
                        isSignedIn = studioViewModel.isCloudSignedIn(),
                        onSyncCurrent = studioViewModel::syncCurrentToCloud,
                        onPullCloud = studioViewModel::pullCloudLibrary,
                        onRetryAll = studioViewModel::retryPendingCloudSync,
                        onViewRulesProposal = { studioViewModel.setRulesProposalDialogVisible(true) },
                        onSelectDocument = studioViewModel::selectDocument
                    )

                    LyricsStudioTab.CHORDS -> VerseAndChordEditorTab(
                        currentLang = currentLang,
                        aggregate = uiState.activeAggregate,
                        onAddSection = studioViewModel::addSection,
                        onMoveSection = studioViewModel::moveSection,
                        onRemoveSection = studioViewModel::removeSection,
                        onUpdateSectionTitle = { secId, title ->
                            studioViewModel.updateSectionDetails(sectionId = secId, title = title)
                        },
                        onAddLine = studioViewModel::addLineToSection,
                        onUpdateLineText = { secId, lineId, txt ->
                            studioViewModel.updateLine(sectionId = secId, lineId = lineId, text = txt)
                        },
                        onRemoveLine = studioViewModel::removeLine,
                        onAddChordToLine = studioViewModel::addChordToLine,
                        onRemoveChordFromLine = studioViewModel::removeChordFromLine,
                        onTranspose = studioViewModel::transposeChords,
                        onUpdateKeyAndCapo = { sKey, oKey, capo ->
                            studioViewModel.updateMetadata(songKey = sKey, originalKey = oKey, capo = capo)
                        }
                    )

                    LyricsStudioTab.NASHEED -> IslamicNasheedStudioTab(
                        currentLang = currentLang,
                        aggregate = uiState.activeAggregate,
                        nasheedDocuments = nasheedDocuments,
                        customCategories = uiState.customCategories,
                        onSelectDocument = studioViewModel::selectDocument,
                        onCreateNasheed = {
                            newDocNasheedMode = true
                            showNewDocDialog = true
                        },
                        onAddCustomCategory = studioViewModel::addCustomCategory,
                        onSelectCategory = { cat -> studioViewModel.updateMetadata(category = cat) },
                        onSelectLanguage = { lang -> studioViewModel.updateMetadata(language = lang) },
                        onAddSection = { type -> studioViewModel.addSection(type) },
                        onUpdateSectionTranslations = { secId, tr, tl ->
                            studioViewModel.updateSectionDetails(sectionId = secId, translation = tr, transliteration = tl)
                        },
                        onUpdateLineFields = { secId, lineId, txt, tr, tl ->
                            studioViewModel.updateLine(sectionId = secId, lineId = lineId, text = txt, translation = tr, transliteration = tl)
                        },
                        onAddLine = studioViewModel::addLineToSection,
                        onTriggerImportTxt = { importTxtLauncher.launch(arrayOf("text/plain", "text/*")) },
                        onGoToExport = { studioViewModel.selectTab(LyricsStudioTab.EXPORT) }
                    )

                    LyricsStudioTab.TELEPROMPTER -> LyricsTeleprompterTab(
                        currentLang = currentLang,
                        aggregate = uiState.activeAggregate,
                        settings = uiState.teleprompter,
                        onUpdateSettings = studioViewModel::updateTeleprompterSettings,
                        onPersistPosition = studioViewModel::persistTeleprompterPosition
                    )

                    LyricsStudioTab.VOCAL_GUIDE -> VocalGuideTab(
                        currentLang = currentLang,
                        aggregate = uiState.activeAggregate,
                        vocalGuideController = studioViewModel.vocalGuideController,
                        onAddVocalCue = studioViewModel::addVocalCue,
                        onRemoveVocalCue = studioViewModel::removeVocalCue,
                        onUpdateSectionNotes = { secId, vocalNote, transNote ->
                            studioViewModel.updateSectionDetails(
                                sectionId = secId,
                                vocalNote = vocalNote,
                                transitionInstruction = transNote
                            )
                        },
                        onAddPracticeNote = studioViewModel::addTextPracticeNote,
                        onStopAndSaveRecording = studioViewModel::stopAndSavePracticeRecording,
                        onDeletePracticeNote = studioViewModel::deletePracticeNote
                    )

                    LyricsStudioTab.EXPORT -> ExportAndShareTab(
                        currentLang = currentLang,
                        aggregate = uiState.activeAggregate,
                        options = uiState.exportOptions,
                        missingGlyphs = uiState.pdfMissingGlyphs,
                        onUpdateOptions = studioViewModel::updateExportOptions,
                        onExportTxtSaf = {
                            val title = uiState.activeAggregate?.document?.title ?: "lyrics"
                            exportTxtLauncher.launch("${title.replace(" ", "_")}.txt")
                        },
                        onExportPdfSaf = {
                            val title = uiState.activeAggregate?.document?.title ?: "lyrics"
                            exportPdfLauncher.launch("${title.replace(" ", "_")}.pdf")
                        },
                        onExportJsonCurrentSaf = {
                            jsonBackupAll = false
                            val title = uiState.activeAggregate?.document?.title ?: "lyrics"
                            exportJsonLauncher.launch("${title.replace(" ", "_")}_backup.json")
                        },
                        onExportJsonAllSaf = {
                            jsonBackupAll = true
                            exportJsonLauncher.launch("ar_creator_lyrics_library_backup.json")
                        },
                        onImportJsonSaf = { importJsonLauncher.launch(arrayOf("application/json", "text/*")) },
                        onShareTxt = { studioViewModel.prepareShareTxt(::launchShare) },
                        onSharePdf = { studioViewModel.prepareSharePdf(::launchShare) },
                        onCreateQuoteGraphic = onCreateQuoteGraphic
                    )
                }
            }
        }
    }

    // New Lyrics / Nasheed Dialog
    if (showNewDocDialog) {
        NewLyricsDocumentDialog(
            currentLang = currentLang,
            isNasheed = newDocNasheedMode,
            customCategories = uiState.customCategories,
            onCreate = { title, artist, langCode, category ->
                studioViewModel.createNewDocument(
                    title = title,
                    artistAuthor = artist,
                    language = langCode,
                    category = category,
                    isNasheed = newDocNasheedMode
                )
                showNewDocDialog = false
            },
            onDismiss = { showNewDocDialog = false }
        )
    }

    // Trash Bin Dialog
    if (uiState.showTrashDialog) {
        AlertDialog(
            onDismissRequest = { studioViewModel.setTrashDialogVisible(false) },
            title = { Text(Strings.get(currentLang, "lyrics_trash_title")) },
            text = {
                if (deletedDocuments.isEmpty()) {
                    Text(Strings.get(currentLang, "lyrics_trash_empty"))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(deletedDocuments, key = { "trash_${it.id}" }) { deletedDoc ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(deletedDoc.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                TextButton(onClick = { studioViewModel.restoreDocument(deletedDoc.id) }) {
                                    Text(Strings.get(currentLang, "lyrics_restore_action"))
                                }
                                TextButton(onClick = { studioViewModel.hardDeleteDocument(deletedDoc.id) }) {
                                    Text(Strings.get(currentLang, "lyrics_delete_forever"), color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { studioViewModel.setTrashDialogVisible(false) }) {
                    Text(Strings.get(currentLang, "close"))
                }
            }
        )
    }

    // Cloud Sync Conflict Resolution Dialog
    val conflict = uiState.pendingConflict
    if (conflict != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(Strings.get(currentLang, "lyrics_cloud_conflict_title")) },
            text = {
                Text("Remote version v${conflict.remotePayload.cloudVersion} conflicts with local edits (${conflict.remotePayload.title}).")
            },
            confirmButton = {
                Button(onClick = { studioViewModel.resolveCloudConflict(ConflictResolutionStrategy.KEEP_LOCAL_OVERWRITE_CLOUD) }) {
                    Text(Strings.get(currentLang, "lyrics_cloud_keep_local"))
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { studioViewModel.resolveCloudConflict(ConflictResolutionStrategy.KEEP_CLOUD_OVERWRITE_LOCAL) }) {
                    Text(Strings.get(currentLang, "lyrics_cloud_keep_cloud"))
                }
            }
        )
    }

    // Firestore Rules Proposal Notice Dialog (does NOT touch live firestore.rules)
    if (uiState.showRulesProposalDialog) {
        AlertDialog(
            onDismissRequest = { studioViewModel.setRulesProposalDialogVisible(false) },
            title = { Text(Strings.get(currentLang, "lyrics_cloud_rules_notice_title")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Strings.get(currentLang, "lyrics_cloud_rules_notice_body"), style = MaterialTheme.typography.bodySmall)
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = LyricsCloudSyncAdapter.PROPOSED_FIRESTORE_RULES_SNIPPET.trim(),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { studioViewModel.setRulesProposalDialogVisible(false) }) {
                    Text(Strings.get(currentLang, "close"))
                }
            }
        )
    }
}

@Composable
private fun NewLyricsDocumentDialog(
    currentLang: AppLanguage,
    isNasheed: Boolean,
    customCategories: List<String>,
    onCreate: (title: String, artist: String, langCode: String, category: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var langCode by remember { mutableStateOf(currentLang.code) }
    var category by remember { mutableStateOf(if (isNasheed) "Islamic Nasheed" else "Song") }
    val cats = remember(isNasheed, customCategories) {
        if (isNasheed) (NasheedCategories.DEFAULTS + customCategories).distinct()
        else (listOf("Song", "Poetry", "Spoken Word") + NasheedCategories.DEFAULTS + customCategories).distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                Strings.get(
                    currentLang,
                    if (isNasheed) "lyrics_new_nasheed" else "lyrics_new_document"
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(Strings.get(currentLang, "lyrics_field_title")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text(Strings.get(currentLang, "lyrics_field_artist")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("bn", "en", "hi", "ar", "ur").forEach { code ->
                        FilterChip(selected = langCode == code, onClick = { langCode = code }, label = { Text(code.uppercase()) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cats.forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(title, artist, langCode, category) }) {
                Text(Strings.get(currentLang, "save"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.get(currentLang, "cancel"))
            }
        }
    )
}

private fun autosaveLabel(currentLang: AppLanguage, status: AutosaveStatus): String {
    return when (status) {
        AutosaveStatus.SAVED -> Strings.get(currentLang, "lyrics_autosave_saved")
        AutosaveStatus.DIRTY -> Strings.get(currentLang, "lyrics_autosave_dirty")
        AutosaveStatus.SAVING -> Strings.get(currentLang, "lyrics_autosave_saving")
        AutosaveStatus.ERROR -> Strings.get(currentLang, "error")
    }
}
