package com.alaminitbd.onecreatorsoft.ui.audio

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.AudioStudioState
import com.alaminitbd.onecreatorsoft.audio.model.AudioExportConfig
import com.alaminitbd.onecreatorsoft.audio.model.AudioExportFormat
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

@Composable
fun AudioExportScreen(
    currentLang: AppLanguage,
    state: AudioStudioState,
    onDismiss: () -> Unit,
    onStartExport: (AudioExportConfig) -> Unit,
    onCancelExport: () -> Unit,
    onOpenProMastering: (() -> Unit)? = null
) {
    var selectedFormat by remember { mutableStateOf(AudioExportFormat.WAV_PCM) }
    var selectedSampleRate by remember { mutableStateOf(44100) }
    var customFileName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!state.isExporting) onDismiss() },
        containerColor = Color(0xFF131D31),
        title = {
            Text(
                text = if (state.isExporting) "Rendering Audio Mix..." else "Export Master Audio",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (state.isExporting) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LinearProgressIndicator(
                            progress = { state.exportProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFF00E5FF),
                            trackColor = Color(0xFF1E293B)
                        )
                        Text(
                            text = state.exportStatusMessage,
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp
                        )
                        Text(
                            text = "${(state.exportProgress * 100).toInt()}%",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                } else {
                    Text(
                        text = "Choose audio export format and quality:",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )

                    // Format Selection
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Format:", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioExportFormat.values().forEach { fmt ->
                                FilterChip(
                                    selected = selectedFormat == fmt,
                                    onClick = { selectedFormat = fmt },
                                    label = { Text(if (fmt == AudioExportFormat.WAV_PCM) "WAV (Lossless)" else "AAC / M4A") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF00E5FF),
                                        selectedLabelColor = Color.Black
                                    )
                                )
                            }
                        }
                    }

                    // Sample Rate
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Sample Rate:", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(44100 to "44.1 kHz", 48000 to "48.0 kHz").forEach { (sr, label) ->
                                FilterChip(
                                    selected = selectedSampleRate == sr,
                                    onClick = { selectedSampleRate = sr },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFF00E5FF),
                                        selectedLabelColor = Color.Black
                                    )
                                )
                            }
                        }
                    }

                    // Custom File Name
                    OutlinedTextField(
                        value = customFileName,
                        onValueChange = { customFileName = it },
                        label = { Text("Output Filename (Optional)") },
                        placeholder = { Text("e.g. Master_Vocal_Mix") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (onOpenProMastering != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenProMastering()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(Strings.get(currentLang, "mastering_title"), color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (state.errorMessage.isNotBlank()) {
                        Text(state.errorMessage, color = Color(0xFFFF5252), fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            if (!state.isExporting) {
                Button(
                    onClick = {
                        val config = AudioExportConfig(
                            format = selectedFormat,
                            sampleRate = selectedSampleRate,
                            channels = 2,
                            customFileName = customFileName.trim()
                        )
                        onStartExport(config)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
                ) {
                    Text("Start Export", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (state.isExporting) {
                TextButton(onClick = onCancelExport) {
                    Text("Cancel Export", color = Color(0xFFEF4444))
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            }
        }
    )
}
