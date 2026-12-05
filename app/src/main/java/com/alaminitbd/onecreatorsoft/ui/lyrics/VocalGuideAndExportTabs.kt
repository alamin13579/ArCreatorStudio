package com.alaminitbd.onecreatorsoft.ui.lyrics

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.alaminitbd.onecreatorsoft.audio.model.RecordingState
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentAggregate
import com.alaminitbd.onecreatorsoft.data.LyricsPracticeNoteEntity
import com.alaminitbd.onecreatorsoft.data.VocalCueType
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

private val QUICK_VOCAL_CUE_PRESETS = listOf(
    VocalCueType.DYNAMIC to "Start softly",
    VocalCueType.TRANSITION to "Increase vocal intensity",
    VocalCueType.PAUSE to "Pause before Chorus",
    VocalCueType.REPEAT to "Repeat Chorus",
    VocalCueType.EMPHASIS to "Strong ending"
)

@Composable
fun VocalGuideTab(
    currentLang: AppLanguage,
    aggregate: LyricsDocumentAggregate?,
    vocalGuideController: LyricsVocalGuideController,
    onAddVocalCue: (sectionId: String?, lineId: String?, type: VocalCueType, label: String) -> Unit,
    onRemoveVocalCue: (String) -> Unit,
    onUpdateSectionNotes: (sectionId: String, vocalNote: String?, transitionNote: String?) -> Unit,
    onAddPracticeNote: (String) -> Unit,
    onStopAndSaveRecording: (String) -> Unit,
    onDeletePracticeNote: (LyricsPracticeNoteEntity) -> Unit
) {
    if (aggregate == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(Strings.get(currentLang, "lyrics_empty_list"))
        }
        return
    }

    val context = LocalContext.current
    val ttsState by vocalGuideController.ttsState.collectAsState()
    val recState by vocalGuideController.recordingState.collectAsState()

    var selectedCueType by remember { mutableStateOf(VocalCueType.BREATH) }
    var customCueText by remember { mutableStateOf("") }
    var targetSectionId by remember(aggregate.document.id) {
        mutableStateOf(aggregate.sections.firstOrNull()?.section?.id)
    }
    var practiceNoteDraft by remember { mutableStateOf("") }
    var showPermissionRationale by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showPermissionRationale = false
            vocalGuideController.startPracticeRecording()
        } else {
            showPermissionRationale = true
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section Selector for Cues & Notes
        if (aggregate.sections.isNotEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = Strings.get(currentLang, "lyrics_vocal_cues_title"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            aggregate.sections.forEach { swl ->
                                FilterChip(
                                    selected = targetSectionId == swl.section.id,
                                    onClick = { targetSectionId = swl.section.id },
                                    label = { Text(swl.section.title) }
                                )
                            }
                        }

                        // Quick Presets
                        Text(Strings.get(currentLang, "lyrics_vocal_presets_label"), style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QUICK_VOCAL_CUE_PRESETS.forEach { (type, label) ->
                                AssistChip(
                                    onClick = { onAddVocalCue(targetSectionId, null, type, label) },
                                    label = { Text("+ $label") }
                                )
                            }
                        }

                        // Custom Cue Builder
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VocalCueType.entries.forEach { type ->
                                FilterChip(
                                    selected = selectedCueType == type,
                                    onClick = { selectedCueType = type },
                                    label = { Text(type.defaultLabel) }
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customCueText,
                                onValueChange = { customCueText = it },
                                placeholder = { Text("Custom vocal cue...") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    onAddVocalCue(targetSectionId, null, selectedCueType, customCueText)
                                    customCueText = ""
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(Strings.get(currentLang, "lyrics_add_chord").replace("Chord", "Cue"))
                            }
                        }

                        // Existing Cues List
                        aggregate.vocalCues.forEach { cue ->
                            val secName = aggregate.sections.firstOrNull { it.section.id == cue.sectionId }?.section?.title ?: "Song"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("[$secName] ${cue.cueType}: ${cue.label}", modifier = Modifier.weight(1f))
                                IconButton(onClick = { onRemoveVocalCue(cue.id) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = Strings.get(currentLang, "delete"))
                                }
                            }
                        }

                        // Section Vocal & Transition Note Fields
                        val activeSec = aggregate.sections.firstOrNull { it.section.id == targetSectionId }?.section
                        if (activeSec != null) {
                            OutlinedTextField(
                                value = activeSec.vocalNote,
                                onValueChange = { onUpdateSectionNotes(activeSec.id, it, null) },
                                label = { Text("${activeSec.title} • ${Strings.get(currentLang, "lyrics_vocal_section_note_label")}") },
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 2
                            )
                            OutlinedTextField(
                                value = activeSec.transitionInstruction,
                                onValueChange = { onUpdateSectionNotes(activeSec.id, null, it) },
                                label = { Text("${activeSec.title} • ${Strings.get(currentLang, "lyrics_vocal_transition_label")}") },
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }

        // Android Text-to-Speech Guide Card
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(Strings.get(currentLang, "lyrics_tts_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (!ttsState.statusMessage.isNullOrBlank()) {
                        Text(ttsState.statusMessage!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Text("${Strings.get(currentLang, "lyrics_tts_speed")}: ${"%.2f".format(ttsState.speechRate)}x", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = ttsState.speechRate,
                        onValueChange = { vocalGuideController.setTtsSpeed(it) },
                        valueRange = 0.6f..1.6f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val lines = aggregate.sections.flatMap { it.lines.map { l -> l.text } }
                                    .ifEmpty { aggregate.document.lyricsContent.lines() }
                                vocalGuideController.speakLines(lines, aggregate.document.language)
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.VolumeUp, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.get(currentLang, "lyrics_tts_play"))
                        }
                        if (ttsState.isSpeaking) {
                            OutlinedButton(onClick = { vocalGuideController.pauseTts() }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(Strings.get(currentLang, "lyrics_prompter_pause"))
                            }
                        } else if (ttsState.isPaused) {
                            OutlinedButton(onClick = { vocalGuideController.resumeTts() }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(Strings.get(currentLang, "lyrics_prompter_resume"))
                            }
                        }
                        OutlinedButton(onClick = { vocalGuideController.stopTts() }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(Strings.get(currentLang, "lyrics_prompter_stop"))
                        }
                    }
                }
            }
        }

        // Practice Voice Recording (Reusing AudioRecordingEngine) & Personal Notes
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text(Strings.get(currentLang, "lyrics_practice_rec_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    if (showPermissionRationale) {
                        Text(
                            text = Strings.get(currentLang, "lyrics_practice_rec_permission_needed"),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!recState.errorMessage.isNullOrBlank()) {
                        Text(recState.errorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    if (recState.recordingState != RecordingState.IDLE) {
                        Text("Recording: ${recState.durationMs / 1000}s | RMS ${(recState.rmsLevel * 100).toInt()}%")
                        LinearProgressIndicator(
                            progress = { recState.peakLevel.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (recState.recordingState) {
                            RecordingState.IDLE, RecordingState.FINALIZING -> {
                                Button(
                                    onClick = {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            vocalGuideController.startPracticeRecording()
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("vocal_practice_rec_btn")
                                ) {
                                    Icon(Icons.Default.FiberManualRecord, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(Strings.get(currentLang, "lyrics_practice_rec_start"))
                                }
                            }
                            RecordingState.RECORDING -> {
                                OutlinedButton(onClick = { vocalGuideController.pausePracticeRecording() }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(Strings.get(currentLang, "lyrics_prompter_pause"))
                                }
                                Button(onClick = { onStopAndSaveRecording(practiceNoteDraft) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(Strings.get(currentLang, "lyrics_prompter_stop"))
                                }
                            }
                            RecordingState.PAUSED -> {
                                OutlinedButton(onClick = { vocalGuideController.resumePracticeRecording() }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(Strings.get(currentLang, "lyrics_prompter_resume"))
                                }
                                Button(onClick = { onStopAndSaveRecording(practiceNoteDraft) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(Strings.get(currentLang, "lyrics_prompter_stop"))
                                }
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = practiceNoteDraft,
                            onValueChange = { practiceNoteDraft = it },
                            placeholder = { Text(Strings.get(currentLang, "lyrics_practice_note_hint")) },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                onAddPracticeNote(practiceNoteDraft)
                                practiceNoteDraft = ""
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(Strings.get(currentLang, "save"))
                        }
                    }
                }
            }
        }

        // Saved Practice Notes & Voice Recordings
        if (aggregate.practiceNotes.isNotEmpty()) {
            item {
                Text(Strings.get(currentLang, "lyrics_practice_notes_title"), style = MaterialTheme.typography.titleSmall)
            }
            items(aggregate.practiceNotes, key = { it.id }) { note ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(note.noteText, style = MaterialTheme.typography.bodyMedium)
                            if (note.recordingFileUri != null) {
                                Text(
                                    text = "WAV (${note.recordingDurationMs / 1000}s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (note.recordingFileUri != null) {
                            val isPlayingThis = recState.activePlayingUri == note.recordingFileUri
                            IconButton(
                                onClick = {
                                    if (isPlayingThis) vocalGuideController.stopPracticeAudio()
                                    else vocalGuideController.playPracticeAudio(note.recordingFileUri)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlayingThis) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlayingThis) Strings.get(currentLang, "lyrics_prompter_stop") else "Play"
                                )
                            }
                        }
                        IconButton(onClick = { onDeletePracticeNote(note) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = Strings.get(currentLang, "delete"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExportAndShareTab(
    currentLang: AppLanguage,
    aggregate: LyricsDocumentAggregate?,
    options: ExportFormattingOptions,
    missingGlyphs: List<String>,
    onUpdateOptions: ((ExportFormattingOptions) -> ExportFormattingOptions) -> Unit,
    onExportTxtSaf: () -> Unit,
    onExportPdfSaf: () -> Unit,
    onExportJsonCurrentSaf: () -> Unit,
    onExportJsonAllSaf: () -> Unit,
    onImportJsonSaf: () -> Unit,
    onShareTxt: () -> Unit,
    onSharePdf: () -> Unit,
    onCreateQuoteGraphic: (String) -> Unit = {}
) {
    if (aggregate == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(Strings.get(currentLang, "lyrics_empty_list"))
        }
        return
    }

    val previewText = remember(aggregate, options) {
        LyricsExportEngine.formatAsPlainText(aggregate, options)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Formatting Toggles
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = options.includeAuthor,
                            onClick = { onUpdateOptions { it.copy(includeAuthor = !it.includeAuthor) } },
                            label = { Text(Strings.get(currentLang, "lyrics_export_include_author")) }
                        )
                        FilterChip(
                            selected = options.includeDate,
                            onClick = { onUpdateOptions { it.copy(includeDate = !it.includeDate) } },
                            label = { Text(Strings.get(currentLang, "lyrics_export_include_date")) }
                        )
                        FilterChip(
                            selected = options.includeChords,
                            onClick = { onUpdateOptions { it.copy(includeChords = !it.includeChords) } },
                            label = { Text(Strings.get(currentLang, "lyrics_export_include_chords")) }
                        )
                        FilterChip(
                            selected = options.includeVocalCues,
                            onClick = { onUpdateOptions { it.copy(includeVocalCues = !it.includeVocalCues) } },
                            label = { Text(Strings.get(currentLang, "lyrics_export_include_cues")) }
                        )
                        FilterChip(
                            selected = options.includeTranslations,
                            onClick = { onUpdateOptions { it.copy(includeTranslations = !it.includeTranslations) } },
                            label = { Text(Strings.get(currentLang, "lyrics_export_include_trans")) }
                        )
                    }

                    if (missingGlyphs.isNotEmpty()) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                            Text(
                                text = "${Strings.get(currentLang, "lyrics_pdf_glyph_warning")} ${missingGlyphs.joinToString(" ")}",
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onExportTxtSaf, modifier = Modifier.heightIn(min = 48.dp).testTag("export_txt_saf_btn")) {
                            Text(Strings.get(currentLang, "lyrics_export_txt"))
                        }
                        Button(onClick = onExportPdfSaf, modifier = Modifier.heightIn(min = 48.dp).testTag("export_pdf_saf_btn")) {
                            Text(Strings.get(currentLang, "lyrics_export_pdf"))
                        }
                        OutlinedButton(onClick = onShareTxt, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.get(currentLang, "lyrics_share_txt"))
                        }
                        OutlinedButton(onClick = onSharePdf, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.get(currentLang, "lyrics_share_pdf"))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = onExportJsonCurrentSaf, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(Strings.get(currentLang, "lyrics_export_json_one"))
                        }
                        OutlinedButton(onClick = onExportJsonAllSaf, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(Strings.get(currentLang, "lyrics_export_json_all"))
                        }
                        OutlinedButton(onClick = onImportJsonSaf, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(Strings.get(currentLang, "lyrics_import_json"))
                        }
                        OutlinedButton(
                            onClick = {
                                val snippet = aggregate.sections.firstOrNull()?.lines?.take(2)?.joinToString("\n") { it.text }
                                    ?: aggregate.document.lyricsContent.lines().take(2).joinToString("\n")
                                onCreateQuoteGraphic(snippet.ifBlank { aggregate.document.title })
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("lyrics_create_quote_graphic_btn")
                        ) {
                            Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.get(currentLang, "design_create_quote_card"))
                        }
                    }
                }
            }
        }

        // Export Live Preview
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = Strings.get(currentLang, "lyrics_export_preview_title"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = previewText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
