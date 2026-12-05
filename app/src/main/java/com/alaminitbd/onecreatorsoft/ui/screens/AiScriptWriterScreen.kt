package com.alaminitbd.onecreatorsoft.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.ai.GeminiAiService
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.script.ParsedCue
import com.alaminitbd.onecreatorsoft.ui.script.PerformanceCueParser
import com.alaminitbd.onecreatorsoft.ui.script.PerformanceCueType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiScriptWriterScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit,
    onNavigateToLibrary: () -> Unit,
    onNavigateToTeleprompter: (scriptId: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }
    val repository = remember { ScriptLibraryRepository(database.scriptLibraryDao()) }

    // Configuration Inputs
    var scriptTitle by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Gojol") }
    var selectedLanguageCode by remember {
        mutableStateOf(if (currentLang == AppLanguage.BANGLA) "bn" else if (currentLang == AppLanguage.ARABIC) "ar" else if (currentLang == AppLanguage.URDU) "ur" else "en")
    }
    var topicPrompt by remember { mutableStateOf("") }
    var selectedTone by remember { mutableStateOf("Inspiring & Spiritual") }
    var selectedDuration by remember { mutableStateOf("2 min (~250 words)") }
    var selectedAudience by remember { mutableStateOf("General Listeners") }

    // Editor & Script State
    var scriptTextFieldValue by remember { mutableStateOf(TextFieldValue("")) }
    var isPreviewModeSpokenOnly by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var savedScriptId by remember { mutableStateOf<String?>(null) }
    var showCueExplainer by remember { mutableStateOf(false) }

    val categories = listOf(
        "Gojol" to "Gojol & Nasheed",
        "Podcast" to "Podcast & FM Radio",
        "Audio Story" to "Audio Story",
        "Poetry" to "Poetry & Recitation",
        "Voice-over" to "General Voice-over",
        "Narration" to "Educational Narration",
        "Video Script" to "Video Narration"
    )

    val languages = listOf(
        "bn" to "বাংলা (Bengali)",
        "en" to "English",
        "ar" to "العربية (Arabic)",
        "ur" to "اردو (Urdu)"
    )

    val tones = listOf(
        "Inspiring & Spiritual",
        "Informative & Professional",
        "Dramatic & Emotional",
        "Casual & Conversational",
        "Poetic & Melodic"
    )

    val durations = listOf(
        "1 min (~120 words)",
        "2 min (~250 words)",
        "3 min (~400 words)",
        "5 min (~650 words)"
    )

    val audiences = listOf(
        "General Listeners",
        "Youth & Students",
        "Spiritual Seekers",
        "Professionals",
        "Children & Family"
    )

    // Parse active performance cues
    val activeCues = remember(scriptTextFieldValue.text) {
        PerformanceCueParser.parseCues(scriptTextFieldValue.text)
    }

    val isRtl = selectedLanguageCode == "ar" || selectedLanguageCode == "ur"
    val contentLayoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    fun buildAiPrompt(): String {
        return """
            You are a master studio script writer and vocal director for audio creators, podcasters, singers, voice artists, and poets.
            Write a complete, high-quality, professional script based on the following specifications:

            - Title: ${scriptTitle.ifBlank { "Untitled Project" }}
            - Category: $selectedCategory
            - Target Language Code: $selectedLanguageCode (IMPORTANT: Output the script entirely in this target language: if 'bn' write authentic Bengali, if 'ar' write in Arabic, if 'ur' write in Urdu, if 'en' write in English).
            - Topic / Premise: ${topicPrompt.ifBlank { "A heartfelt, inspiring production about dedication, growth, and hope." }}
            - Tone: $selectedTone
            - Target Duration: $selectedDuration
            - Target Audience: $selectedAudience

            CRITICAL VOCAL PERFORMANCE REQUIREMENT:
            Embed vocal performance cues within brackets [CUE] directly inside the script to guide the artist's vocal delivery and breathing during recording:
            Use ONLY these exact structured tags where artistically appropriate:
            [SOFT TONE] - For gentle, intimate, whispered, or contemplative lines.
            [HIGH PITCH] - For vocal crescendos, peak emotion, or chorus energy.
            [LOW PITCH] - For grounding thoughts, solemn statements, or chest voice.
            [PAUSE] - For 1.5 to 2-second dramatic silences or stanza breaks.
            [PAUSE FOR BREATH] - For natural, smooth inhalations without rushing.
            [EMPHASIS] - For punch words, slogans, core rhymes, or vital phrases.
            [SLOW DELIVERY] - For reflective, impactful lines that need lingering weight.
            [NORMAL DELIVERY] - To reset tempo back to baseline cadence.

            Instructions:
            1. Integrate performance cues naturally before or between phrases.
            2. Preserve authentic poetic meters, rhyme schemes, or journalistic flow according to the chosen category.
            3. Do NOT output markdown code fences or conversational greetings; output only the clean script with embedded bracketed cues ready for studio performance.
        """.trimIndent()
    }

    fun handleGenerateScript() {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            errorMessage = Strings.get(currentLang, "login_required")
            return
        }
        if (topicPrompt.isBlank() && scriptTitle.isBlank()) {
            errorMessage = "Please enter a script topic or title first."
            return
        }
        isLoading = true
        errorMessage = null
        savedScriptId = null

        scope.launch {
            try {
                val prompt = buildAiPrompt()
                val result = GeminiAiService.generateContent(prompt)
                scriptTextFieldValue = TextFieldValue(
                    text = result.trim(),
                    selection = TextRange(result.trim().length)
                )
                if (scriptTitle.isBlank()) {
                    scriptTitle = when (selectedCategory) {
                        "Gojol" -> "New Nasheed Script"
                        "Podcast" -> "New Podcast Episode"
                        "Poetry" -> "New Poetry Recitation"
                        else -> "Studio Script ${System.currentTimeMillis() % 1000}"
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = "AI generation unavailable: ${e.localizedMessage ?: "Network or service error"}. You can compose or paste your script manually."
            } finally {
                isLoading = false
            }
        }
    }

    fun insertCue(cueType: PerformanceCueType) {
        val currentText = scriptTextFieldValue.text
        val selection = scriptTextFieldValue.selection
        val cursor = selection.start.coerceIn(0, currentText.length)
        val newText = PerformanceCueParser.insertCueAt(currentText, cueType, cursor)
        val newCursor = cursor + cueType.tag.length + 1
        scriptTextFieldValue = TextFieldValue(
            text = newText,
            selection = TextRange(newCursor.coerceAtMost(newText.length))
        )
    }

    fun saveScriptToLibrary() {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            Toast.makeText(context, Strings.get(currentLang, "login_required"), Toast.LENGTH_SHORT).show()
            return
        }
        if (scriptTextFieldValue.text.isBlank()) {
            Toast.makeText(context, "Script content is empty.", Toast.LENGTH_SHORT).show()
            return
        }
        val title = scriptTitle.ifBlank { "AI Script ${selectedCategory}" }
        val cuesMetadata = PerformanceCueParser.serializeCuesToMetadata(scriptTextFieldValue.text)
        val newId = UUID.randomUUID().toString()

        scope.launch {
            val entity = ScriptLibraryEntity(
                id = newId,
                title = title,
                content = scriptTextFieldValue.text,
                category = selectedCategory,
                language = selectedLanguageCode,
                description = "AI Script Writer • $selectedTone • $selectedDuration",
                chapterInfo = cuesMetadata,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            repository.saveScript(entity)
            savedScriptId = newId
            Toast.makeText(context, Strings.get(currentLang, "script_saved_success"), Toast.LENGTH_LONG).show()
        }
    }

    fun copySpokenTextToClipboard() {
        val spoken = PerformanceCueParser.extractSpokenText(scriptTextFieldValue.text)
        if (spoken.isBlank()) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Spoken Script", spoken)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, Strings.get(currentLang, "spoken_text_copied"), Toast.LENGTH_SHORT).show()
    }

    Scaffold(
        containerColor = Color(0xFF090D16),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = Strings.get(currentLang, "ai_script_writer_title"),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = Strings.get(currentLang, "ai_script_writer_subtitle"),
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
                    IconButton(onClick = onNavigateToLibrary) {
                        Icon(Icons.Default.MenuBook, contentDescription = "Library", tint = Color(0xFF00E5FF))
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Configuration Form
            Surface(
                color = Color(0xFF0F172A),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = Strings.get(currentLang, "script_setup_heading"),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )

                    // Title
                    OutlinedTextField(
                        value = scriptTitle,
                        onValueChange = { scriptTitle = it },
                        label = { Text(Strings.get(currentLang, "script_title_label"), color = Color(0xFF94A3B8)) },
                        placeholder = { Text("e.g., ওগো প্রিয় নবীজি, Tech Pulse Episode 1", color = Color(0xFF64748B)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0xFF334155)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Category Chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(Strings.get(currentLang, "script_category_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categories.forEach { (catKey, label) ->
                                val isSelected = selectedCategory == catKey
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedCategory = catKey },
                                    label = { Text(label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF00E5FF),
                                        selectedLabelColor = Color.Black,
                                        containerColor = Color(0xFF1E293B),
                                        labelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    // Language Selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(Strings.get(currentLang, "script_language_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            languages.forEach { (langCode, label) ->
                                val isSelected = selectedLanguageCode == langCode
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedLanguageCode = langCode },
                                    label = { Text(label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF00E676),
                                        selectedLabelColor = Color.Black,
                                        containerColor = Color(0xFF1E293B),
                                        labelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    // Tone & Delivery Style
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(Strings.get(currentLang, "script_tone_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tones.forEach { tone ->
                                val isSelected = selectedTone == tone
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedTone = tone },
                                    label = { Text(tone, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFFA855F7),
                                        selectedLabelColor = Color.White,
                                        containerColor = Color(0xFF1E293B),
                                        labelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    // Duration and Audience row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(Strings.get(currentLang, "script_duration_label"), color = Color(0xFF94A3B8), fontSize = 11.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                color = Color(0xFF1E293B),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val nextIdx = (durations.indexOf(selectedDuration) + 1) % durations.size
                                    selectedDuration = durations[nextIdx]
                                }
                            ) {
                                Text(
                                    text = selectedDuration,
                                    color = Color(0xFF00E5FF),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(Strings.get(currentLang, "script_audience_label"), color = Color(0xFF94A3B8), fontSize = 11.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                color = Color(0xFF1E293B),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    val nextIdx = (audiences.indexOf(selectedAudience) + 1) % audiences.size
                                    selectedAudience = audiences[nextIdx]
                                }
                            ) {
                                Text(
                                    text = selectedAudience,
                                    color = Color(0xFF00E676),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    // Topic Prompt Input
                    OutlinedTextField(
                        value = topicPrompt,
                        onValueChange = { topicPrompt = it },
                        label = { Text(Strings.get(currentLang, "script_topic_label"), color = Color(0xFF94A3B8)) },
                        placeholder = { Text(Strings.get(currentLang, "script_topic_hint"), color = Color(0xFF64748B), fontSize = 12.sp) },
                        minLines = 3,
                        maxLines = 6,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0xFF334155)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Generate Button
                    Button(
                        onClick = { handleGenerateScript() },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(Strings.get(currentLang, "generating_script"), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.Black)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(Strings.get(currentLang, "generate_script_button"), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }

                    if (errorMessage != null) {
                        Surface(
                            color = Color(0xFF450A0A),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage!!,
                                color = Color(0xFFFCA5A5),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            // Section 2: Performance Cue Insertion Toolbar
            Surface(
                color = Color(0xFF0F172A),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Mic, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Strings.get(currentLang, "performance_cues_bar"),
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = Color(0xFF1E293B),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "${activeCues.size} " + Strings.get(currentLang, "cues_active_badge"),
                                    color = Color(0xFF00E5FF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            IconButton(
                                onClick = { showCueExplainer = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("cue_explainer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HelpOutline,
                                    contentDescription = Strings.get(currentLang, "cue_guide_title"),
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = Strings.get(currentLang, "insert_cue_hint"),
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )

                    // Quick Cue Insertion Chips
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PerformanceCueType.entries.forEach { cueType ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color(cueType.colorHex).copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, Color(cueType.colorHex)),
                                modifier = Modifier.clickable { insertCue(cueType) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(cueType.colorHex))
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = cueType.tag,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 3: Script Workspace & Spoken Preview
            Surface(
                color = Color(0xFF0F172A),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // View Mode Switcher
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isPreviewModeSpokenOnly) Strings.get(currentLang, "spoken_text_preview") else Strings.get(currentLang, "script_editor_with_cues"),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !isPreviewModeSpokenOnly,
                                onClick = { isPreviewModeSpokenOnly = false },
                                label = { Text(Strings.get(currentLang, "with_cues_tab"), fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF00E5FF),
                                    selectedLabelColor = Color.Black,
                                    containerColor = Color(0xFF1E293B),
                                    labelColor = Color.White
                                )
                            )
                            FilterChip(
                                selected = isPreviewModeSpokenOnly,
                                onClick = { isPreviewModeSpokenOnly = true },
                                label = { Text(Strings.get(currentLang, "spoken_only_tab"), fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF00E676),
                                    selectedLabelColor = Color.Black,
                                    containerColor = Color(0xFF1E293B),
                                    labelColor = Color.White
                                )
                            )
                        }
                    }

                    // Content Editor / Viewer
                    CompositionLocalProvider(LocalLayoutDirection provides contentLayoutDirection) {
                        if (isPreviewModeSpokenOnly) {
                            // Spoken Only Reader View
                            val spokenText = remember(scriptTextFieldValue.text) {
                                PerformanceCueParser.extractSpokenText(scriptTextFieldValue.text)
                            }
                            Surface(
                                color = Color(0xFF090D16),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 360.dp)
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = spokenText.ifBlank { "No spoken text yet. Generate or type a script above." },
                                        color = if (spokenText.isBlank()) Color(0xFF64748B) else Color(0xFFE2E8F0),
                                        fontSize = 14.sp,
                                        lineHeight = 22.sp,
                                        modifier = Modifier.padding(14.dp).verticalScroll(rememberScrollState())
                                    )
                                }
                            }
                        } else {
                            // Full Editable Script with Performance Cues
                            OutlinedTextField(
                                value = scriptTextFieldValue,
                                onValueChange = { scriptTextFieldValue = it },
                                placeholder = {
                                    Text(
                                        "Script content with performance cues will appear here...\n\nExample:\n[SOFT TONE] Salam to everyone,\n[PAUSE FOR BREATH]\n[HIGH PITCH] Welcome to our studio recording!\n[NORMAL DELIVERY]",
                                        color = Color(0xFF475569),
                                        fontSize = 13.sp
                                    )
                                },
                                minLines = 8,
                                maxLines = 16,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFF00E5FF),
                                    unfocusedBorderColor = Color(0xFF334155),
                                    focusedContainerColor = Color(0xFF090D16),
                                    unfocusedContainerColor = Color(0xFF090D16)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Action Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { saveScriptToLibrary() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(44.dp)
                        ) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(Strings.get(currentLang, "save_to_library_button"), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { copySpokenTextToClipboard() },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00E5FF)),
                            border = BorderStroke(1.dp, Color(0xFF00E5FF)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(44.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(Strings.get(currentLang, "copy_spoken_button"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // If successfully saved, display Prompter launch button
                    if (savedScriptId != null) {
                        Surface(
                            color = Color(0xFF064E3B),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF00E676), modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(Strings.get(currentLang, "saved_to_library_badge"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { onNavigateToTeleprompter(savedScriptId!!) },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(Strings.get(currentLang, "open_in_prompter"), color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCueExplainer) {
        AlertDialog(
            onDismissRequest = { showCueExplainer = false },
            containerColor = Color(0xFF0F172A),
            icon = {
                Icon(
                    imageVector = Icons.Default.RecordVoiceOver,
                    contentDescription = null,
                    tint = Color(0xFF00E5FF)
                )
            },
            title = {
                Text(
                    text = Strings.get(currentLang, "cue_guide_title"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = Strings.get(currentLang, "cue_guide_desc"),
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                    PerformanceCueType.entries.forEach { cue ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E293B))
                                .padding(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 4.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(cue.colorHex))
                            )
                            Column {
                                Text(
                                    text = "${cue.tag} • ${cue.displayName}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = cue.description,
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCueExplainer = false }) {
                    Text(Strings.get(currentLang, "close"), color = Color(0xFF00E5FF))
                }
            }
        )
    }
}

