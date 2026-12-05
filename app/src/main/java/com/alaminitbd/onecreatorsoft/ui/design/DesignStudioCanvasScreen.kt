package com.alaminitbd.onecreatorsoft.ui.design

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesignStudioCanvasScreen(
    currentLang: AppLanguage,
    viewModel: DesignStudioViewModel,
    onNavigateOut: () -> Unit,
    onOpenImageTools: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val previewBmp by viewModel.previewBitmap.collectAsState()
    val doc = uiState.document

    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    var showExportDialog by remember { mutableStateOf(false) }
    var showVideoFrameDialog by remember { mutableStateOf(false) }
    var showBarcodeDialog by remember { mutableStateOf(false) }
    var showHeadlinePresetDialog by remember { mutableStateOf(false) }
    var showShapePickerDialog by remember { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.addImageLayer(uri.toString(), isVideoFrame = false, isTransparentAsset = false)
        }
    }

    val selectedLayer = doc.layers.firstOrNull { it.id == uiState.selectedLayerId }
    val contrastRatio = remember(doc, uiState.selectedLayerId) { viewModel.selectedTextContrastRatio() }

    Scaffold(
        containerColor = BackgroundDark,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = doc.title,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${doc.widthPx}×${doc.heightPx} px" +
                                if (doc.mode == DesignStudioMode.PRINT) " • ${doc.dpi} DPI" else "",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateOut,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("design_canvas_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.undo() },
                        enabled = uiState.canUndo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("design_undo_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Undo,
                            contentDescription = Strings.get(currentLang, "design_undo"),
                            tint = if (uiState.canUndo) Color.White else Color(0xFF475569)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.redo() },
                        enabled = uiState.canRedo,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("design_redo_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Redo,
                            contentDescription = Strings.get(currentLang, "design_redo"),
                            tint = if (uiState.canRedo) Color.White else Color(0xFF475569)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.togglePreviewMode() },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("design_preview_btn")
                    ) {
                        Icon(
                            if (uiState.isPreviewOnlyMode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = Strings.get(currentLang, "design_preview_mode"),
                            tint = if (uiState.isPreviewOnlyMode) Color(0xFF00E5FF) else Color.White
                        )
                    }
                    TextButton(
                        onClick = { showExportDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("design_export_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(Strings.get(currentLang, "design_export_action"), color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BackgroundDark)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Contextual status / contrast / snap / print status row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = { showRenameDialog = true },
                    label = { Text(Strings.get(currentLang, "design_rename_action"), fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )

                if (zoomScale > 1.02f || panOffset != Offset.Zero) {
                    AssistChip(
                        onClick = {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        },
                        label = { Text("${(zoomScale * 100).roundToInt()}% • ${Strings.get(currentLang, "design_reset_zoom")}", fontSize = 11.sp) }
                    )
                }

                if (contrastRatio != null && doc.mode == DesignStudioMode.THUMBNAIL) {
                    val isLowContrast = contrastRatio < 4.5
                    Surface(
                        color = if (isLowContrast) Color(0x33EF4444) else Color(0x3310B981),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isLowContrast) Color(0xFFEF4444) else Color(0xFF10B981))
                    ) {
                        Text(
                            text = if (isLowContrast) {
                                "${Strings.get(currentLang, "design_low_contrast_warning")} (${"%.1f".format(contrastRatio)}:1)"
                            } else {
                                "${Strings.get(currentLang, "design_good_contrast_badge")} (${"%.1f".format(contrastRatio)}:1)"
                            },
                            color = if (isLowContrast) Color(0xFFFCA5A5) else Color(0xFF6EE7B7),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                if (doc.mode == DesignStudioMode.PRINT) {
                    Surface(
                        color = Color(0xFF131D31),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF334155))
                    ) {
                        Text(
                            text = "${Strings.get(currentLang, "design_bleed_safe_note")} (${doc.dpi} DPI)",
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                if (selectedLayer?.isLocked == true) {
                    Surface(
                        color = Color(0x33F59E0B),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B))
                    ) {
                        Text(
                            text = Strings.get(currentLang, "design_layer_locked_note"),
                            color = Color(0xFFFCD34D),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Main Interactive Canvas Viewport
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF060A12))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(18.dp))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (zoom != 1f) {
                                zoomScale = (zoomScale * zoom).coerceIn(1f, 4f)
                            }
                            if (zoomScale > 1.02f) {
                                panOffset += pan
                            } else {
                                panOffset = Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val docRatio = doc.widthPx.toFloat() / doc.heightPx.toFloat().coerceAtLeast(1f)
                val availRatio = maxW / maxH
                val fitScale = if (docRatio > availRatio) maxW / doc.widthPx else maxH / doc.heightPx
                val drawWpx = (doc.widthPx * fitScale * 0.94f).coerceAtLeast(64f)
                val drawHpx = (doc.heightPx * fitScale * 0.94f).coerceAtLeast(64f)
                val density = androidx.compose.ui.platform.LocalDensity.current
                val boxWidthDp = with(density) { drawWpx.toDp() }
                val boxHeightDp = with(density) { drawHpx.toDp() }

                Box(
                    modifier = Modifier
                        .size(boxWidthDp, boxHeightDp)
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffset.x
                            translationY = panOffset.y
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(8.dp))
                        .pointerInput(doc.id, uiState.isPreviewOnlyMode) {
                            detectTapGestures { offset ->
                                if (!uiState.isPreviewOnlyMode) {
                                    val xn = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val yn = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                                    viewModel.selectLayerAtNormalizedPoint(xn, yn)
                                }
                            }
                        }
                        .pointerInput(uiState.selectedLayerId, uiState.isPreviewOnlyMode) {
                            detectDragGestures(
                                onDragStart = { viewModel.beginDragGesture() },
                                onDragEnd = { viewModel.endDragGesture() },
                                onDragCancel = { viewModel.endDragGesture() },
                                onDrag = { change, dragAmount ->
                                    if (!uiState.isPreviewOnlyMode && uiState.selectedLayerId != null) {
                                        change.consume()
                                        val dx = dragAmount.x / size.width.toFloat().coerceAtLeast(1f)
                                        val dy = dragAmount.y / size.height.toFloat().coerceAtLeast(1f)
                                        viewModel.dragSelectedLayer(dx, dy)
                                    }
                                }
                            )
                        }
                ) {
                    if (doc.background.type == DesignBackgroundType.TRANSPARENT) {
                        TransparencyCheckerboard(modifier = Modifier.fillMaxSize())
                    }

                    val bmp = previewBmp
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = doc.title,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFF38BDF8))
                        }
                    }

                    // Interactive bottom-right resize handle for selected unlocked layer
                    if (!uiState.isPreviewOnlyMode && selectedLayer != null && !selectedLayer.isLocked) {
                        val handleX = with(density) { ((selectedLayer.xNorm + selectedLayer.widthNorm * 0.5f).coerceIn(0.06f, 0.96f) * drawWpx).toDp() - 16.dp }
                        val handleY = with(density) { ((selectedLayer.yNorm + selectedLayer.heightNorm * 0.5f).coerceIn(0.06f, 0.96f) * drawHpx).toDp() - 16.dp }
                        Box(
                            modifier = Modifier
                                .offset(x = handleX, y = handleY)
                                .size(28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF00E5FF))
                                .border(2.dp, Color(0xFF090D16), RoundedCornerShape(14.dp))
                                .pointerInput(selectedLayer.id) {
                                    detectDragGestures(
                                        onDragStart = { viewModel.beginDragGesture() },
                                        onDragEnd = { viewModel.endDragGesture() },
                                        onDragCancel = { viewModel.endDragGesture() },
                                        onDrag = { change, drag ->
                                            change.consume()
                                            val dw = (drag.x / drawWpx.coerceAtLeast(1f)) * 1.4f
                                            val dh = (drag.y / drawHpx.coerceAtLeast(1f)) * 1.4f
                                            viewModel.resizeSelectedLayerBy(dw, dh)
                                        }
                                    )
                                }
                                .testTag("design_resize_handle"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.OpenInFull, contentDescription = Strings.get(currentLang, "design_resize_handle"), tint = Color(0xFF090D16), modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            // Quick selected-layer bar when not in preview mode
            if (!uiState.isPreviewOnlyMode && selectedLayer != null) {
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedLayer.name,
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        FilledTonalButton(
                            onClick = { viewModel.setInspectorTab(ActiveInspectorTab.INSPECTOR) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("design_open_inspector_btn")
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(Strings.get(currentLang, "design_edit_layer"), fontSize = 12.sp)
                        }
                        IconButton(
                            onClick = { viewModel.centerSelectedLayer() },
                            enabled = !selectedLayer.isLocked,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.CenterFocusStrong, contentDescription = Strings.get(currentLang, "design_center_layer"), tint = Color.White)
                        }
                        IconButton(
                            onClick = { viewModel.duplicateLayer(selectedLayer.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = Strings.get(currentLang, "design_duplicate_layer"), tint = Color.White)
                        }
                        IconButton(
                            onClick = { viewModel.toggleLayerLock(selectedLayer.id) },
                            modifier = Modifier.size(48.dp).testTag("design_quick_lock_btn")
                        ) {
                            Icon(
                                if (selectedLayer.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = Strings.get(currentLang, "design_lock_layer"),
                                tint = if (selectedLayer.isLocked) Color(0xFFF59E0B) else Color.White
                            )
                        }
                        IconButton(
                            onClick = { viewModel.deleteLayer(selectedLayer.id) },
                            enabled = !selectedLayer.isLocked,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = Strings.get(currentLang, "delete"),
                                tint = if (selectedLayer.isLocked) Color(0xFF475569) else Color(0xFFEF4444)
                            )
                        }
                    }
                }
            }

            // Bottom Studio Tool Dock
            if (!uiState.isPreviewOnlyMode) {
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioToolButton(
                            icon = Icons.Default.Title,
                            label = Strings.get(currentLang, "design_tool_text"),
                            testTag = "design_add_text_btn",
                            onClick = { viewModel.addTextLayer() }
                        )
                        if (doc.mode == DesignStudioMode.THUMBNAIL) {
                            StudioToolButton(
                                icon = Icons.Default.Bolt,
                                label = Strings.get(currentLang, "design_tool_hooks"),
                                testTag = "design_headline_presets_btn",
                                onClick = { showHeadlinePresetDialog = true }
                            )
                        }
                        StudioToolButton(
                            icon = Icons.Default.Category,
                            label = Strings.get(currentLang, "design_tool_shape"),
                            testTag = "design_add_shape_btn",
                            onClick = { showShapePickerDialog = true }
                        )
                        StudioToolButton(
                            icon = Icons.Default.AddPhotoAlternate,
                            label = Strings.get(currentLang, "design_tool_photo"),
                            testTag = "design_add_photo_btn",
                            onClick = {
                                photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                        StudioToolButton(
                            icon = Icons.Default.VideoLibrary,
                            label = Strings.get(currentLang, "design_tool_video_frame"),
                            testTag = "design_video_frame_btn",
                            onClick = { showVideoFrameDialog = true }
                        )
                        StudioToolButton(
                            icon = Icons.Default.QrCode2,
                            label = Strings.get(currentLang, "design_tool_qr_barcode"),
                            testTag = "design_add_barcode_btn",
                            onClick = { showBarcodeDialog = true }
                        )
                        if (doc.mode == DesignStudioMode.THUMBNAIL) {
                            StudioToolButton(
                                icon = Icons.Default.AutoAwesome,
                                label = Strings.get(currentLang, "design_tool_ai"),
                                testTag = "design_ai_assist_btn",
                                onClick = { showAiDialog = true }
                            )
                        }
                        StudioToolButton(
                            icon = Icons.Default.Layers,
                            label = "${Strings.get(currentLang, "design_tool_layers")} (${doc.layers.size})",
                            testTag = "design_layers_btn",
                            onClick = { viewModel.setInspectorTab(ActiveInspectorTab.LAYERS) }
                        )
                        StudioToolButton(
                            icon = Icons.Default.Palette,
                            label = Strings.get(currentLang, "design_tool_bg"),
                            testTag = "design_bg_btn",
                            onClick = { viewModel.setInspectorTab(ActiveInspectorTab.BACKGROUND) }
                        )
                        StudioToolButton(
                            icon = Icons.Default.GridOn,
                            label = Strings.get(currentLang, "design_tool_guides"),
                            testTag = "design_guides_btn",
                            onClick = { viewModel.setInspectorTab(ActiveInspectorTab.GUIDES) }
                        )
                    }
                }
            }
        }
    }

    if (uiState.activeInspectorTab != null) {
        DesignLayerInspectorSheet(
            currentLang = currentLang,
            viewModel = viewModel,
            onDismiss = { viewModel.setInspectorTab(null) }
        )
    }

    if (showExportDialog) {
        DesignExportDialog(
            currentLang = currentLang,
            viewModel = viewModel,
            onDismiss = { showExportDialog = false },
            onOpenInImageTools = { uri ->
                showExportDialog = false
                onOpenImageTools(uri)
            }
        )
    }

    if (showVideoFrameDialog) {
        VideoFrameExtractorDialog(
            currentLang = currentLang,
            viewModel = viewModel,
            onDismiss = { showVideoFrameDialog = false }
        )
    }

    if (showBarcodeDialog) {
        AddBarcodeLayerDialog(
            currentLang = currentLang,
            onDismiss = { showBarcodeDialog = false },
            onAdd = { fmt, payload, fg, bg, showTxt ->
                val res = viewModel.addBarcodeLayer(fmt, payload, fg, bg, showTxt)
                if (res.isSuccess) showBarcodeDialog = false
                res
            }
        )
    }

    if (showHeadlinePresetDialog) {
        HeadlinePresetDialog(
            currentLang = currentLang,
            onDismiss = { showHeadlinePresetDialog = false },
            onPick = { text ->
                showHeadlinePresetDialog = false
                viewModel.addTextLayer(initialText = text, fontSizeNormalized = 0.115f)
            }
        )
    }

    if (showShapePickerDialog) {
        ShapePickerDialog(
            currentLang = currentLang,
            onDismiss = { showShapePickerDialog = false },
            onPick = { shape ->
                showShapePickerDialog = false
                viewModel.addShapeLayer(shape)
            }
        )
    }

    if (showAiDialog) {
        ThumbnailAiDialog(
            currentLang = currentLang,
            viewModel = viewModel,
            onDismiss = { showAiDialog = false }
        )
    }

    if (showRenameDialog) {
        var draftTitle by remember(doc.title) { mutableStateOf(doc.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = Color(0xFF131D31),
            title = { Text(Strings.get(currentLang, "design_rename_action"), color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (draftTitle.isNotBlank()) viewModel.updateDocumentTitle(draftTitle.trim())
                    showRenameDialog = false
                }) { Text(Strings.get(currentLang, "save")) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(Strings.get(currentLang, "cancel")) }
            }
        )
    }
}

@Composable
private fun StudioToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = Color(0xFF1E293B),
            contentColor = Color.White
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun TransparencyCheckerboard(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cell = 14.dp.toPx().coerceAtLeast(8f)
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        val light = Color(0xFF334155)
        val dark = Color(0xFF1E293B)
        for (r in 0..rows) {
            for (c in 0..cols) {
                drawRect(
                    color = if ((r + c) % 2 == 0) light else dark,
                    topLeft = Offset(c * cell, r * cell),
                    size = Size(cell, cell)
                )
            }
        }
    }
}
