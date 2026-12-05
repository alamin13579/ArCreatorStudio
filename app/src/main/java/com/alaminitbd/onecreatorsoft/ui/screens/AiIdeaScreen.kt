package com.alaminitbd.onecreatorsoft.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.ai.GeminiAiService
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.services.ClipboardService
import com.alaminitbd.onecreatorsoft.ui.theme.ActionGradient
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiIdeaScreen(
    currentLang: AppLanguage,
    context: Context,
    onBack: () -> Unit,
    onSaveScript: (String, String) -> Unit
) {
    var topic by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf("YouTube") }
    var selectedTone by remember { mutableStateOf("Energetic") }
    var selectedLength by remember { mutableStateOf("Medium") } // Short, Medium, Long
    var selectedOutputLang by remember { mutableStateOf(currentLang) }

    var outputResult by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var copyStatus by remember { mutableStateOf("") }
    var dailyGenerations by remember { mutableStateOf(0) }
    var isSavedToLibrary by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val lengthOptions = listOf(
        "Short" to "Short (1 min)",
        "Medium" to "Medium (3-5 min)",
        "Long" to "Long (8-10 min)"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Strings.get(currentLang, "ai_idea_title"),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            // Input Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF131D31))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Script Topic or Idea",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8)
                    )

                    OutlinedTextField(
                        value = topic,
                        onValueChange = { topic = it },
                        placeholder = { Text("e.g. 5 Productivity Hacks for Creators", color = Color(0xFF64748B)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Platform selector
                    Text("Platform", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("YouTube", "Facebook", "TikTok", "Reels").forEach { plat ->
                            val isSel = selectedPlatform == plat
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFF38BDF8) else Color(0xFF1E293B))
                                    .clickable { selectedPlatform = plat }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = plat,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) Color(0xFF0F172A) else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }

                    // Length selector (Short, Medium, Long)
                    Text("Script Length", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        lengthOptions.forEach { (key, label) ->
                            val isSel = selectedLength == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFFFFB703) else Color(0xFF1E293B))
                                    .clickable { selectedLength = key }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) Color(0xFF0F172A) else Color(0xFFE2E8F0)
                                )
                            }
                        }
                    }

                    // Output Language selector
                    Text("Output Language", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppLanguage.values().forEach { lang ->
                            val isSel = selectedOutputLang == lang
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFFA855F7) else Color(0xFF1E293B))
                                    .clickable { selectedOutputLang = lang }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = lang.nativeName,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) Color.White else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }

                    // Generate Button
                    Button(
                        onClick = {
                            if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
                                errorMessage = Strings.get(currentLang, "login_required")
                                return@Button
                            }
                            if (topic.isBlank()) {
                                errorMessage = "Please enter a topic or idea first."
                                return@Button
                            }
                            if (dailyGenerations >= 30) {
                                errorMessage = Strings.get(currentLang, "daily_limit")
                                return@Button
                            }
                            isLoading = true
                            errorMessage = ""
                            copyStatus = ""
                            isSavedToLibrary = false
                            scope.launch {
                                try {
                                    val prompt = """
Generate a high-converting creator script and viral angles for:
Topic: '$topic'
Platform: '$selectedPlatform'
Length: '$selectedLength'
Tone: '$selectedTone'
Output Language: '${selectedOutputLang.name}'

Format strictly:
1. Viral Hook (First 3-5 seconds)
2. Core Story / Key Points (Well-paced, structured)
3. Strong Call to Action (Engagement & Subscribe)
""".trimIndent()
                                    val res = GeminiAiService.generateContent(prompt)
                                    outputResult = res
                                    dailyGenerations++
                                } catch (e: Exception) {
                                    errorMessage = e.localizedMessage ?: "AI generation failed."
                                } finally {
                                    isLoading = false
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C6FF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color(0xFF0F172A))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Writing with AI...", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF0F172A))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Generate Script",
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A),
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }

            // Error display
            if (errorMessage.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0x33EF4444))
                        .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFEF4444))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(text = errorMessage, color = Color.White, fontSize = 13.sp)
                    }
                }
            }

            // Generated Output Result Card
            if (outputResult.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF131D31))
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(20.dp))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Generated Script",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )

                            Row {
                                IconButton(onClick = {
                                    ClipboardService.copyText(context, outputResult)
                                    copyStatus = "Script copied to clipboard!"
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy",
                                        tint = Color(0xFF38BDF8)
                                    )
                                }

                                IconButton(onClick = {
                                    onSaveScript(topic, outputResult)
                                    isSavedToLibrary = true
                                    Toast.makeText(context, Strings.get(currentLang, "saved"), Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(
                                        imageVector = if (isSavedToLibrary) Icons.Default.BookmarkAdded else Icons.Default.BookmarkAdd,
                                        contentDescription = "Save to Library",
                                        tint = if (isSavedToLibrary) Color(0xFF00E676) else Color(0xFFFFD166)
                                    )
                                }
                            }
                        }

                        Divider(color = Color(0xFF1E293B))

                        Text(
                            text = outputResult,
                            fontSize = 14.sp,
                            color = Color(0xFFE2E8F0),
                            lineHeight = 22.sp
                        )
                    }
                }

                // Action Buttons: Copy All, Save to Script Library, Report
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            ClipboardService.copyText(context, outputResult)
                            copyStatus = "Full Script copied!"
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy All", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            onSaveScript(topic, outputResult)
                            isSavedToLibrary = true
                            Toast.makeText(context, "Saved to Script Library!", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA855F7)),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.MenuBook, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isSavedToLibrary) "Saved" else "Save Library", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            Toast.makeText(context, "Thank you. Content flagged for review.", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = "Report", modifier = Modifier.size(16.dp))
                    }
                }

                if (copyStatus.isNotBlank()) {
                    Text(
                        text = copyStatus,
                        fontSize = 13.sp,
                        color = Color(0xFF00E5FF),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else if (!isLoading) {
                // Clean empty state
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF131D31))
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(20.dp))
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Color(0x22F59E0B)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Lightbulb,
                                contentDescription = null,
                                tint = Color(0xFFFFD166),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "AI Idea & Script Generator",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Enter a topic, choose length and language, then tap Generate to get viral hooks and complete video scripts.",
                            fontSize = 13.sp,
                            color = Color(0xFF94A3B8),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
