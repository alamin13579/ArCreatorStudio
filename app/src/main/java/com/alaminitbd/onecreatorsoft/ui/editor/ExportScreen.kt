package com.alaminitbd.onecreatorsoft.ui.editor

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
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
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import java.io.File
import java.util.Locale

@Composable
fun ExportScreen(
    currentLang: AppLanguage,
    state: VideoEditorState,
    parityReport: TimelineParityReport?,
    onConfigChanged: (String, CompressionQualityPreset) -> Unit,
    onDismiss: () -> Unit,
    onStartExport: (String, CompressionQualityPreset) -> Unit,
    onCancelExport: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedResolution by remember { mutableStateOf("1080p") }
    var selectedQuality by remember { mutableStateOf(CompressionQualityPreset.BALANCED) }

    LaunchedEffect(selectedResolution, selectedQuality) {
        onConfigChanged(selectedResolution, selectedQuality)
    }

    val exportedFile = remember(state.lastExportedFilePath) {
        state.lastExportedFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    }

    AlertDialog(
        onDismissRequest = { if (!state.isExporting) onDismiss() },
        containerColor = Color(0xFF131D31),
        title = {
            Text(
                text = when {
                    state.isExporting -> Strings.get(currentLang, "exporting_video_title")
                    exportedFile != null -> Strings.get(currentLang, "export_completed_title")
                    else -> Strings.get(currentLang, "export_video_title")
                },
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    state.isExporting -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            LinearProgressIndicator(
                                progress = { state.exportProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = Color(0xFF38BDF8),
                                trackColor = Color(0xFF1E293B)
                            )
                            Text(state.exportStatusMessage, color = Color(0xFF94A3B8), fontSize = 13.sp)
                            Text(
                                text = "${(state.exportProgress * 100).toInt()}%",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                    }

                    exportedFile != null -> {
                        Surface(
                            color = Color(0xFF0F172A),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF00E676))
                                    Text(exportedFile.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                                Text(
                                    "Size: ${formatMb(exportedFile.length())} • Pipeline: ${state.lastExportPipelineUsed}",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 12.sp
                                )
                                if (state.lastExportParityWarnings.isNotEmpty()) {
                                    state.lastExportParityWarnings.forEach { warn ->
                                        Text("Note: $warn", color = Color(0xFFFFB300), fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val res = AudioShareManager.launchShare(
                                        context = context,
                                        uriString = exportedFile.toURI().toString(),
                                        mimeType = "video/mp4",
                                        subjectTitle = exportedFile.name,
                                        chooserTitle = Strings.get(currentLang, "export_btn_share")
                                    )
                                    if (res is ShareIntentResult.Invalid) {
                                        Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f).testTag("btn_share_exported_video")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Strings.get(currentLang, "export_btn_share"), fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    val res = AudioShareManager.launchOpenWith(
                                        context = context,
                                        uriString = exportedFile.toURI().toString(),
                                        mimeType = "video/mp4"
                                    )
                                    if (res is ShareIntentResult.Invalid) {
                                        Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open", fontSize = 12.sp)
                            }
                        }
                    }

                    else -> {
                        Text(Strings.get(currentLang, "export_resolution_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("480p", "720p", "1080p", "4K").forEach { res ->
                                FilterChip(
                                    selected = selectedResolution == res,
                                    onClick = { selectedResolution = res },
                                    label = { Text(res, fontSize = 11.sp) }
                                )
                            }
                        }

                        Text(Strings.get(currentLang, "export_quality_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CompressionQualityPreset.entries.forEach { preset ->
                                val shortLabel = when (preset) {
                                    CompressionQualityPreset.LOW -> "Low"
                                    CompressionQualityPreset.BALANCED -> "Balanced"
                                    CompressionQualityPreset.HIGH -> "High"
                                }
                                FilterChip(
                                    selected = selectedQuality == preset,
                                    onClick = { selectedQuality = preset },
                                    label = { Text(shortLabel, fontSize = 11.sp) }
                                )
                            }
                        }

                        parityReport?.let { report ->
                            Surface(
                                color = Color(0xFF0F172A),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "Canvas: ${report.targetCanvasWidth}x${report.targetCanvasHeight} (${report.canvasAspectRatio}) • ${state.clips.size} clips",
                                        color = Color.White,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        "Estimated size: ~${formatMb(report.estimatedOutputBytes)} (approx., varies by scene)",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 11.sp
                                    )
                                    report.warnings.forEach { warn ->
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFFB300), modifier = Modifier.size(14.dp))
                                            Text(warn, color = Color(0xFFFFB300), fontSize = 11.sp)
                                        }
                                    }
                                    report.blockingErrors.forEach { err ->
                                        Text(err, color = Color(0xFFFF5252), fontSize = 11.sp)
                                    }
                                }
                            }
                        }

                        if (state.errorMessage.isNotBlank()) {
                            Text(state.errorMessage, color = Color(0xFFFF5252), fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!state.isExporting && exportedFile == null) {
                Button(
                    onClick = { onStartExport(selectedResolution, selectedQuality) },
                    enabled = parityReport?.isValid ?: state.clips.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    modifier = Modifier.testTag("btn_start_video_export")
                ) {
                    Text(Strings.get(currentLang, "start_export"))
                }
            } else if (exportedFile != null) {
                Button(onClick = onDismiss) {
                    Text(Strings.get(currentLang, "close"))
                }
            }
        },
        dismissButton = {
            if (state.isExporting) {
                TextButton(onClick = onCancelExport, modifier = Modifier.testTag("btn_cancel_video_export")) {
                    Text(Strings.get(currentLang, "cancel_export"), color = Color(0xFFEF4444))
                }
            } else if (exportedFile == null) {
                TextButton(onClick = onDismiss) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            }
        }
    )
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
    else "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}
