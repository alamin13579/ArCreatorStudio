package com.alaminitbd.onecreatorsoft.ui.audio

import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.AudioStudioViewModel
import com.alaminitbd.onecreatorsoft.audio.model.RecordingState
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioStudioScreen(
    currentLang: AppLanguage,
    projectId: String,
    initialPresetId: String? = null,
    onOpenMicTest: () -> Unit = {},
    onOpenMastering: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val database = remember { AppDatabase.getDatabase(context) }
    val viewModel = remember { AudioStudioViewModel(context, projectId, database) }
    DisposableEffect(viewModel) {
        onDispose { viewModel.release() }
    }
    val state by viewModel.state.collectAsState()
    val audioAssets by viewModel.projectAudioAssets.collectAsState(initial = emptyList())
    val dspHistory by viewModel.dspHistory.collectAsState(initial = emptyList())
    val customDspPresets by viewModel.customDspPresets.collectAsState(initial = emptyList())

    LaunchedEffect(initialPresetId) {
        if (!initialPresetId.isNullOrBlank()) {
            val preset = com.alaminitbd.onecreatorsoft.audio.model.AudioRecordingPreset.getPresetById(initialPresetId)
            viewModel.applyPreset(preset)
        }
    }

    var showExportDialog by remember { mutableStateOf(false) }
    var showAddAudioDialog by remember { mutableStateOf(false) }

    // Audio file picker launcher (SAF)
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "imported_audio_${System.currentTimeMillis()}"
            viewModel.importAudioFile(uri, fileName)
            Toast.makeText(context, "Imported audio to track", Toast.LENGTH_SHORT).show()
        }
    }

    // Microphone Permission Launcher
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startRecording()
        } else {
            Toast.makeText(context, "Microphone permission required for audio recording", Toast.LENGTH_LONG).show()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.projectName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Audio Studio Pro", fontSize = 11.sp, color = Color(0xFF00E5FF))
                            if (state.activePreset != null) {
                                Text(" • ", fontSize = 11.sp, color = Color.Gray)
                                Surface(
                                    color = Color(0xFF00E676).copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(4.dp),
                                    border = BorderStroke(1.dp, Color(0xFF00E676).copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = state.activePreset!!.badgeLabel,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF00E676),
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.undo() }, enabled = state.undoStack.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = if (state.undoStack.isNotEmpty()) Color.White else Color(0xFF475569))
                    }
                    IconButton(onClick = { viewModel.redo() }, enabled = state.redoStack.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = if (state.redoStack.isNotEmpty()) Color.White else Color(0xFF475569))
                    }
                    IconButton(onClick = onOpenMicTest) {
                        Icon(Icons.Default.Mic, contentDescription = "Mic Soundcheck", tint = Color(0xFF00E5FF))
                    }
                    IconButton(onClick = onOpenMastering) {
                        Icon(Icons.Default.Equalizer, contentDescription = Strings.get(currentLang, "action_master_export"), tint = Color(0xFF00E676))
                    }
                    Button(
                        onClick = { showExportDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF131D31))
            )
        },
        containerColor = BackgroundDark
    ) { padding ->
        val scrollState = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Master Transport & Scrubber Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF101726))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Play / Pause Circle
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00E5FF))
                            .clickable { viewModel.togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.Black,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Scrubber Slider
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${state.currentPositionMs / 1000}s",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "${state.totalDurationMs / 1000}s",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        Slider(
                            value = state.currentPositionMs.toFloat(),
                            onValueChange = { viewModel.seekTo(it.toLong()) },
                            valueRange = 0f..(state.totalDurationMs.toFloat().coerceAtLeast(1000f)),
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF00E5FF),
                                activeTrackColor = Color(0xFF00E5FF)
                            )
                        )
                    }
                }
            }

            // Microphone Recording Panel
            AudioRecordingPanel(
                recordingState = state.recordingState,
                recordingDurationMs = state.recordingDurationMs,
                peakAmplitude = state.inputPeakAmplitude,
                liveWaveform = state.liveWaveformSamples,
                onStartRecording = {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onPauseRecording = { viewModel.pauseRecording() },
                onResumeRecording = { viewModel.resumeRecording() },
                onStopRecording = { viewModel.stopRecording() },
                onCancelRecording = { viewModel.cancelRecording() },
                currentLang = currentLang,
                activeDeviceName = state.activeInputRouteDescription,
                routeStatus = state.inputRouteStatus,
                sampleRate = state.activeSampleRate,
                channelCount = state.activeChannelCount,
                rmsDb = state.inputRmsDb,
                isClipping = state.isInputClipping,
                isSilent = state.isInputSilent,
                disconnectWarning = state.disconnectWarning,
                onDismissDisconnectWarning = { viewModel.dismissDisconnectWarning() },
                onOpenMicTest = onOpenMicTest
            )

            // Multi-Track Timeline
            AudioTimeline(
                tracks = state.tracks,
                selectedTrackIndex = state.selectedTrackIndex,
                selectedClipId = state.selectedClipId,
                currentPositionMs = state.currentPositionMs,
                totalDurationMs = state.totalDurationMs,
                zoomLevel = state.zoomLevel,
                onSelectTrack = { viewModel.selectTrack(it) },
                onSelectClip = { viewModel.selectClip(it) },
                onToggleMute = { viewModel.toggleTrackMute(it) },
                onToggleSolo = { viewModel.toggleTrackSolo(it) },
                onTrackVolumeChange = { idx, vol -> viewModel.setTrackVolume(idx, vol) },
                onDeleteClip = { viewModel.removeClip(it) },
                onAddAudioClick = { showAddAudioDialog = true },
                onRecordToTrackClick = {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            )

            // Editing Tools Selector
            val tools = listOf(
                "trim" to "Trim",
                "split" to "Split",
                "volume" to "Gain",
                "fade" to "Fade",
                "speed" to "Speed",
                "mixer" to "Mixer",
                "effects" to "FX / Reverb"
            )

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tools) { (toolId, label) ->
                    val isSel = state.selectedTool == toolId
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) Color(0xFF00E5FF) else Color(0xFF131D31),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.clickable { viewModel.selectTool(toolId) }
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSel) Color.Black else Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // Context-Sensitive Properties & Sub-Panels
            when (state.selectedTool) {
                "mixer" -> {
                    AudioMixerPanel(
                        tracks = state.tracks,
                        onTrackVolumeChange = { idx, vol -> viewModel.setTrackVolume(idx, vol) },
                        onTrackPanChange = { idx, pan -> viewModel.setTrackPan(idx, pan) },
                        onToggleMute = { viewModel.toggleTrackMute(it) },
                        onToggleSolo = { viewModel.toggleTrackSolo(it) }
                    )
                }
                "effects" -> {
                    AudioEffectsPanel(
                        currentLang = currentLang,
                        state = state,
                        audioAssets = audioAssets,
                        dspHistory = dspHistory,
                        customPresets = customDspPresets,
                        onUpdateDspSettings = { viewModel.updateDspSettings(it) },
                        onApplyBuiltInPreset = { viewModel.applyVoiceEnhancementPreset(it) },
                        onApplyCustomPreset = { viewModel.applyCustomDspPreset(it) },
                        onSaveCustomPreset = { viewModel.saveCustomDspPreset(it) },
                        onDeleteCustomPreset = { viewModel.deleteCustomDspPreset(it) },
                        onToggleBypassAll = { viewModel.toggleBypassAllDsp(it) },
                        onResetDsp = { viewModel.resetDspSettings() },
                        onSelectTargetAsset = { viewModel.selectDspTargetAsset(it) },
                        onAnalyzeTarget = { viewModel.analyzeTargetAsset(audioAssets) },
                        onCaptureNoiseProfile = { viewModel.captureNoiseProfileFromTarget(audioAssets) },
                        onProcessCopy = { viewModel.processAudioNonDestructively(audioAssets) },
                        onCancelProcessing = { viewModel.cancelDspProcessing() },
                        onSetAbMode = { viewModel.setAbCompareMode(it) },
                        onToggleAbPlay = { viewModel.toggleAbPlayback() },
                        onApplyProcessedToClip = { viewModel.applyProcessedCopyToSelectedClip() },
                        onLoadHistoryRecord = { viewModel.loadDspHistoryRecord(it) }
                    )
                }
                else -> {
                    val selectedClip = state.tracks.flatMap { it.clips }.find { it.id == state.selectedClipId }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF131D31))
                            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                            .padding(14.dp)
                    ) {
                        if (selectedClip == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(60.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Select a clip on the timeline to edit properties", fontSize = 12.sp, color = Color(0xFF64748B))
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Editing: ${selectedClip.displayName}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00E5FF))

                                when (state.selectedTool) {
                                    "trim" -> {
                                        Text("Duration: ${selectedClip.durationMs / 1000}s", fontSize = 11.sp, color = Color.White)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { viewModel.trimClip(selectedClip.id, selectedClip.clipStartMs, selectedClip.clipEndMs - 1000L) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                                            ) {
                                                Text("-1s End", fontSize = 11.sp)
                                            }
                                            Button(
                                                onClick = { viewModel.trimClip(selectedClip.id, selectedClip.clipStartMs, selectedClip.clipEndMs + 1000L) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                                            ) {
                                                Text("+1s End", fontSize = 11.sp)
                                            }
                                            Button(
                                                onClick = { viewModel.duplicateClip(selectedClip.id) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                                            ) {
                                                Text("Duplicate", fontSize = 11.sp)
                                            }
                                        }
                                    }
                                    "split" -> {
                                        Button(
                                            onClick = { viewModel.splitClip(selectedClip.id, state.currentPositionMs) },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
                                        ) {
                                            Text("Split at Playhead (${state.currentPositionMs / 1000}s)", color = Color.Black, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    "volume" -> {
                                        Text("Clip Gain: ${(selectedClip.volume * 100).toInt()}%", fontSize = 11.sp, color = Color.White)
                                        Slider(
                                            value = selectedClip.volume,
                                            onValueChange = { viewModel.updateClipVolume(selectedClip.id, it) },
                                            valueRange = 0f..2.0f,
                                            colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
                                        )
                                    }
                                    "fade" -> {
                                        Text("Fade In: ${selectedClip.fadeInMs}ms • Fade Out: ${selectedClip.fadeOutMs}ms", fontSize = 11.sp, color = Color.White)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(0L, 500L, 1000L, 2000L).forEach { fMs ->
                                                FilterChip(
                                                    selected = selectedClip.fadeInMs == fMs,
                                                    onClick = { viewModel.updateClipFade(selectedClip.id, fMs, selectedClip.fadeOutMs) },
                                                    label = { Text("In: ${fMs}ms") }
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(0L, 500L, 1000L, 2000L).forEach { fMs ->
                                                FilterChip(
                                                    selected = selectedClip.fadeOutMs == fMs,
                                                    onClick = { viewModel.updateClipFade(selectedClip.id, selectedClip.fadeInMs, fMs) },
                                                    label = { Text("Out: ${fMs}ms") }
                                                )
                                            }
                                        }
                                    }
                                    "speed" -> {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                                FilterChip(
                                                    selected = selectedClip.speed == spd,
                                                    onClick = { viewModel.updateClipSpeed(selectedClip.id, spd) },
                                                    label = { Text("${spd}x") }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Add Audio Modal Dialog
        if (showAddAudioDialog) {
            AlertDialog(
                onDismissRequest = { showAddAudioDialog = false },
                containerColor = Color(0xFF131D31),
                title = { Text("Add Audio to Track", color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                audioPickerLauncher.launch("audio/*")
                                showAddAudioDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, tint = Color.Black)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Browse Device Audio (Storage / Files)", color = Color.Black, fontWeight = FontWeight.Bold)
                        }

                        Text("Or select from Project Media Library:", color = Color(0xFF94A3B8), fontSize = 12.sp)

                        if (audioAssets.isEmpty()) {
                            Text("No audio assets in this project yet.", color = Color(0xFF64748B), fontSize = 11.sp)
                        } else {
                            LazyColumn(modifier = Modifier.height(200.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(audioAssets) { asset ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFF1E293B),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                viewModel.addClipToTrack(state.selectedTrackIndex, asset)
                                                showAddAudioDialog = false
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFF00E5FF))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(asset.displayName, color = Color.White, fontSize = 12.sp)
                                                Text("${asset.duration / 1000}s", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                            }
                                            Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF00E5FF))
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAddAudioDialog = false }) {
                        Text(Strings.get(currentLang, "close"), color = Color(0xFF00E5FF))
                    }
                }
            )
        }

        // Export Screen Dialog
        if (showExportDialog) {
            AudioExportScreen(
                currentLang = currentLang,
                state = state,
                onDismiss = { showExportDialog = false },
                onStartExport = { config ->
                    viewModel.exportAudio(config) { file ->
                        if (file != null) {
                            showExportDialog = false
                            Toast.makeText(context, "Export saved: ${file.name}", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onCancelExport = {
                    viewModel.cancelExport()
                },
                onOpenProMastering = onOpenMastering
            )
        }
    }
}
