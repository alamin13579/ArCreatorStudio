package com.alaminitbd.onecreatorsoft.ui.screens

import android.content.Context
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
fun SeoPackageScreen(
    currentLang: AppLanguage,
    context: Context,
    onBack: () -> Unit,
    onCreateThumbnail: (String) -> Unit = {}
) {
    var titleTopic by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf("YouTube") }
    var selectedOutputLang by remember { mutableStateOf(currentLang) }
    var isLoading by remember { mutableStateOf(false) }
    var copyStatus by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    // Real empty states initially - no pre-filled fake data
    var generatedTitles by remember { mutableStateOf(emptyList<String>()) }
    var generatedDescription by remember { mutableStateOf("") }
    var availableTags by remember { mutableStateOf(emptyList<String>()) }
    val selectedTags = remember { mutableStateListOf<String>() }

    var availableHashtags by remember { mutableStateOf(emptyList<String>()) }
    val selectedHashtags = remember { mutableStateListOf<String>() }

    var thumbnailIdeas by remember { mutableStateOf(emptyList<String>()) }

    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val hasResults = generatedTitles.isNotEmpty() || generatedDescription.isNotBlank() || availableTags.isNotEmpty()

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
                    text = Strings.get(currentLang, "seo_package_title"),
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
                        text = "Topic or Video Title",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8)
                    )

                    OutlinedTextField(
                        value = titleTopic,
                        onValueChange = { titleTopic = it },
                        placeholder = { Text("e.g. Mobile Video Editing Tricks 2026", color = Color(0xFF64748B)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Platform selector chips
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("YouTube", "Facebook", "TikTok", "Instagram").forEach { plat ->
                            val isSel = selectedPlatform == plat
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSel) Color(0xFF38BDF8) else Color(0xFF1E293B))
                                    .clickable { selectedPlatform = plat }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = plat,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSel) Color(0xFF0F172A) else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }

                    // Output Language selector chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Output Language", fontSize = 12.sp, color = Color(0xFF94A3B8))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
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
                    }

                    // Generate Button
                    Button(
                        onClick = {
                            if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
                                errorMessage = Strings.get(currentLang, "login_required")
                                return@Button
                            }
                            if (titleTopic.isBlank()) {
                                errorMessage = "Please enter a topic or title first."
                                return@Button
                            }
                            isLoading = true
                            errorMessage = ""
                            copyStatus = ""
                            scope.launch {
                                try {
                                    val prompt = """
Generate a comprehensive SEO Package for platform '$selectedPlatform' on topic '$titleTopic' in output language '${selectedOutputLang.name}'.
Strictly structure your response using these exact section headers:
=== TITLES ===
(List 3 catchy, high-CTR titles)
=== DESCRIPTION ===
(Write a rich, keyword-optimized description paragraph including a call to action)
=== TAGS ===
(List 10-12 comma-separated keywords)
=== HASHTAGS ===
(List 6-8 space-separated hashtags starting with #)
=== THUMBNAIL_IDEAS ===
(List 3 punchy, 3-5 word text ideas to put on the video thumbnail cover)
""".trimIndent()
                                    val result = GeminiAiService.generateContent(prompt)

                                    // Parse sections
                                    var currentSection = ""
                                    val titlesList = mutableListOf<String>()
                                    val descBuilder = StringBuilder()
                                    val tagsList = mutableListOf<String>()
                                    val hashtagsList = mutableListOf<String>()
                                    val thumbList = mutableListOf<String>()

                                    result.lines().forEach { line ->
                                        val trimmed = line.trim()
                                        when {
                                            trimmed.contains("TITLES") -> currentSection = "TITLES"
                                            trimmed.contains("DESCRIPTION") -> currentSection = "DESCRIPTION"
                                            trimmed.contains("TAGS") -> currentSection = "TAGS"
                                            trimmed.contains("HASHTAGS") -> currentSection = "HASHTAGS"
                                            trimmed.contains("THUMBNAIL") -> currentSection = "THUMBNAIL"
                                            trimmed.isNotBlank() && !trimmed.startsWith("===") -> {
                                                when (currentSection) {
                                                    "TITLES" -> {
                                                        val cleanTitle = trimmed.replaceFirst(Regex("^\\d+[.)\\-\\s]+"), "").trim()
                                                        if (cleanTitle.isNotBlank()) titlesList.add(cleanTitle)
                                                    }
                                                    "DESCRIPTION" -> {
                                                        if (descBuilder.isNotEmpty()) descBuilder.append(" ")
                                                        descBuilder.append(trimmed)
                                                    }
                                                    "TAGS" -> {
                                                        val splitTags = trimmed.split(",").map { it.trim().trim('\"', '\'') }.filter { it.isNotBlank() }
                                                        tagsList.addAll(splitTags)
                                                    }
                                                    "HASHTAGS" -> {
                                                        val splitH = trimmed.split(" ").map { it.trim() }.filter { it.startsWith("#") || it.isNotBlank() }
                                                        hashtagsList.addAll(splitH.map { if (it.startsWith("#")) it else "#$it" })
                                                    }
                                                    "THUMBNAIL" -> {
                                                        val cleanThumb = trimmed.replaceFirst(Regex("^\\d+[.)\\-\\s]+"), "").trim()
                                                        if (cleanThumb.isNotBlank()) thumbList.add(cleanThumb)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    generatedTitles = if (titlesList.isNotEmpty()) titlesList else listOf(result.lines().firstOrNull() ?: titleTopic)
                                    generatedDescription = descBuilder.toString()
                                    availableTags = tagsList.distinct()
                                    availableHashtags = hashtagsList.distinct()
                                    thumbnailIdeas = thumbList
                                    selectedTags.clear()
                                    selectedHashtags.clear()
                                } catch (e: Exception) {
                                    errorMessage = e.localizedMessage ?: "Generation failed."
                                } finally {
                                    isLoading = false
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C6FF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color(0xFF0F172A))
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF0F172A))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Strings.get(currentLang, "generate"),
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                            }
                        }
                    }
                }
            }

            if (errorMessage.isNotBlank()) {
                Text(text = errorMessage, color = Color(0xFFFF5252), fontSize = 13.sp)
            }

            // Copyright reminder card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1E293B))
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = "Copyright Notice",
                        tint = Color(0xFFFFD166),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Publish only your own or permitted content. Copyright responsibility belongs to the user.",
                        fontSize = 11.sp,
                        color = Color(0xFFCBD5E1),
                        lineHeight = 15.sp
                    )
                }
            }

            // Empty state if not generated yet
            if (!hasResults && !isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF131D31))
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
                                .background(Color(0x2238BDF8)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.QueryStats,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "No SEO package generated yet",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Enter your video title or topic above and tap Generate to create titles, description, tags, hashtags, and thumbnail ideas.",
                            fontSize = 13.sp,
                            color = Color(0xFF94A3B8),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }

            // Results Section
            if (hasResults) {
                // Optimized Titles Section
                if (generatedTitles.isNotEmpty()) {
                    Text(
                        text = "Optimized Titles",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    generatedTitles.forEachIndexed { idx, titleText ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF131D31))
                                .border(1.dp, Color(0xFF23304B), RoundedCornerShape(16.dp))
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${idx + 1}. $titleText",
                                    fontSize = 14.sp,
                                    color = Color(0xFFE2E8F0),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        ClipboardService.copyText(context, titleText)
                                        copyStatus = "Title #${idx + 1} copied!"
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy Title",
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Thumbnail Ideas Section
                if (thumbnailIdeas.isNotEmpty()) {
                    Text(
                        text = "Thumbnail Text Ideas",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFD166)
                    )
                    thumbnailIdeas.forEachIndexed { idx, idea ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF222B3E))
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "💡 $idea",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFFFD166),
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onCreateThumbnail(idea) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Brush,
                                        contentDescription = Strings.get(currentLang, "tool_thumbnail"),
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        ClipboardService.copyText(context, idea)
                                        copyStatus = "Thumbnail text idea copied!"
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy Idea",
                                        tint = Color(0xFFFFD166),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Description Section
                if (generatedDescription.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Video Description",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        IconButton(
                            onClick = {
                                ClipboardService.copyText(context, generatedDescription)
                                copyStatus = "Description copied!"
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy Description",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF131D31))
                            .border(1.dp, Color(0xFF23304B), RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        Text(
                            text = generatedDescription,
                            fontSize = 13.sp,
                            color = Color(0xFFCBD5E1),
                            lineHeight = 18.sp
                        )
                    }
                }

                // Tags Section
                if (availableTags.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tags (${availableTags.size})",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = {
                                    val tagsToCopy = if (selectedTags.isNotEmpty()) selectedTags else availableTags
                                    ClipboardService.copyText(context, tagsToCopy.joinToString(", "))
                                    copyStatus = "Tags copied!"
                                }
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (selectedTags.isNotEmpty()) "Copy selected (${selectedTags.size})" else "Copy all tags",
                                    fontSize = 12.sp,
                                    color = Color(0xFF38BDF8)
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        availableTags.forEach { tag ->
                            val isSel = tag in selectedTags
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFF00E5FF) else Color(0xFF161F33))
                                    .border(1.dp, if (isSel) Color(0xFF00E5FF) else Color(0xFF23304B), RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (isSel) selectedTags.remove(tag) else selectedTags.add(tag)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = tag,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) Color(0xFF0F172A) else Color(0xFFE2E8F0)
                                )
                            }
                        }
                    }
                }

                // Hashtags Section
                if (availableHashtags.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Trending Hashtags",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        TextButton(
                            onClick = {
                                val hToCopy = if (selectedHashtags.isNotEmpty()) selectedHashtags else availableHashtags
                                ClipboardService.copyText(context, hToCopy.joinToString(" "))
                                copyStatus = "Hashtags copied!"
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color(0xFFA855F7), modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (selectedHashtags.isNotEmpty()) "Copy selected (${selectedHashtags.size})" else "Copy all hashtags",
                                fontSize = 12.sp,
                                color = Color(0xFFA855F7)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        availableHashtags.forEach { htag ->
                            val isSel = htag in selectedHashtags
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFFA855F7) else Color(0xFF161F33))
                                    .border(1.dp, if (isSel) Color(0xFFA855F7) else Color(0xFF23304B), RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (isSel) selectedHashtags.remove(htag) else selectedHashtags.add(htag)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = htag,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) Color.White else Color(0xFFE2E8F0)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Bottom Action Button: Copy All
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .shadow(12.dp, RoundedCornerShape(28.dp), ambientColor = Color(0xFF4361EE), spotColor = Color(0xFF7209B7))
                        .clip(RoundedCornerShape(28.dp))
                        .background(Brush.horizontalGradient(ActionGradient))
                        .clickable {
                            val fullPkg = buildString {
                                appendLine("=== TITLES ===")
                                generatedTitles.forEachIndexed { i, t -> appendLine("${i + 1}. $t") }
                                if (thumbnailIdeas.isNotEmpty()) {
                                    appendLine("\n=== THUMBNAIL IDEAS ===")
                                    thumbnailIdeas.forEachIndexed { i, th -> appendLine("• $th") }
                                }
                                appendLine("\n=== DESCRIPTION ===")
                                appendLine(generatedDescription)
                                appendLine("\n=== TAGS ===")
                                appendLine(availableTags.joinToString(", "))
                                appendLine("\n=== HASHTAGS ===")
                                appendLine(availableHashtags.joinToString(" "))
                            }
                            ClipboardService.copyText(context, fullPkg)
                            copyStatus = "Full SEO Package copied to clipboard!"
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = Strings.get(currentLang, "copy_all"),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            if (copyStatus.isNotBlank()) {
                Text(
                    text = copyStatus,
                    fontSize = 13.sp,
                    color = Color(0xFF00E5FF),
                    fontWeight = FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
