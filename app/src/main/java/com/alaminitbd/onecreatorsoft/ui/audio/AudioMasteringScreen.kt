package com.alaminitbd.onecreatorsoft.ui.audio

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.mastering.*
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

private val ScreenBg = Color(0xFF090D16)
private val CardBg = Color(0xFF0F172A)
private val CardBorder = Color(0xFF1E293B)
private val NeonCyan = Color(0xFF00E5FF)
private val NeonGreen = Color(0xFF00E676)
private val NeonAmber = Color(0xFFFFB300)
private val NeonRed = Color(0xFFFF5252)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioMasteringScreen(
    currentLang: AppLanguage,
    projectId: String,
    onOpenExportHistory: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val database = remember { AppDatabase.getDatabase(context) }
    val viewModel = remember(projectId) { MasteringViewModel(context, projectId, database) }
    val uiState by viewModel.uiState.collectAsState()

    val safCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.startExport(ExportDestinationType.SAF_URI, uri)
        }
    }

    DisposableEffect(viewModel) {
        onDispose { viewModel.stopAudioPlayback() }
    }

    Scaffold(
        containerColor = ScreenBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF131D31)),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("btn_mastering_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
                    }
                },
                title = {
                    Column {
                        Text(Strings.get(currentLang, "mastering_title"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(uiState.projectName, color = NeonCyan, fontSize = 11.sp)
                    }
                },
                actions = {
                    IconButton(onClick = onOpenExportHistory, modifier = Modifier.testTag("btn_nav_export_history")) {
                        Icon(Icons.Default.History, contentDescription = Strings.get(currentLang, "export_history_title"), tint = NeonCyan)
                    }
                    IconButton(onClick = onOpenRecycleBin, modifier = Modifier.testTag("btn_nav_recycle_bin")) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = Strings.get(currentLang, "recycle_bin_title"), tint = NeonAmber)
                    }
                }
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
            // 1. Source Version Lineage
            SourceVersionSelectorCard(
                currentLang = currentLang,
                sources = uiState.sources,
                selectedSource = uiState.selectedSource,
                onSelectSource = { viewModel.selectSource(it) }
            )

            // 2. Editable Presets & Mastering Chain
            MasteringPresetsAndChainCard(
                currentLang = currentLang,
                builtInPresets = uiState.builtInPresets,
                customPresets = uiState.customPresets,
                config = uiState.config,
                onApplyPreset = { viewModel.applyPreset(it) },
                onSaveCustomPreset = { viewModel.saveCustomPreset(it) },
                onDeleteCustomPreset = { viewModel.deleteCustomPreset(it) },
                onUpdateConfig = { viewModel.updateConfig(it) },
                onReset = { viewModel.resetToConservativeDefault() }
            )

            // 3. Single-Player A/B Audition + Honest Metering
            MasteringAuditionAndMeterCard(
                currentLang = currentLang,
                uiState = uiState,
                onRenderPreview = { viewModel.renderPreview() },
                onSelectMode = { viewModel.setPreviewMode(it) },
                onTogglePlay = { viewModel.togglePreviewPlayback() }
            )

            // 4. Validated Export Settings Card
            ExportSettingsAndProgressCard(
                currentLang = currentLang,
                uiState = uiState,
                onUpdateConfig = { viewModel.updateConfig(it) },
                onSelectDestination = { viewModel.setDestinationType(it) },
                onStartExport = {
                    val fmt = uiState.config.exportFormat
                    if (uiState.destinationType == ExportDestinationType.SAF_URI) {
                        val base = uiState.config.customFileName.ifBlank {
                            uiState.selectedSource?.asset?.displayName?.substringBeforeLast('.') ?: "Master_Audio"
                        }
                        val suggested = "${AudioExportEngine.sanitizeFileBaseName(base)}.${fmt.extension}"
                        safCreateLauncher.launch(suggested)
                    } else {
                        viewModel.startExport(uiState.destinationType)
                    }
                },
                onCancelExport = { viewModel.cancelExport() },
                onShareOutcome = { outcome ->
                    val res = AudioShareManager.launchShare(
                        context = context,
                        uriString = outcome.resolvedUriString,
                        mimeType = outcome.exportHistory.mimeType,
                        subjectTitle = outcome.exportHistory.fileName,
                        chooserTitle = Strings.get(currentLang, "export_btn_share")
                    )
                    if (res is ShareIntentResult.Invalid) {
                        Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenOutcome = { outcome ->
                    val res = AudioShareManager.launchOpenWith(
                        context = context,
                        uriString = outcome.resolvedUriString,
                        mimeType = outcome.exportHistory.mimeType
                    )
                    if (res is ShareIntentResult.Invalid) {
                        Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
    }
}

@Composable
private fun ExportSettingsAndProgressCard(
    currentLang: AppLanguage,
    uiState: MasteringUiState,
    onUpdateConfig: ((MasteringConfiguration) -> MasteringConfiguration) -> Unit,
    onSelectDestination: (ExportDestinationType) -> Unit,
    onStartExport: () -> Unit,
    onCancelExport: () -> Unit,
    onShareOutcome: (AudioExportOutcome) -> Unit,
    onOpenOutcome: (AudioExportOutcome) -> Unit
) {
    val cfg = uiState.config
    val support = uiState.codecSupport
    val selectedSource = uiState.selectedSource
    val estSampleRate = AudioMasteringEngine.resolveTargetSampleRate(selectedSource?.sampleRate ?: 48000, cfg)
    val estChannels = AudioMasteringEngine.resolveTargetChannels(selectedSource?.channels ?: 1, cfg)
    val estBytes = AudioCodecCapabilities.estimateExportSizeBytes(
        durationMs = selectedSource?.asset?.duration ?: 0L,
        sampleRate = estSampleRate,
        channels = estChannels,
        format = cfg.exportFormat,
        aacBitrateKbps = cfg.aacBitrateKbps
    )

    Surface(
        color = CardBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(Strings.get(currentLang, "export_format_title"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = cfg.exportFormat == MasteringExportFormat.WAV_16,
                        onClick = { onUpdateConfig { it.copy(exportFormat = MasteringExportFormat.WAV_16) } },
                        label = { Text(Strings.get(currentLang, "export_format_wav16"), fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).testTag("fmt_wav_16")
                    )
                    FilterChip(
                        selected = cfg.exportFormat == MasteringExportFormat.WAV_24,
                        onClick = { onUpdateConfig { it.copy(exportFormat = MasteringExportFormat.WAV_24) } },
                        label = { Text(Strings.get(currentLang, "export_format_wav24"), fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).testTag("fmt_wav_24")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = cfg.exportFormat == MasteringExportFormat.AAC_M4A,
                        onClick = { onUpdateConfig { it.copy(exportFormat = MasteringExportFormat.AAC_M4A) } },
                        enabled = support.aacM4aSupported,
                        label = { Text(Strings.get(currentLang, "export_format_aac"), fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).testTag("fmt_aac_m4a")
                    )
                    FilterChip(
                        selected = false,
                        onClick = {},
                        enabled = false,
                        label = { Text(Strings.get(currentLang, "export_format_mp3_unavailable"), fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).testTag("fmt_mp3_unavailable")
                    )
                }
            }

            if (!support.mp3Supported) {
                Text(
                    text = Strings.get(currentLang, "export_mp3_unavailable_note"),
                    color = NeonAmber,
                    fontSize = 11.sp
                )
            }
            if (cfg.exportFormat == MasteringExportFormat.WAV_24 && (selectedSource?.bitDepth ?: 16) == 16) {
                Text(
                    text = Strings.get(currentLang, "master_24bit_upscale_note"),
                    color = NeonCyan,
                    fontSize = 11.sp
                )
            }

            if (cfg.exportFormat == MasteringExportFormat.AAC_M4A) {
                Text(Strings.get(currentLang, "export_bitrate_title"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(128, 192, 256, 320).forEach { kbps ->
                        FilterChip(
                            selected = cfg.aacBitrateKbps == kbps,
                            onClick = { onUpdateConfig { it.copy(aacBitrateKbps = kbps) } },
                            label = { Text("${kbps}k", fontSize = 11.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Text(Strings.get(currentLang, "export_sample_rate_title"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    0 to Strings.get(currentLang, "export_preserve_source"),
                    44100 to "44.1 kHz",
                    48000 to "48 kHz"
                ).forEach { (rate, lbl) ->
                    FilterChip(
                        selected = cfg.targetSampleRate == rate,
                        onClick = { onUpdateConfig { it.copy(targetSampleRate = rate) } },
                        label = { Text(lbl, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text(Strings.get(currentLang, "export_channels_title"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    ChannelOutputMode.PRESERVE_SOURCE to Strings.get(currentLang, "export_ch_preserve"),
                    ChannelOutputMode.MONO to Strings.get(currentLang, "export_ch_mono"),
                    ChannelOutputMode.STEREO to Strings.get(currentLang, "export_ch_stereo")
                ).forEach { (chMode, lbl) ->
                    FilterChip(
                        selected = cfg.channelMode == chMode,
                        onClick = { onUpdateConfig { it.copy(channelMode = chMode) } },
                        label = { Text(lbl, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            OutlinedTextField(
                value = cfg.customFileName,
                onValueChange = { name -> onUpdateConfig { it.copy(customFileName = name) } },
                label = { Text(Strings.get(currentLang, "export_filename_label")) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = CardBorder
                ),
                modifier = Modifier.fillMaxWidth().testTag("input_export_filename")
            )

            Text(
                text = "${Strings.get(currentLang, "export_est_size")}: ${formatFileSize(estBytes)} • ${estSampleRate / 1000f}kHz • ${if (estChannels == 1) "Mono" else "Stereo"}",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )

            Text(Strings.get(currentLang, "export_destination_title"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    ExportDestinationType.PROJECT to Strings.get(currentLang, "export_dest_project"),
                    ExportDestinationType.SAF_URI to Strings.get(currentLang, "export_dest_saf"),
                    ExportDestinationType.MEDIA_STORE to Strings.get(currentLang, "export_dest_mediastore")
                ).forEach { (dest, lbl) ->
                    FilterChip(
                        selected = uiState.destinationType == dest,
                        onClick = { onSelectDestination(dest) },
                        label = { Text(lbl, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).testTag("dest_${dest.code.lowercase()}")
                    )
                }
            }

            // Export Progress & Stage Readout
            if (uiState.isExporting || uiState.exportStage != ExportStage.IDLE) {
                Surface(
                    color = Color(0xFF0A0F1D),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = localizedStageText(currentLang, uiState.exportStage),
                            color = when (uiState.exportStage) {
                                ExportStage.COMPLETED -> NeonGreen
                                ExportStage.FAILED -> NeonRed
                                ExportStage.CANCELLED -> NeonAmber
                                else -> NeonCyan
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        if (uiState.isExporting) {
                            LinearProgressIndicator(
                                progress = { uiState.exportProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = NeonCyan,
                                trackColor = CardBorder
                            )
                        }
                    }
                }
            }

            uiState.errorMessage?.let { err ->
                Text(err, color = NeonRed, fontSize = 12.sp)
            }

            if (uiState.isExporting) {
                Button(
                    onClick = onCancelExport,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonRed),
                    modifier = Modifier.fillMaxWidth().testTag("btn_cancel_master_export")
                ) {
                    Text(Strings.get(currentLang, "export_btn_cancel"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onStartExport,
                    enabled = selectedSource != null && cfg.exportFormat != MasteringExportFormat.MP3_UNAVAILABLE,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_start_master_export")
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null, tint = Color.Black)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(Strings.get(currentLang, "export_btn_start"), color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }

            // Completed Verified Outcome + Native Android Share & Open Actions
            val outcome = uiState.latestExportOutcome
            if (outcome != null && outcome.validation.isValid) {
                Surface(
                    color = NeonGreen.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(outcome.exportHistory.fileName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(
                            text = "${outcome.validation.sampleRate}Hz • ${outcome.validation.bitDepth}-bit • ${if (outcome.validation.channels == 1) "Mono" else "Stereo"} • ${formatFileSize(outcome.validation.fileSize)}",
                            color = NeonGreen,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onShareOutcome(outcome) },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                                modifier = Modifier.weight(1f).testTag("btn_share_exported_audio")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(Strings.get(currentLang, "export_btn_share"), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onOpenOutcome(outcome) },
                                border = BorderStroke(1.dp, NeonCyan),
                                modifier = Modifier.weight(1f).testTag("btn_open_exported_audio")
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(Strings.get(currentLang, "export_btn_open"), color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun localizedStageText(lang: AppLanguage, stage: ExportStage): String {
    val key = when (stage) {
        ExportStage.IDLE -> "export_stage_idle"
        ExportStage.PREPARING -> "export_stage_preparing"
        ExportStage.PROCESSING -> "export_stage_processing"
        ExportStage.ENCODING -> "export_stage_encoding"
        ExportStage.FINALIZING -> "export_stage_finalizing"
        ExportStage.VALIDATING -> "export_stage_validating"
        ExportStage.COMPLETED -> "export_stage_completed"
        ExportStage.FAILED -> "export_stage_failed"
        ExportStage.CANCELLED -> "export_stage_cancelled"
    }
    return Strings.get(lang, key)
}

internal fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
