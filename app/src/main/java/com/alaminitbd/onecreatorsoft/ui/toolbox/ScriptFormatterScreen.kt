package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.alaminitbd.onecreatorsoft.ai.GeminiAiService
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.services.ClipboardService
import com.alaminitbd.onecreatorsoft.services.ExternalIntentService
import com.alaminitbd.onecreatorsoft.services.NetworkService
import com.alaminitbd.onecreatorsoft.ui.script.ScriptImportExportUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptFormatterScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit,
    onNavigateToLibrary: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }
    val scriptRepo = remember { ScriptLibraryRepository(database.scriptLibraryDao()) }
    val savedScripts by scriptRepo.allScripts.collectAsState(initial = emptyList())

    var sourceTitle by remember { mutableStateOf("") }
    var sourceCategory by remember { mutableStateOf("General Scripts") }
    var sourceText by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf(FormatterPlatform.YOUTUBE_SHORTS) }
    var targetLanguage by remember { mutableStateOf(currentLang) }

    var formattedResult by remember { mutableStateOf<FormattedScriptResult?>(null) }
    var activePreviewTab by remember { mutableIntStateOf(0) } // 0 = Formatted, 1 = Original
    var isAiLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showScriptPickerDialog by remember { mutableStateOf(false) }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val imported = withContext(Dispatchers.IO) {
                val name = ScriptImportExportUtil.resolveDisplayName(context, uri)
                ScriptImportExportUtil.importFileDetailed(context, uri, name)
            }
            when (imported) {
                is ScriptImportExportUtil.ImportResult.Success -> {
                    sourceTitle = imported.script.title
                    sourceCategory = imported.script.category
                    sourceText = imported.script.content
                    formattedResult = null
                    errorMessage = null
                }
                is ScriptImportExportUtil.ImportResult.Failure -> {
                    errorMessage = imported.reason
                }
            }
        }
    }

    fun runOfflineFormat() {
        val err = ScriptFormatterEngine.validateSource(sourceText)
        if (err != null) {
            errorMessage = err
            return
        }
        errorMessage = null
        formattedResult = ScriptFormatterEngine.formatOffline(
            sourceScript = sourceText,
            platform = selectedPlatform,
            language = targetLanguage
        )
        activePreviewTab = 0
    }

    fun runAiRewrite() {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            errorMessage = Strings.get(currentLang, "login_required")
            return
        }
        val err = ScriptFormatterEngine.validateSource(sourceText)
        if (err != null) {
            errorMessage = err
            return
        }
        if (!NetworkService.isOnline(context)) {
            errorMessage = Strings.get(currentLang, "formatter_offline_notice")
            formattedResult = ScriptFormatterEngine.formatOffline(sourceText, selectedPlatform, targetLanguage)
            activePreviewTab = 0
            return
        }
        isAiLoading = true
        errorMessage = null
        scope.launch {
            try {
                val prompt = ScriptFormatterEngine.buildAiRewritePrompt(sourceText, selectedPlatform, targetLanguage)
                val response = GeminiAiService.generateContent(prompt).trim()
                if (response.isBlank()) {
                    errorMessage = Strings.get(currentLang, "formatter_ai_empty_error")
                } else {
                    val diff = ScriptFormatterEngine.buildDiff(
                        original = sourceText,
                        formatted = response,
                        appliedChanges = listOf("AI rewritten and structured for ${selectedPlatform.displayName}")
                    )
                    formattedResult = FormattedScriptResult(
                        platform = selectedPlatform,
                        originalText = sourceText,
                        formattedText = response,
                        diff = diff,
                        isAiRewrite = true
                    )
                    activePreviewTab = 0
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = "${Strings.get(currentLang, "formatter_ai_error")}: ${e.localizedMessage ?: "Network/quota error"}"
            } finally {
                isAiLoading = false
            }
        }
    }

    fun saveFormattedCopyToLibrary(result: FormattedScriptResult) {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            Toast.makeText(context, Strings.get(currentLang, "login_required"), Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val newEntity = ScriptFormatterEngine.buildNewFormattedScriptEntity(
                originalTitle = sourceTitle,
                originalCategory = sourceCategory,
                platform = result.platform,
                language = targetLanguage,
                formattedText = result.formattedText
            )
            scriptRepo.saveScript(newEntity)
            Toast.makeText(context, Strings.get(currentLang, "formatter_saved_copy_success"), Toast.LENGTH_SHORT).show()
        }
    }

    fun exportFormattedFile(result: FormattedScriptResult, asPdf: Boolean) {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            Toast.makeText(context, Strings.get(currentLang, "login_required"), Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val exportEntity = ScriptFormatterEngine.buildNewFormattedScriptEntity(
                originalTitle = sourceTitle,
                originalCategory = sourceCategory,
                platform = result.platform,
                language = targetLanguage,
                formattedText = result.formattedText
            )
            val file = withContext(Dispatchers.IO) {
                if (asPdf) ScriptImportExportUtil.exportToPdf(context, exportEntity)
                else ScriptImportExportUtil.exportToTxt(context, exportEntity)
            }
            if (file == null) {
                Toast.makeText(context, Strings.get(currentLang, "export_failed"), Toast.LENGTH_SHORT).show()
                return@launch
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = if (asPdf) "application/pdf" else "text/plain"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ExternalIntentService.shareChooser(
                context = context,
                intent = intent,
                chooserTitle = Strings.get(currentLang, "share")
            )
        }
    }

    Scaffold(
        containerColor = Color(0xFF090D16),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(Strings.get(currentLang, "script_formatter_title"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(Strings.get(currentLang, "script_formatter_subtitle"), color = Color(0xFF38BDF8), fontSize = 11.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("formatter_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToLibrary, modifier = Modifier.testTag("formatter_library_button")) {
                        Icon(Icons.Default.MenuBook, contentDescription = Strings.get(currentLang, "script_library_title"), tint = Color(0xFF00E5FF))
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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Source loader controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showScriptPickerDialog = true },
                    border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("formatter_pick_script_button")
                ) {
                    Icon(Icons.Default.LibraryBooks, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "load_from_library"), color = Color(0xFF38BDF8), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = {
                        importDocumentLauncher.launch(
                            arrayOf(
                                "text/plain",
                                "text/*",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                            )
                        )
                    },
                    border = BorderStroke(1.dp, Color(0xFF818CF8)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("formatter_import_file_button")
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, tint = Color(0xFF818CF8), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "import_txt_docx"), color = Color(0xFF818CF8), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Surface(
                color = Color(0xFF131D31),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = sourceTitle,
                        onValueChange = { sourceTitle = it },
                        label = { Text(Strings.get(currentLang, "script_title_label")) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = sourceText,
                        onValueChange = { sourceText = it },
                        label = { Text(Strings.get(currentLang, "source_script_label")) },
                        placeholder = { Text(Strings.get(currentLang, "source_script_hint"), color = Color(0xFF64748B)) },
                        minLines = 5,
                        maxLines = 9,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("formatter_source_input")
                    )

                    Text(Strings.get(currentLang, "platform_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FormatterPlatform.values().forEach { plat ->
                            FilterChip(
                                selected = selectedPlatform == plat,
                                onClick = { selectedPlatform = plat },
                                label = { Text(plat.displayName, fontSize = 11.sp) }
                            )
                        }
                    }

                    Text(Strings.get(currentLang, "script_language_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppLanguage.values().forEach { lang ->
                            FilterChip(
                                selected = targetLanguage == lang,
                                onClick = { targetLanguage = lang },
                                label = { Text(lang.nativeName, fontSize = 11.sp) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { runOfflineFormat() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("format_offline_button")
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(Strings.get(currentLang, "format_offline"), color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { runAiRewrite() },
                            enabled = !isAiLoading,
                            border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("format_ai_button")
                        ) {
                            if (isAiLoading) {
                                CircularProgressIndicator(color = Color(0xFF38BDF8), modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(Strings.get(currentLang, "ai_rewrite_online"), color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            if (errorMessage != null) {
                Surface(color = Color(0xFF3B0D12), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(errorMessage!!, color = Color(0xFFFCA5A5), fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                }
            }

            formattedResult?.let { result ->
                // Formatting Summary / Diff Card
                Surface(
                    color = Color(0xFF10213A),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E3A5F)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = Strings.get(currentLang, "formatting_diff_summary"),
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "${Strings.get(currentLang, "lines_label")}: ${result.diff.originalLineCount} -> ${result.diff.formattedLineCount}  •  " +
                                "${Strings.get(currentLang, "paragraphs_label")}: ${result.diff.originalParagraphCount} -> ${result.diff.formattedParagraphCount}  •  " +
                                "${Strings.get(currentLang, "words_label")}: ${result.diff.originalWordCount} -> ${result.diff.formattedWordCount}",
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.sp
                        )
                        result.diff.appliedChanges.forEach { change ->
                            Text("• $change", color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                    }
                }

                // Formatted / Original Preview Switcher
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activePreviewTab == 0,
                        onClick = { activePreviewTab = 0 },
                        label = { Text(Strings.get(currentLang, "formatted_preview")) }
                    )
                    FilterChip(
                        selected = activePreviewTab == 1,
                        onClick = { activePreviewTab = 1 },
                        label = { Text(Strings.get(currentLang, "original_preserved_preview")) }
                    )
                }

                val rtlDir = if (targetLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                CompositionLocalProvider(LocalLayoutDirection provides rtlDir) {
                    Surface(
                        color = Color(0xFF131D31),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (activePreviewTab == 0) result.formattedText else result.originalText,
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                // Export / Save as New Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { saveFormattedCopyToLibrary(result) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_formatted_copy_button")
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = Color(0xFF090D16), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(Strings.get(currentLang, "save_as_new_script"), color = Color(0xFF090D16), fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            ClipboardService.copyText(context, result.formattedText)
                            Toast.makeText(context, Strings.get(currentLang, "copied"), Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = Strings.get(currentLang, "copy"), tint = Color(0xFF00E5FF), modifier = Modifier.size(16.dp))
                    }

                    OutlinedButton(
                        onClick = { exportFormattedFile(result, asPdf = false) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("TXT", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { exportFormattedFile(result, asPdf = true) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("PDF", color = Color(0xFF818CF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showScriptPickerDialog) {
        AlertDialog(
            onDismissRequest = { showScriptPickerDialog = false },
            containerColor = Color(0xFF131D31),
            titleContentColor = Color.White,
            title = { Text(Strings.get(currentLang, "pick_library_script_title"), fontWeight = FontWeight.Bold) },
            text = {
                if (savedScripts.isEmpty()) {
                    Text(Strings.get(currentLang, "no_scripts_found"), color = Color(0xFF94A3B8))
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(savedScripts, key = { it.id }) { item: ScriptLibraryEntity ->
                            Surface(
                                color = Color(0xFF0F172A),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        sourceTitle = item.title
                                        sourceCategory = item.category
                                        sourceText = item.content
                                        targetLanguage = AppLanguage.values().firstOrNull {
                                            it.code.equals(item.language, ignoreCase = true)
                                        } ?: currentLang
                                        formattedResult = null
                                        showScriptPickerDialog = false
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(item.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${item.category} • ${item.language.uppercase()}", color = Color(0xFF38BDF8), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showScriptPickerDialog = false }) {
                    Text(Strings.get(currentLang, "close"), color = Color(0xFF38BDF8))
                }
            }
        )
    }
}
