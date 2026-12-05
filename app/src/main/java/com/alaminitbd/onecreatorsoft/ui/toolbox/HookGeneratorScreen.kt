package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.ai.GeminiAiService
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.services.ClipboardService
import com.alaminitbd.onecreatorsoft.services.NetworkService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HookGeneratorScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit,
    onNavigateToLibrary: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }
    val scriptRepo = remember { ScriptLibraryRepository(database.scriptLibraryDao()) }

    var topic by remember { mutableStateOf("") }
    var audience by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf(HookPlatform.YOUTUBE_SHORTS) }
    var selectedLanguage by remember { mutableStateOf(currentLang) }
    var selectedTone by remember { mutableStateOf(HookTone.CURIOSITY) }
    var selectedStyles by remember {
        mutableStateOf(listOf(HookStyle.QUESTION, HookStyle.CURIOSITY_GAP, HookStyle.DIRECT_BENEFIT))
    }

    var generatedHooks by remember { mutableStateOf<List<GeneratedHookItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun buildRequest(): HookRequest = HookRequest(
        topic = topic,
        audience = audience,
        platform = selectedPlatform,
        language = selectedLanguage,
        tone = selectedTone,
        styles = selectedStyles,
        variationCount = 5
    )

    fun generateOfflineTemplates() {
        val req = buildRequest()
        val validationErr = HookGeneratorEngine.validateRequest(req)
        if (validationErr != null) {
            errorMessage = validationErr
            return
        }
        errorMessage = null
        generatedHooks = HookGeneratorEngine.generateOfflineTemplates(req)
    }

    fun generateWithAi() {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            errorMessage = Strings.get(currentLang, "login_required")
            return
        }
        val req = buildRequest()
        val validationErr = HookGeneratorEngine.validateRequest(req)
        if (validationErr != null) {
            errorMessage = validationErr
            return
        }
        if (!NetworkService.isOnline(context)) {
            errorMessage = Strings.get(currentLang, "hook_offline_fallback_notice")
            generatedHooks = HookGeneratorEngine.generateOfflineTemplates(req)
            return
        }

        isLoading = true
        errorMessage = null
        scope.launch {
            try {
                val prompt = HookGeneratorEngine.buildGeminiPrompt(req)
                val raw = GeminiAiService.generateContent(prompt)
                val parsed = HookGeneratorEngine.parseAiHookResponse(
                    rawText = raw,
                    fallbackStyle = selectedStyles.firstOrNull() ?: HookStyle.QUESTION
                )
                if (parsed.isEmpty()) {
                    errorMessage = Strings.get(currentLang, "hook_ai_empty_error")
                } else {
                    generatedHooks = parsed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = "${Strings.get(currentLang, "hook_ai_error")}: ${e.localizedMessage ?: "Network/quota error"}"
            } finally {
                isLoading = false
            }
        }
    }

    fun saveHooksToLibrary(items: List<GeneratedHookItem>) {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            Toast.makeText(context, Strings.get(currentLang, "login_required"), Toast.LENGTH_SHORT).show()
            return
        }
        if (items.isEmpty()) return
        scope.launch {
            val entity = HookGeneratorEngine.buildLibraryScriptEntity(
                topic = topic,
                platform = selectedPlatform,
                language = selectedLanguage,
                hooks = items
            )
            scriptRepo.saveScript(entity)
            Toast.makeText(context, Strings.get(currentLang, "script_saved_success"), Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(
        containerColor = Color(0xFF090D16),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(Strings.get(currentLang, "hook_generator_title"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(Strings.get(currentLang, "hook_generator_subtitle"), color = Color(0xFF38BDF8), fontSize = 11.sp)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("hook_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = onNavigateToLibrary, modifier = Modifier.testTag("hook_open_library_button")) {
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
            Surface(
                color = Color(0xFF131D31),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = topic,
                        onValueChange = { topic = it },
                        label = { Text(Strings.get(currentLang, "hook_topic_label")) },
                        placeholder = { Text(Strings.get(currentLang, "hook_topic_hint"), color = Color(0xFF64748B)) },
                        minLines = 2,
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hook_topic_input")
                    )

                    OutlinedTextField(
                        value = audience,
                        onValueChange = { audience = it },
                        label = { Text(Strings.get(currentLang, "script_audience_label")) },
                        placeholder = { Text("Beginners, Creators, Developers...", color = Color(0xFF64748B)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(Strings.get(currentLang, "platform_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HookPlatform.values().forEach { plat ->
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
                                selected = selectedLanguage == lang,
                                onClick = { selectedLanguage = lang },
                                label = { Text(lang.nativeName, fontSize = 11.sp) }
                            )
                        }
                    }

                    Text(Strings.get(currentLang, "script_tone_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HookTone.values().forEach { tone ->
                            FilterChip(
                                selected = selectedTone == tone,
                                onClick = { selectedTone = tone },
                                label = { Text(tone.displayName, fontSize = 11.sp) }
                            )
                        }
                    }

                    Text(Strings.get(currentLang, "hook_styles_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HookStyle.values().forEach { style ->
                            val isSel = style in selectedStyles
                            FilterChip(
                                selected = isSel,
                                onClick = {
                                    selectedStyles = if (isSel && selectedStyles.size > 1) {
                                        selectedStyles - style
                                    } else if (!isSel) {
                                        selectedStyles + style
                                    } else {
                                        selectedStyles
                                    }
                                },
                                label = { Text(style.displayName, fontSize = 11.sp) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { generateWithAi() },
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("generate_ai_hooks_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(color = Color(0xFF0F172A), modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(Strings.get(currentLang, "generate_ai_hooks"), color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = { generateOfflineTemplates() },
                            border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("generate_offline_hooks_button")
                        ) {
                            Text(Strings.get(currentLang, "offline_templates"), color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (errorMessage != null) {
                Surface(color = Color(0xFF3B0D12), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(errorMessage!!, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                        if (generatedHooks.isEmpty() && topic.isNotBlank()) {
                            TextButton(onClick = { generateOfflineTemplates() }) {
                                Text(Strings.get(currentLang, "use_offline_templates_instead"), color = Color(0xFF00E5FF), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            if (generatedHooks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${Strings.get(currentLang, "hook_variations_heading")} (${generatedHooks.size})",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            val allText = generatedHooks.joinToString("\n\n") { "${it.index}. ${it.hookText}" }
                            ClipboardService.copyText(context, allText)
                            Toast.makeText(context, Strings.get(currentLang, "copied"), Toast.LENGTH_SHORT).show()
                        }) {
                            Text(Strings.get(currentLang, "copy_all"), color = Color(0xFF38BDF8), fontSize = 12.sp)
                        }
                        TextButton(
                            onClick = { saveHooksToLibrary(generatedHooks) },
                            modifier = Modifier.testTag("save_all_hooks_button")
                        ) {
                            Text(Strings.get(currentLang, "save"), color = Color(0xFF00E676), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                val rtlDir = if (selectedLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                CompositionLocalProvider(LocalLayoutDirection provides rtlDir) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        generatedHooks.forEach { item ->
                            Surface(
                                color = Color(0xFF131D31),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(color = Color(0x2238BDF8), shape = RoundedCornerShape(8.dp)) {
                                            Text(
                                                text = "#${item.index} • ${item.styleLabel}",
                                                color = Color(0xFF38BDF8),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        if (item.isOfflineTemplate) {
                                            Text(
                                                text = Strings.get(currentLang, "offline_template_badge"),
                                                color = Color(0xFFFACC15),
                                                fontSize = 10.sp
                                            )
                                        }
                                    }

                                    Text(
                                        text = item.hookText,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                ClipboardService.copyText(context, item.hookText)
                                                Toast.makeText(context, Strings.get(currentLang, "copied"), Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF00E5FF))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(Strings.get(currentLang, "copy"), color = Color(0xFF00E5FF), fontSize = 11.sp)
                                        }

                                        OutlinedButton(
                                            onClick = { saveHooksToLibrary(listOf(item)) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF00E676))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(Strings.get(currentLang, "save_to_library_button"), color = Color(0xFF00E676), fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
