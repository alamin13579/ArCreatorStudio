package com.alaminitbd.onecreatorsoft.ui.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(
    currentLang: AppLanguage,
    projectId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val database = remember { AppDatabase.getDatabase(context) }
    val viewModel = remember(projectId) { VideoEditorViewModel(context, projectId, database) }
    DisposableEffect(projectId, viewModel) {
        onDispose { viewModel.release() }
    }
    val state by viewModel.state.collectAsState()
    val mediaAssets by viewModel.projectMediaAssets.collectAsState(initial = emptyList())

    var showExportDialog by remember { mutableStateOf(false) }
    var showAddMediaDialog by remember { mutableStateOf(false) }
    var activeExportRes by remember { mutableStateOf("1080p") }
    var activeExportQuality by remember { mutableStateOf(CompressionQualityPreset.BALANCED) }

    val parityReport = remember(
        showExportDialog,
        activeExportRes,
        activeExportQuality,
        state.clips,
        state.textOverlays,
        state.imageOverlays,
        state.subtitles,
        state.audioTracks
    ) {
        if (showExportDialog) {
            viewModel.buildExportParityReport(activeExportRes, activeExportQuality)
        } else null
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importVideoUriToTimeline(uri)
            showAddMediaDialog = false
        }
    }

    LaunchedEffect(state.isPlaying) {
        while (state.isPlaying) {
            delay(100L)
            if (state.totalDurationMs > 0) {
                val nextPos = state.currentPositionMs + 100L
                if (nextPos >= state.totalDurationMs) {
                    viewModel.seekTo(0L)
                    viewModel.togglePlayPause()
                    break
                } else {
                    viewModel.seekTo(nextPos)
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.projectName, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(Strings.get(currentLang, "tool_video_editor"), fontSize = 11.sp, color = Color(0xFF38BDF8))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("video_editor_back_btn")) {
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
                    Button(
                        onClick = { showExportDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier.padding(end = 8.dp).testTag("video_editor_export_btn")
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(Strings.get(currentLang, "export_button_label"), color = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF131D31))
            )
        },
        containerColor = BackgroundDark
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VideoPreviewPanel(
                state = state,
                onTogglePlayPause = { viewModel.togglePlayPause() }
            )

            TimelineEditor(
                clips = state.clips,
                currentPositionMs = state.currentPositionMs,
                selectedClipId = state.selectedClipId,
                onSelectClip = { viewModel.selectClip(it) },
                onSeek = { viewModel.seekTo(it) },
                onRemoveClip = { viewModel.removeClip(it) },
                onAddClipClick = { showAddMediaDialog = true },
                onMoveClipLeft = { index ->
                    if (index > 0) {
                        val list = state.clips.toMutableList()
                        val item = list.removeAt(index)
                        list.add(index - 1, item)
                        viewModel.reorderClips(list)
                    }
                },
                onMoveClipRight = { index ->
                    if (index < state.clips.size - 1) {
                        val list = state.clips.toMutableList()
                        val item = list.removeAt(index)
                        list.add(index + 1, item)
                        viewModel.reorderClips(list)
                    }
                }
            )

            EditorToolbar(
                selectedTool = state.selectedTool,
                onToolSelected = { viewModel.selectTool(it) }
            )

            EditorPropertiesPanel(
                state = state,
                viewModel = viewModel,
                projectMediaAssets = mediaAssets
            )
        }

        if (showAddMediaDialog) {
            val videoAssets = mediaAssets.filter { !it.isDeleted && it.mediaType == MediaType.VIDEO }
            AlertDialog(
                onDismissRequest = { showAddMediaDialog = false },
                containerColor = Color(0xFF131D31),
                title = {
                    Text("Select Video for Timeline", color = Color.White, fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            modifier = Modifier.fillMaxWidth().testTag("btn_import_video_picker")
                        ) {
                            Icon(Icons.Default.VideoLibrary, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Import Video from Device")
                        }

                        if (videoAssets.isEmpty()) {
                            Text(
                                "No video assets in this project yet. Record in Camera Studio or import from device above.",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.height(220.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(videoAssets, key = { it.id }) { asset ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF1E293B),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                viewModel.addClipToTimeline(asset)
                                                showAddMediaDialog = false
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(Icons.Default.Videocam, contentDescription = null, tint = Color(0xFF38BDF8))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(asset.displayName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                                Text("${asset.duration / 1000}s • ${asset.mimeType}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                            }
                                            Icon(Icons.Default.Add, contentDescription = "Add", tint = Color(0xFF38BDF8))
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAddMediaDialog = false }) {
                        Text(Strings.get(currentLang, "close"), color = Color(0xFF38BDF8))
                    }
                }
            )
        }

        if (showExportDialog) {
            ExportScreen(
                currentLang = currentLang,
                state = state,
                parityReport = parityReport,
                onConfigChanged = { res, qual ->
                    activeExportRes = res
                    activeExportQuality = qual
                },
                onDismiss = { showExportDialog = false },
                onStartExport = { res, qual ->
                    viewModel.exportVideo(res, qual) { /* keep dialog open to display share/open actions */ }
                },
                onCancelExport = { viewModel.cancelExport() }
            )
        }
    }
}
