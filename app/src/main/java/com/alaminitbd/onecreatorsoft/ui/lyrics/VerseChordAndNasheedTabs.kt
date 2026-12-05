package com.alaminitbd.onecreatorsoft.ui.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.data.ChordPlacementCodec
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentAggregate
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentEntity
import com.alaminitbd.onecreatorsoft.data.LyricsSectionType
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

@Composable
fun VerseAndChordEditorTab(
    currentLang: AppLanguage,
    aggregate: LyricsDocumentAggregate?,
    onAddSection: (LyricsSectionType, String?) -> Unit,
    onMoveSection: (Int, Int) -> Unit,
    onRemoveSection: (String) -> Unit,
    onUpdateSectionTitle: (String, String) -> Unit,
    onAddLine: (String) -> Unit,
    onUpdateLineText: (String, String, String) -> Unit,
    onRemoveLine: (String, String) -> Unit,
    onAddChordToLine: (String, String, String, Int) -> Unit,
    onRemoveChordFromLine: (String, String, String) -> Unit,
    onTranspose: (Int) -> Unit,
    onUpdateKeyAndCapo: (songKey: String?, originalKey: String?, capo: Int?) -> Unit
) {
    if (aggregate == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(Strings.get(currentLang, "lyrics_empty_list"))
        }
        return
    }

    val doc = aggregate.document
    val isRtl = LyricsExportEngine.isRtlLanguage(doc.language)
    var chordPickerTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // sectionId to lineId
    var customSectionTitle by remember { mutableStateOf("") }
    var showPreviewCard by remember { mutableStateOf(false) }

    CompositionLocalProvider(
        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Song Key, Original Key, Capo & Semitone Transpose Bar
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = Strings.get(currentLang, "lyrics_chords_detached_note"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(Strings.get(currentLang, "lyrics_song_key_label"), style = MaterialTheme.typography.labelSmall)
                                Text(doc.songKey, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(Strings.get(currentLang, "lyrics_original_key_label"), style = MaterialTheme.typography.labelSmall)
                                Text(doc.originalKey, style = MaterialTheme.typography.titleMedium)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${Strings.get(currentLang, "lyrics_capo_label")}: ${doc.capo}", style = MaterialTheme.typography.labelSmall)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onUpdateKeyAndCapo(null, null, (doc.capo - 1).coerceAtLeast(0)) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "Capo -")
                                    }
                                    IconButton(
                                        onClick = { onUpdateKeyAndCapo(null, null, (doc.capo + 1).coerceAtMost(11)) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Capo +")
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onTranspose(-1) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("lyrics_transpose_down_btn")
                            ) {
                                Text(Strings.get(currentLang, "lyrics_transpose_down"))
                            }
                            OutlinedButton(
                                onClick = { onTranspose(1) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("lyrics_transpose_up_btn")
                            ) {
                                Text(Strings.get(currentLang, "lyrics_transpose_up"))
                            }
                            OutlinedButton(
                                onClick = { showPreviewCard = !showPreviewCard },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(Strings.get(currentLang, "lyrics_arrangement_preview"))
                            }
                        }
                    }
                }
            }

            // Full Arrangement Preview
            if (showPreviewCard) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = Strings.get(currentLang, "lyrics_arrangement_preview"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = LyricsExportEngine.formatAsPlainText(aggregate),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Quick Add Section Bar
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Strings.get(currentLang, "lyrics_add_section"), style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LyricsSectionType.entries.filter { it != LyricsSectionType.CUSTOM }.forEach { type ->
                            AssistChip(
                                onClick = { onAddSection(type, null) },
                                label = { Text("+ ${type.defaultLabel}") }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customSectionTitle,
                            onValueChange = { customSectionTitle = it },
                            placeholder = { Text("Custom section title") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                onAddSection(LyricsSectionType.CUSTOM, customSectionTitle)
                                customSectionTitle = ""
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(Strings.get(currentLang, "lyrics_add_section"))
                        }
                    }
                }
            }

            // Sections & Lines
            itemsIndexed(aggregate.sections, key = { _, swl -> swl.section.id }) { secIdx, swl ->
                val sec = swl.section
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = sec.title,
                                onValueChange = { onUpdateSectionTitle(sec.id, it) },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            IconButton(
                                onClick = { onMoveSection(secIdx, -1) },
                                enabled = secIdx > 0,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = Strings.get(currentLang, "lyrics_move_up"))
                            }
                            IconButton(
                                onClick = { onMoveSection(secIdx, 1) },
                                enabled = secIdx < aggregate.sections.lastIndex,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = Strings.get(currentLang, "lyrics_move_down"))
                            }
                            IconButton(
                                onClick = { onRemoveSection(sec.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = Strings.get(currentLang, "delete"))
                            }
                        }

                        swl.lines.forEach { line ->
                            val chords = ChordPlacementCodec.decode(line.chordsJson)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (chords.isNotEmpty()) {
                                    Text(
                                        text = ChordMusicEngine.formatChordOverlayLine(line.text, chords),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        chords.forEach { cp ->
                                            InputChip(
                                                selected = true,
                                                onClick = { onRemoveChordFromLine(sec.id, line.id, cp.id) },
                                                label = { Text("${cp.chordSymbol} @${cp.charOffset}") },
                                                trailingIcon = {
                                                    Icon(Icons.Default.Close, contentDescription = Strings.get(currentLang, "delete"), modifier = Modifier.size(14.dp))
                                                }
                                            )
                                        }
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedTextField(
                                        value = line.text,
                                        onValueChange = { onUpdateLineText(sec.id, line.id, it) },
                                        modifier = Modifier.weight(1f),
                                        singleLine = false,
                                        maxLines = 3
                                    )
                                    IconButton(
                                        onClick = { chordPickerTarget = sec.id to line.id },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Default.LibraryMusic, contentDescription = Strings.get(currentLang, "lyrics_add_chord"), tint = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(
                                        onClick = { onRemoveLine(sec.id, line.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Default.RemoveCircleOutline, contentDescription = Strings.get(currentLang, "delete"))
                                    }
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { onAddLine(sec.id) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.get(currentLang, "lyrics_add_line"))
                        }
                    }
                }
            }
        }
    }

    val target = chordPickerTarget
    if (target != null) {
        val targetLineText = aggregate.sections
            .firstOrNull { it.section.id == target.first }
            ?.lines?.firstOrNull { it.id == target.second }
            ?.text.orEmpty()
        ChordLibraryPickerDialog(
            currentLang = currentLang,
            lineText = targetLineText,
            onSelectChord = { symbol, offset ->
                onAddChordToLine(target.first, target.second, symbol, offset)
                chordPickerTarget = null
            },
            onDismiss = { chordPickerTarget = null }
        )
    }
}

