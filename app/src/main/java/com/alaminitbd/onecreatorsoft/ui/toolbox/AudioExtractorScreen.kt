package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.mastering.AudioShareManager
import com.alaminitbd.onecreatorsoft.audio.mastering.ShareIntentResult
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioExtractorScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit,
    initialProjectId: String? = null,
    initialAssetId: String? = null
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getDatabase(context) }
    val viewModel = remember { AudioExtractorViewModel(context.applicationContext, db) }
    LaunchedEffect(initialProjectId, initialAssetId) {
        if (!initialProjectId.isNullOrBlank() || !initialAssetId.isNullOrBlank()) {
            viewModel.preselectAsset(initialProjectId, initialAssetId)
        }
    }
    val state by viewModel.state.collectAsState()
    val projects by viewModel.activeProjects.collectAsState()
    val projectVideos by viewModel.projectVideoAssets.collectAsState()

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.selectVideoUri(uri)
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/mp4")
    ) { uri: Uri? ->
        if (uri != null) {
            val ok = viewModel.saveCopyToUri(uri)
            Toast.makeText(
                context,
                if (ok) Strings.get(currentLang, "saved_successfully") else Strings.get(currentLang, "save_failed"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Scaffold(
        containerColor = BackgroundDark,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF131D31)),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("extractor_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
                    }
                },
                title = {
                    Column {
                        Text(Strings.get(currentLang, "audio_extractor_title"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(Strings.get(currentLang, "audio_extractor_subtitle"), color = Color(0xFF00E676), fontSize = 11.sp)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(Strings.get(currentLang, "select_source_video"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Button(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        enabled = !state.isExtracting,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_pick_video_for_audio")
                    ) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(Strings.get(currentLang, "pick_device_video"))
                    }

                    if (projects.isNotEmpty()) {
                        Text(Strings.get(currentLang, "project_target_label"), color = Color(0xFF94A3B8), fontSize = 11.sp)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            projects.forEach { proj ->
                                FilterChip(
                                    selected = state.selectedProjectId == proj.id,
                                    onClick = { viewModel.selectProject(proj.id) },
                                    enabled = !state.isExtracting,
                                    label = { Text(proj.name, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    if (projectVideos.isNotEmpty()) {
                        Text(Strings.get(currentLang, "or_pick_project_video"), color = Color(0xFF94A3B8), fontSize = 11.sp)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            projectVideos.forEach { asset ->
                                FilterChip(
                                    selected = state.selectedUriString == asset.localUri,
                                    onClick = { viewModel.selectProjectVideoAsset(asset) },
                                    enabled = !state.isExtracting,
                                    label = { Text(asset.displayName.take(18), fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }

            if (state.isInspecting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Color(0xFF00E676))
            }

            state.inspection?.let { info ->
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(info.displayName, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Duration: ${info.durationMs / 1000}s • Audio Track: ${if (info.hasAudio) (info.audioMime ?: "Detected") else "Missing"}",
                            color = if (info.hasAudio) Color(0xFF00E676) else Color(0xFFFF5252),
                            fontSize = 12.sp
                        )
                        if (info.hasAudio) {
                            Text(
                                "${info.audioSampleRate.takeIf { it > 0 } ?: 44100} Hz • ${if (info.audioChannelCount == 1) "Mono" else "Stereo"}",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                if (info.hasAudio) {
                    Surface(
                        color = Color(0xFF131D31),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Output Format: AAC (.m4a)", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("MP3 encoding is unavailable on stock Android MediaCodec; exporting verified AAC (.m4a).", color = Color(0xFF94A3B8), fontSize = 11.sp)

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(128, 192, 256).forEach { kbps ->
                                    FilterChip(
                                        selected = state.bitrateKbps == kbps,
                                        onClick = { viewModel.setBitrateKbps(kbps) },
                                        enabled = !state.isExtracting,
                                        label = { Text("$kbps kbps", fontSize = 12.sp) }
                                    )
                                }
                            }

                            Text(
                                "Estimated M4A size: ~${formatAudioSize(state.estimatedOutputBytes)}",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp
                            )

                            if (state.isExtracting) {
                                LinearProgressIndicator(
                                    progress = { state.progress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color(0xFF00E676),
                                    trackColor = Color(0xFF1E293B)
                                )
                                Text("${state.statusMessage} (${(state.progress * 100).toInt()}%)", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                                OutlinedButton(
                                    onClick = { viewModel.cancelExtraction() },
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFFEF4444))
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.startExtraction() },
                                    enabled = state.aacSupported,
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_start_extract_audio")
                                ) {
                                    Icon(Icons.Default.Audiotrack, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(Strings.get(currentLang, "extract_audio_action"), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            if (state.errorMessage.isNotBlank()) {
                Surface(color = Color(0x33EF4444), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(state.errorMessage, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                }
            }

            state.outputFile?.let { outFile ->
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF00E676)),
                    modifier = Modifier.fillMaxWidth().testTag("extractor_result_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF00E676))
                            Text(outFile.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Text(
                            "Saved to project Audio Studio & Export History (${formatAudioSize(outFile.length())})",
                            color = Color(0xFF00E676),
                            fontSize = 12.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val res = AudioShareManager.launchShare(
                                        context = context,
                                        uriString = outFile.toURI().toString(),
                                        mimeType = "audio/mp4",
                                        subjectTitle = outFile.name,
                                        chooserTitle = Strings.get(currentLang, "export_btn_share")
                                    )
                                    if (res is ShareIntentResult.Invalid) {
                                        Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Strings.get(currentLang, "export_btn_share"), fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { saveDocumentLauncher.launch(outFile.name) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Strings.get(currentLang, "save_as"), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatAudioSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
    else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}
