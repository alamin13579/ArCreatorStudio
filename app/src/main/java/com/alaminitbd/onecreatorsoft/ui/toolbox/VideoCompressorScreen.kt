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
import com.alaminitbd.onecreatorsoft.ui.editor.CompressionQualityPreset
import com.alaminitbd.onecreatorsoft.ui.editor.ExportResolutionPreset
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoCompressorScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit,
    initialProjectId: String? = null,
    initialAssetId: String? = null
) {
    val context = LocalContext.current
    val db = remember { AppDatabase.getDatabase(context) }
    val viewModel = remember { VideoCompressorViewModel(context.applicationContext, db) }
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
        contract = ActivityResultContracts.CreateDocument("video/mp4")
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("compressor_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
                    }
                },
                title = {
                    Column {
                        Text(Strings.get(currentLang, "video_compressor_title"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(Strings.get(currentLang, "video_compressor_subtitle"), color = Color(0xFF38BDF8), fontSize = 11.sp)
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
            // Source Picker Card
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
                        enabled = !state.isCompressing,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_pick_video_to_compress")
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
                                    enabled = !state.isCompressing,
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
                                    enabled = !state.isCompressing,
                                    label = { Text(asset.displayName.take(18), fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }

            if (state.isInspecting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Color(0xFF38BDF8))
            }

            state.inspection?.let { info ->
                // Source Metadata Card
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(info.displayName, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Source: ${info.orientedWidth}x${info.orientedHeight} • ${info.durationMs / 1000}s • ${formatSize(info.fileSizeBytes)}",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        Text(
                            "Bitrate: ${(info.bitrateBps / 1000).coerceAtLeast(0)} kbps • Audio: ${if (info.hasAudio) "Yes" else "None"}",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                }

                // Compression Options Card
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(Strings.get(currentLang, "target_resolution"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ExportResolutionPreset.ORIGINAL,
                                ExportResolutionPreset.P1080,
                                ExportResolutionPreset.P720,
                                ExportResolutionPreset.P480
                            ).forEach { preset ->
                                FilterChip(
                                    selected = state.resolutionPreset == preset,
                                    onClick = { viewModel.setResolutionPreset(preset) },
                                    enabled = !state.isCompressing,
                                    label = { Text(preset.label, fontSize = 12.sp) }
                                )
                            }
                        }

                        Text(Strings.get(currentLang, "compression_quality"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompressionQualityPreset.entries.forEach { q ->
                                FilterChip(
                                    selected = state.qualityPreset == q,
                                    onClick = { viewModel.setQualityPreset(q) },
                                    enabled = !state.isCompressing,
                                    label = { Text(q.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        if (info.hasAudio) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(Strings.get(currentLang, "remove_audio_track"), color = Color(0xFFCBD5E1), fontSize = 12.sp)
                                Switch(
                                    checked = state.stripAudio,
                                    onCheckedChange = { viewModel.setStripAudio(it) },
                                    enabled = !state.isCompressing
                                )
                            }
                        }

                        Surface(color = Color(0xFF0F172A), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "Output: ${state.targetWidth}x${state.targetHeight} • ~${state.targetBitrateBps / 1000} kbps",
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                                Text(
                                    "Estimated size: ~${formatSize(state.estimatedOutputBytes)} (approx., varies with motion & codec)",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 11.sp
                                )
                            }
                        }

                        if (state.isCompressing) {
                            LinearProgressIndicator(
                                progress = { state.progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = Color(0xFF38BDF8),
                                trackColor = Color(0xFF1E293B)
                            )
                            Text("${state.statusMessage} (${(state.progress * 100).toInt()}%)", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                            OutlinedButton(
                                onClick = { viewModel.cancelCompression() },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_cancel_compress")
                            ) {
                                Text(Strings.get(currentLang, "cancel"), color = Color(0xFFEF4444))
                            }
                        } else {
                            Button(
                                onClick = { viewModel.startCompression() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_start_compress")
                            ) {
                                Icon(Icons.Default.Compress, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(Strings.get(currentLang, "compress_video_action"), fontWeight = FontWeight.Bold)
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
                val srcBytes = state.inspection?.fileSizeBytes ?: 0L
                val savedPct = if (srcBytes > outFile.length() && srcBytes > 0L) {
                    (((srcBytes - outFile.length()) * 100.0) / srcBytes).toInt()
                } else 0
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF00E676)),
                    modifier = Modifier.fillMaxWidth().testTag("compressor_result_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF00E676))
                            Text(outFile.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Text(
                            "Actual Size: ${formatSize(outFile.length())}" + if (savedPct > 0) " ($savedPct% smaller than source)" else "",
                            color = Color(0xFF00E676),
                            fontSize = 12.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val res = AudioShareManager.launchShare(
                                        context = context,
                                        uriString = outFile.toURI().toString(),
                                        mimeType = "video/mp4",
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

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
    else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}
