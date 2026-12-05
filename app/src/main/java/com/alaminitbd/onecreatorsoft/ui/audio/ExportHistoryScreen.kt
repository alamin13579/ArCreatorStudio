package com.alaminitbd.onecreatorsoft.ui.audio

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.mastering.AudioShareManager
import com.alaminitbd.onecreatorsoft.audio.mastering.MasteringViewModel
import com.alaminitbd.onecreatorsoft.audio.mastering.ShareIntentResult
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ExportHistoryEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HistoryBg = Color(0xFF090D16)
private val HistoryCard = Color(0xFF0F172A)
private val HistoryBorder = Color(0xFF1E293B)
private val HistoryCyan = Color(0xFF00E5FF)
private val HistoryGreen = Color(0xFF00E676)
private val HistoryAmber = Color(0xFFFFB300)
private val HistoryRed = Color(0xFFFF5252)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportHistoryScreen(
    currentLang: AppLanguage,
    onOpenMasteringForProject: (projectId: String) -> Unit,
    onOpenVideoEditorForProject: (projectId: String) -> Unit = {},
    onOpenVideoCompressor: () -> Unit = {},
    onOpenRecycleBin: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val database = remember { AppDatabase.getDatabase(context) }
    val viewModel = remember { MasteringViewModel(context, "", database) }
    val uiState by viewModel.uiState.collectAsState()
    var inspectingEntry by remember { mutableStateOf<ExportHistoryEntity?>(null) }

    DisposableEffect(viewModel) {
        onDispose { viewModel.stopAudioPlayback() }
    }

    Scaffold(
        containerColor = HistoryBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF131D31)),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("btn_export_history_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
                    }
                },
                title = {
                    Column {
                        Text(Strings.get(currentLang, "export_history_title"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(Strings.get(currentLang, "export_history_subtitle"), color = HistoryCyan, fontSize = 11.sp)
                    }
                },
                actions = {
                    IconButton(onClick = onOpenRecycleBin, modifier = Modifier.testTag("btn_history_to_recycle")) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = Strings.get(currentLang, "recycle_bin_title"), tint = HistoryAmber)
                    }
                }
            )
        }
    ) { padding ->
        if (uiState.exportHistory.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.History, contentDescription = null, tint = HistoryCyan.copy(alpha = 0.7f), modifier = Modifier.size(48.dp))
                    Text(
                        text = Strings.get(currentLang, "export_history_empty"),
                        color = Color(0xFF94A3B8),
                        fontSize = 14.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(uiState.exportHistory, key = { it.id }) { entry ->
                    val isPlayingThis = uiState.playingHistoryId == entry.id
                    val isVideo = entry.mimeType.startsWith("video/")
                    ExportHistoryCard(
                        currentLang = currentLang,
                        entry = entry,
                        isPlaying = isPlayingThis,
                        onPlayToggle = {
                            if (isVideo) {
                                val res = AudioShareManager.launchOpenWith(
                                    context = context,
                                    uriString = entry.fileUri,
                                    mimeType = entry.mimeType
                                )
                                if (res is ShareIntentResult.Invalid) {
                                    Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                viewModel.togglePlayHistoryItem(entry)
                            }
                        },
                        onShare = {
                            val res = AudioShareManager.launchShare(
                                context = context,
                                uriString = entry.fileUri,
                                mimeType = entry.mimeType,
                                subjectTitle = entry.fileName,
                                chooserTitle = Strings.get(currentLang, "export_btn_share")
                            )
                            if (res is ShareIntentResult.Invalid) {
                                Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenExternal = {
                            val res = AudioShareManager.launchOpenWith(
                                context = context,
                                uriString = entry.fileUri,
                                mimeType = entry.mimeType
                            )
                            if (res is ShareIntentResult.Invalid) {
                                Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onShowDetails = { inspectingEntry = entry },
                        onExportAgain = {
                            when {
                                entry.exportFormat == "COMPRESSED_MP4" -> onOpenVideoCompressor()
                                isVideo -> onOpenVideoEditorForProject(entry.projectId)
                                else -> onOpenMasteringForProject(entry.projectId)
                            }
                        },
                        onSoftDelete = { viewModel.softDeleteExportHistory(entry) }
                    )
                }
            }
        }
    }

    inspectingEntry?.let { entry ->
        val isVideo = entry.mimeType.startsWith("video/")
        AlertDialog(
            onDismissRequest = { inspectingEntry = null },
            containerColor = HistoryCard,
            title = { Text(entry.fileName, color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${entry.projectName} • ${entry.versionType}", color = HistoryCyan, fontSize = 12.sp)
                    Text("${entry.exportFormat} (${entry.mimeType})", color = Color.White, fontSize = 12.sp)
                    if (!isVideo) {
                        Text("${entry.sampleRate} Hz • ${entry.bitDepth}-bit • ${if (entry.channelCount == 1) "Mono" else "Stereo"}", color = Color(0xFFCBD5E1), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    } else {
                        Text(formatHistoryVideoSpecs(entry), color = Color(0xFFCBD5E1), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                    if (entry.bitrateKbps > 0) {
                        Text("${entry.bitrateKbps} kbps", color = Color(0xFFCBD5E1), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                    Text("${formatFileSize(entry.fileSize)} • ${String.format(Locale.US, "%.1fs", entry.durationMs / 1000.0)}", color = Color(0xFFCBD5E1), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Text("${entry.destinationType}: ${entry.fileUri}", color = Color(0xFF94A3B8), fontSize = 10.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingEntry = null }) {
                    Text(Strings.get(currentLang, "dialog_close"), color = HistoryCyan)
                }
            }
        )
    }
}

@Composable
private fun ExportHistoryCard(
    currentLang: AppLanguage,
    entry: ExportHistoryEntity,
    isPlaying: Boolean,
    onPlayToggle: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onShowDetails: () -> Unit,
    onExportAgain: () -> Unit,
    onSoftDelete: () -> Unit
) {
    val dateStr = remember(entry.createdAt) {
        SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.getDefault()).format(Date(entry.createdAt))
    }
    Surface(
        color = HistoryCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, HistoryBorder),
        modifier = Modifier.fillMaxWidth().testTag("export_history_${entry.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.fileName,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("${entry.projectName} • $dateStr", color = Color(0xFF94A3B8), fontSize = 11.sp)
                }
                Surface(
                    color = HistoryCyan.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, HistoryCyan.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = entry.exportFormat,
                        color = HistoryCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = if (entry.mimeType.startsWith("video/")) {
                    "${formatHistoryVideoSpecs(entry)} • ${formatFileSize(entry.fileSize)} • ${entry.destinationType}"
                } else {
                    "${entry.sampleRate}Hz • ${entry.bitDepth}-bit • ${if (entry.channelCount == 1) "Mono" else "Stereo"} • ${formatFileSize(entry.fileSize)} • ${entry.destinationType}"
                },
                color = Color(0xFFCBD5E1),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onPlayToggle,
                    colors = ButtonDefaults.buttonColors(containerColor = if (isPlaying) HistoryAmber else HistoryGreen),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag("btn_play_history_${entry.id}")
                ) {
                    Icon(if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isPlaying) Strings.get(currentLang, "export_history_stop") else Strings.get(currentLang, "export_history_play"),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
                OutlinedButton(
                    onClick = onShare,
                    border = BorderStroke(1.dp, HistoryCyan),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag("btn_share_history_${entry.id}")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = HistoryCyan, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(Strings.get(currentLang, "export_history_share"), color = HistoryCyan, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = onOpenExternal,
                    border = BorderStroke(1.dp, HistoryBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(Strings.get(currentLang, "export_history_open"), color = Color.White, fontSize = 11.sp)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onShowDetails) {
                    Text(Strings.get(currentLang, "export_history_details"), color = Color(0xFF94A3B8), fontSize = 11.sp)
                }
                TextButton(onClick = onExportAgain) {
                    Text(Strings.get(currentLang, "export_history_again"), color = HistoryCyan, fontSize = 11.sp)
                }
                TextButton(onClick = onSoftDelete, modifier = Modifier.testTag("btn_recycle_history_${entry.id}")) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = HistoryRed, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(Strings.get(currentLang, "export_history_move_bin"), color = HistoryRed, fontSize = 11.sp)
                }
            }
        }
    }
}

private fun formatHistoryVideoSpecs(entry: ExportHistoryEntity): String {
    val durStr = String.format(Locale.US, "%.1fs", entry.durationMs / 1000.0)
    val parsedRes = try {
        val obj = org.json.JSONObject(entry.masteringConfigJson)
        obj.optString("targetDimensions").ifBlank { obj.optString("resolution") }
    } catch (_: Throwable) {
        ""
    }
    return buildList {
        if (parsedRes.isNotBlank()) add(parsedRes)
        if (entry.bitrateKbps > 0) add("${entry.bitrateKbps}kbps")
        add(durStr)
    }.joinToString(" • ")
}
