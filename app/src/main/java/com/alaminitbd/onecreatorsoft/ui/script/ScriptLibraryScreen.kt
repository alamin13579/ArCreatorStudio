package com.alaminitbd.onecreatorsoft.ui.script

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptLibraryScreen(
    currentLang: AppLanguage,
    onOpenTeleprompter: (scriptId: String) -> Unit,
    onNavigateToAiWriter: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }
    val repository = remember { ScriptLibraryRepository(database.scriptLibraryDao()) }

    // Ensure default scripts are seeded
    LaunchedEffect(Unit) {
        repository.seedDefaultScriptsIfNeeded()
    }

    val allScripts by repository.allScripts.collectAsState(initial = emptyList())
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var showFavoritesOnly by remember { mutableStateOf(false) }

    var editingScript by remember { mutableStateOf<ScriptLibraryEntity?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }

    // SAF Import Launcher
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = ScriptImportExportUtil.resolveDisplayName(context, uri)
            when (val importResult = ScriptImportExportUtil.importFileDetailed(context, uri, fileName)) {
                is ScriptImportExportUtil.ImportResult.Success -> {
                    coroutineScope.launch {
                        repository.saveScript(importResult.script)
                        Toast.makeText(context, Strings.get(currentLang, "script_import_success"), Toast.LENGTH_SHORT).show()
                    }
                }
                is ScriptImportExportUtil.ImportResult.Failure -> {
                    Toast.makeText(
                        context,
                        "${Strings.get(currentLang, "script_import_failed")}: ${importResult.reason}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val categories = listOf("All", "Gojol", "Nasheed", "Song", "Poetry", "Recitation", "Audio Story", "Podcast", "General Scripts")

    val filteredScripts = allScripts.filter { script ->
        val matchesSearch = script.title.contains(searchQuery, true) || script.content.contains(searchQuery, true) || script.tags.contains(searchQuery, true)
        val matchesCategory = selectedCategory == "All" || script.category.equals(selectedCategory, true)
        val matchesFav = !showFavoritesOnly || script.isFavorite
        matchesSearch && matchesCategory && matchesFav
    }

    Scaffold(
        containerColor = Color(0xFF090D16),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = Strings.get(currentLang, "script_library_title"),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = Strings.get(currentLang, "script_library_subtitle"),
                            fontSize = 11.sp,
                            color = Color(0xFF00E5FF)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToAiWriter) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "AI Script Writer", tint = Color(0xFFFFB300))
                    }
                    IconButton(onClick = { importLauncher.launch(arrayOf("text/plain", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "audio/lrc", "*/*")) }) {
                        Icon(Icons.Default.FileUpload, contentDescription = "Import", tint = Color(0xFF00E676))
                    }
                    IconButton(onClick = {
                        editingScript = ScriptLibraryEntity(title = "New Script", content = "", category = "General Scripts", language = if (currentLang == AppLanguage.BANGLA) "bn" else "en")
                        showEditorDialog = true
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "New Script", tint = Color(0xFF00E5FF))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF090D16))
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search scripts, lyrics, tags...", color = Color(0xFF64748B)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF00E5FF)) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Clear, contentDescription = null, tint = Color.Gray) }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF00E5FF),
                    unfocusedBorderColor = Color(0xFF1E293B),
                    focusedContainerColor = Color(0xFF0F172A),
                    unfocusedContainerColor = Color(0xFF0F172A),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Category Filter Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories) { cat ->
                    val isSelected = selectedCategory == cat
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF00E5FF),
                            selectedLabelColor = Color.Black,
                            containerColor = Color(0xFF0F172A),
                            labelColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = Color(0xFF1E293B),
                            selectedBorderColor = Color(0xFF00E5FF)
                        )
                    )
                }
            }

            // Favorites filter toggle & count
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${filteredScripts.size} Scripts Found",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
                FilterChip(
                    selected = showFavoritesOnly,
                    onClick = { showFavoritesOnly = !showFavoritesOnly },
                    label = { Text("Favorites", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, tint = if (showFavoritesOnly) Color.Yellow else Color.Gray, modifier = Modifier.size(14.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFFFFB300).copy(alpha = 0.2f),
                        selectedLabelColor = Color(0xFFFFB300),
                        containerColor = Color(0xFF0F172A),
                        labelColor = Color.White
                    )
                )
            }

            // Script List
            if (filteredScripts.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Description, contentDescription = null, tint = Color(0xFF334155), modifier = Modifier.size(54.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("No scripts found in library.", color = Color(0xFF94A3B8), fontSize = 14.sp)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredScripts, key = { it.id }) { script ->
                        ScriptItemCard(
                            script = script,
                            onOpenPrompter = { onOpenTeleprompter(script.id) },
                            onEdit = {
                                editingScript = script
                                showEditorDialog = true
                            },
                            onToggleFavorite = {
                                coroutineScope.launch {
                                    repository.setFavorite(script.id, !script.isFavorite)
                                }
                            },
                            onDuplicate = {
                                coroutineScope.launch {
                                    repository.duplicateScript(script)
                                    Toast.makeText(context, "Script duplicated", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onDelete = {
                                coroutineScope.launch {
                                    repository.deleteScript(script)
                                    Toast.makeText(context, "Script deleted", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onExportTxt = {
                                val exported = ScriptImportExportUtil.exportToTxt(context, script)
                                if (exported != null) {
                                    Toast.makeText(context, "Exported to ${exported.name}", Toast.LENGTH_LONG).show()
                                }
                            },
                            onExportPdf = {
                                val exported = ScriptImportExportUtil.exportToPdf(context, script)
                                if (exported != null) {
                                    Toast.makeText(context, "Exported PDF to ${exported.name}", Toast.LENGTH_LONG).show()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showEditorDialog && editingScript != null) {
        ScriptEditorDialog(
            script = editingScript!!,
            onDismiss = { showEditorDialog = false },
            onSave = { updated ->
                coroutineScope.launch {
                    if (allScripts.any { it.id == updated.id }) {
                        repository.updateScript(updated)
                    } else {
                        repository.saveScript(updated)
                    }
                    showEditorDialog = false
                    Toast.makeText(context, "Script saved successfully", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
private fun ScriptItemCard(
    script: ScriptLibraryEntity,
    onOpenPrompter: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onExportTxt: () -> Unit,
    onExportPdf: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Surface(
        color = Color(0xFF0F172A),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFF1E293B)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenPrompter() }
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        color = Color(0xFF00E5FF).copy(alpha = 0.15f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = script.category.uppercase(),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00E5FF),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = script.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = if (script.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Favorite",
                            tint = if (script.isFavorite) Color(0xFFFFB300) else Color.Gray,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Menu", tint = Color.Gray, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Launch Teleprompter") },
                                onClick = { showMenu = false; onOpenPrompter() },
                                leadingIcon = { Icon(Icons.Default.Tv, contentDescription = null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Edit") },
                                onClick = { showMenu = false; onEdit() },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Duplicate") },
                                onClick = { showMenu = false; onDuplicate() },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Export as TXT") },
                                onClick = { showMenu = false; onExportTxt() },
                                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) }
                            )
                            DropdownMenuItem(
                                text = { Text("Export as PDF") },
                                onClick = { showMenu = false; onExportPdf() },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) }
                            )
                            Divider()
                            DropdownMenuItem(
                                text = { Text("Delete", color = Color.Red) },
                                onClick = { showMenu = false; onDelete() },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = script.content,
                fontSize = 12.sp,
                color = Color(0xFF94A3B8),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Lang: ${script.language.uppercase()} • Updated: ${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(script.updatedAt))}",
                    fontSize = 10.sp,
                    color = Color(0xFF64748B)
                )

                Button(
                    onClick = onOpenPrompter,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                    shape = RoundedCornerShape(6.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Prompter", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScriptEditorDialog(
    script: ScriptLibraryEntity,
    onDismiss: () -> Unit,
    onSave: (ScriptLibraryEntity) -> Unit
) {
    var title by remember { mutableStateOf(script.title) }
    var content by remember { mutableStateOf(script.content) }
    var category by remember { mutableStateOf(script.category) }
    var author by remember { mutableStateOf(script.author ?: "") }
    var language by remember { mutableStateOf(script.language) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (script.title == "New Script" && script.content.isEmpty()) "Create New Script" else "Edit Script", color = Color.White) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category (Gojol, Nasheed, Podcast, etc.)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("Author / Reciter (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = language,
                    onValueChange = { language = it },
                    label = { Text("Language Code (bn, en, ar, ur)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Script Full Content / Lyrics") },
                    modifier = Modifier.fillMaxWidth().height(180.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        script.copy(
                            title = title.ifBlank { "Untitled Script" },
                            content = content,
                            category = category.ifBlank { "General Scripts" },
                            author = author.ifBlank { null },
                            language = language.ifBlank { "bn" }
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
            ) {
                Text("Save Script", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = Color.Gray) }
        },
        containerColor = Color(0xFF0F172A)
    )
}