@Composable
fun ChordLibraryPickerDialog(
    currentLang: AppLanguage,
    lineText: String,
    onSelectChord: (chordSymbol: String, charOffset: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedQuality by remember { mutableStateOf<ChordQuality?>(null) }
    var offsetFloat by remember { mutableStateOf(0f) }
    val maxOffset = lineText.length.coerceAtLeast(1).toFloat()
    val filteredChords = remember(search, selectedQuality) {
        ChordMusicEngine.searchChordLibrary(search, selectedQuality)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Strings.get(currentLang, "lyrics_chord_library_title")) },
        text = {
            Column(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(Strings.get(currentLang, "lyrics_chord_search_hint")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(selected = selectedQuality == null, onClick = { selectedQuality = null }, label = { Text("All") })
                    ChordQuality.entries.forEach { q ->
                        FilterChip(
                            selected = selectedQuality == q,
                            onClick = { selectedQuality = q },
                            label = { Text(q.displayName) }
                        )
                    }
                }
                Text("${Strings.get(currentLang, "lyrics_chord_offset_label")}: ${offsetFloat.toInt()}", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = offsetFloat,
                    onValueChange = { offsetFloat = it },
                    valueRange = 0f..maxOffset
                )

                LazyColumn(modifier = Modifier.weight(1f, fill = false).heightIn(max = 240.dp)) {
                    items(filteredChords, key = { it.symbol }) { def ->
                        ListItem(
                            modifier = Modifier.clickable {
                                onSelectChord(def.symbol, offsetFloat.toInt())
                            },
                            headlineContent = { Text(def.symbol, fontWeight = FontWeight.Bold) },
                            supportingContent = {
                                Text(
                                    "${Strings.get(currentLang, "lyrics_guitar_voicing")}: ${def.guitarFrets} (${def.guitarPositionNote}) • " +
                                        "${Strings.get(currentLang, "lyrics_piano_notes")}: ${def.pianoNotes.joinToString("-")}",
                                    fontSize = 12.sp
                                )
                            }
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.get(currentLang, "close"))
            }
        }
    )
}

@Composable
fun IslamicNasheedStudioTab(
    currentLang: AppLanguage,
    aggregate: LyricsDocumentAggregate?,
    nasheedDocuments: List<LyricsDocumentEntity>,
    customCategories: List<String>,
    onSelectDocument: (String) -> Unit,
    onCreateNasheed: () -> Unit,
    onAddCustomCategory: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onAddSection: (LyricsSectionType) -> Unit,
    onUpdateSectionTranslations: (sectionId: String, translation: String?, transliteration: String?) -> Unit,
    onUpdateLineFields: (sectionId: String, lineId: String, text: String?, translation: String?, transliteration: String?) -> Unit,
    onAddLine: (String) -> Unit,
    onTriggerImportTxt: () -> Unit,
    onGoToExport: () -> Unit
) {
    var newCategoryInput by remember { mutableStateOf("") }
    val allCategories = remember(customCategories) {
        (NasheedCategories.DEFAULTS + customCategories).distinct()
    }
    var selectedCategoryChip by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Explicit Organizational Disclaimer
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Text(
                            text = Strings.get(currentLang, "lyrics_nasheed_title"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = Strings.get(currentLang, "lyrics_nasheed_disclaimer"),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Workspace Quick Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCreateNasheed,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("lyrics_new_nasheed_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "lyrics_new_nasheed"))
                }
                OutlinedButton(onClick = onTriggerImportTxt, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(Strings.get(currentLang, "lyrics_import_txt"))
                }
                OutlinedButton(onClick = onGoToExport, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(Strings.get(currentLang, "lyrics_tab_export"))
                }
            }
        }

        // Nasheed Categories + User-Defined Category Input
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategoryChip == null,
                    onClick = { selectedCategoryChip = null },
                    label = { Text(Strings.get(currentLang, "filter_all")) }
                )
                allCategories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategoryChip == cat,
                        onClick = {
                            selectedCategoryChip = cat
                            if (aggregate != null) onSelectCategory(cat)
                        },
                        label = { Text(cat) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newCategoryInput,
                    onValueChange = { newCategoryInput = it },
                    placeholder = { Text(Strings.get(currentLang, "lyrics_add_custom_category")) },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                Button(
                    onClick = {
                        onAddCustomCategory(newCategoryInput)
                        if (newCategoryInput.isNotBlank() && aggregate != null) {
                            onSelectCategory(newCategoryInput.trim())
                        }
                        newCategoryInput = ""
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(Strings.get(currentLang, "lyrics_add_custom_category"))
                }
            }
        }

        // Nasheed List Switcher
        val filteredNasheeds = nasheedDocuments.filter {
            selectedCategoryChip == null || it.category == selectedCategoryChip
        }
        if (filteredNasheeds.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredNasheeds.forEach { doc ->
                        FilterChip(
                            selected = aggregate?.document?.id == doc.id,
                            onClick = { onSelectDocument(doc.id) },
                            label = { Text("${doc.title} (${doc.language.uppercase()})") }
                        )
                    }
                }
            }
        }

        // Active Nasheed Bilingual / RTL Editor
        if (aggregate != null) {
            val doc = aggregate.document
            val isRtl = LyricsExportEngine.isRtlLanguage(doc.language)
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("bn" to "বাংলা", "ar" to "العربية", "ur" to "اردو", "en" to "English").forEach { (code, label) ->
                                FilterChip(
                                    selected = doc.language.equals(code, ignoreCase = true),
                                    onClick = { onSelectLanguage(code) },
                                    label = { Text(label) }
                                )
                            }
                        }
                        if (isRtl) {
                            AssistChip(
                                onClick = {},
                                label = { Text(Strings.get(currentLang, "lyrics_rtl_active")) },
                                leadingIcon = { Icon(Icons.Default.FormatTextdirectionRToL, contentDescription = null) }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { onAddSection(LyricsSectionType.CHORUS) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("+ Chorus")
                            }
                            OutlinedButton(onClick = { onAddSection(LyricsSectionType.VERSE) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("+ Verse")
                            }
                        }
                    }
                }
            }

            items(aggregate.sections, key = { "nasheed_sec_${it.section.id}" }) { swl ->
                val sec = swl.section
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(sec.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        CompositionLocalProvider(
                            LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                swl.lines.forEach { line ->
                                    OutlinedTextField(
                                        value = line.text,
                                        onValueChange = { onUpdateLineFields(sec.id, line.id, it, null, null) },
                                        label = { Text(doc.language.uppercase()) },
                                        modifier = Modifier.fillMaxWidth(),
                                        maxLines = 3
                                    )
                                    OutlinedTextField(
                                        value = line.transliteration,
                                        onValueChange = { onUpdateLineFields(sec.id, line.id, null, null, it) },
                                        label = { Text(Strings.get(currentLang, "lyrics_transliteration_label")) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = line.translation,
                                        onValueChange = { onUpdateLineFields(sec.id, line.id, null, it, null) },
                                        label = { Text(Strings.get(currentLang, "lyrics_translation_label")) },
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = sec.transliteration,
                            onValueChange = { onUpdateSectionTranslations(sec.id, null, it) },
                            label = { Text("${sec.title} • ${Strings.get(currentLang, "lyrics_transliteration_label")}") },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 2
                        )
                        OutlinedTextField(
                            value = sec.translation,
                            onValueChange = { onUpdateSectionTranslations(sec.id, it, null) },
                            label = { Text("${sec.title} • ${Strings.get(currentLang, "lyrics_translation_label")}") },
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 3
                        )
                        OutlinedButton(onClick = { onAddLine(sec.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(Strings.get(currentLang, "lyrics_add_line"))
                        }
                    }
                }
            }
        }
    }
}
