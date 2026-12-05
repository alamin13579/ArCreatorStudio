package com.alaminitbd.onecreatorsoft.ui.design

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.mastering.ShareIntentResult
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.toolbox.BarcodeEngine
import com.alaminitbd.onecreatorsoft.ui.toolbox.StudioBarcodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun DesignExportDialog(
    currentLang: AppLanguage,
    viewModel: DesignStudioViewModel,
    onDismiss: () -> Unit,
    onOpenInImageTools: (String) -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val doc = uiState.document

    var selectedFormat by remember(doc.mode, doc.background.type) {
        mutableStateOf(
            when {
                doc.mode == DesignStudioMode.PRINT -> DesignExportFormat.PDF
                else -> DesignExportFormat.PNG
            }
        )
    }
    var selectedProjectId by remember(uiState.projects) {
        mutableStateOf(uiState.projects.firstOrNull()?.id)
    }
    var setAsProjectCover by remember(doc.mode) {
        mutableStateOf(doc.mode == DesignStudioMode.THUMBNAIL)
    }
    var saveToGallery by remember { mutableStateOf(true) }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(selectedFormat.mimeType)
    ) { uri ->
        if (uri != null) {
            viewModel.copyExportToSaf(uri) { ok, err ->
                Toast.makeText(
                    context,
                    if (ok) Strings.get(currentLang, "saved_new_file_note") else (err ?: "Save failed"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D31),
        title = { Text(Strings.get(currentLang, "design_export_title"), color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val formats = if (doc.mode == DesignStudioMode.PRINT) {
                        listOf(DesignExportFormat.PDF, DesignExportFormat.PNG, DesignExportFormat.JPG)
                    } else {
                        listOf(DesignExportFormat.PNG, DesignExportFormat.JPG)
                    }
                    formats.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.name) }
                        )
                    }
                }

                if (doc.background.type == DesignBackgroundType.TRANSPARENT) {
                    Text(
                        text = if (selectedFormat == DesignExportFormat.PNG) {
                            Strings.get(currentLang, "design_alpha_preserved_note")
                        } else {
                            Strings.get(currentLang, "design_jpg_flattened_note")
                        },
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp
                    )
                }

                Text(Strings.get(currentLang, "design_target_project"), color = Color(0xFFCBD5E1), fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedProjectId == null,
                        onClick = { selectedProjectId = null },
                        label = { Text(Strings.get(currentLang, "design_app_storage_only"), fontSize = 11.sp) }
                    )
                    uiState.projects.forEach { p ->
                        FilterChip(
                            selected = selectedProjectId == p.id,
                            onClick = { selectedProjectId = p.id },
                            label = { Text(p.name.take(18), fontSize = 11.sp) }
                        )
                    }
                }

                if (selectedProjectId != null && doc.mode == DesignStudioMode.THUMBNAIL && selectedFormat != DesignExportFormat.PDF) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(Strings.get(currentLang, "design_set_project_cover"), color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(checked = setAsProjectCover, onCheckedChange = { setAsProjectCover = it })
                    }
                }

                if (selectedFormat != DesignExportFormat.PDF) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(Strings.get(currentLang, "design_save_to_gallery"), color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(checked = saveToGallery, onCheckedChange = { saveToGallery = it })
                    }
                }

                if (uiState.isExporting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Color(0xFF00E5FF))
                }

                uiState.exportError?.let { err ->
                    Text(err, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }

                val outcome = uiState.lastExportOutcome
                if (outcome != null) {
                    Surface(
                        color = Color(0xFF0F172A),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF10B981)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${Strings.get(currentLang, "design_export_success")}: ${outcome.file.name}",
                                color = Color(0xFF6EE7B7),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${outcome.widthPx}×${outcome.heightPx} • ${outcome.format.name}",
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(onClick = { saveAsLauncher.launch(outcome.file.name) }) {
                                    Text(Strings.get(currentLang, "design_save_as_saf"), fontSize = 11.sp)
                                }
                                OutlinedButton(onClick = {
                                    val shareRes = DesignExportManager.buildShareIntent(
                                        context = context,
                                        file = outcome.file,
                                        format = outcome.format,
                                        subjectTitle = doc.title,
                                        chooserTitle = Strings.get(currentLang, "share")
                                    )
                                    if (shareRes is ShareIntentResult.Ready) {
                                        runCatching { context.startActivity(shareRes.chooserIntent) }
                                    }
                                }) {
                                    Text(Strings.get(currentLang, "share"), fontSize = 11.sp)
                                }
                                if (outcome.format != DesignExportFormat.PDF) {
                                    OutlinedButton(
                                        onClick = { onOpenInImageTools(Uri.fromFile(outcome.file).toString()) },
                                        modifier = Modifier.testTag("design_open_in_image_tools_btn")
                                    ) {
                                        Text(Strings.get(currentLang, "design_open_image_tools"), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    viewModel.exportDocument(
                        format = selectedFormat,
                        targetProjectId = selectedProjectId,
                        setAsProjectCover = setAsProjectCover,
                        saveToGallery = saveToGallery
                    )
                },
                enabled = !uiState.isExporting,
                modifier = Modifier.testTag("design_confirm_export_btn")
            ) {
                Text(Strings.get(currentLang, "design_export_action"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.get(currentLang, "close"), color = Color(0xFF94A3B8))
            }
        }
    )
}

@Composable
fun VideoFrameExtractorDialog(
    currentLang: AppLanguage,
    viewModel: DesignStudioViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var pickedVideoUri by remember { mutableStateOf<String?>(uiState.projectVideos.firstOrNull()?.localUri) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableFloatStateOf(0f) }
    var previewBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedVideoUri = uri.toString()
            viewModel.clearExtractedFrame()
        }
    }

    LaunchedEffect(pickedVideoUri) {
        val uri = pickedVideoUri ?: return@LaunchedEffect
        val probed = withContext(Dispatchers.IO) { viewModel.probeVideoDurationMs(uri) }
        durationMs = probed.coerceAtLeast(1000L)
        positionMs = (durationMs * 0.2f).coerceIn(0f, durationMs.toFloat())
    }

    LaunchedEffect(uiState.extractedFrame?.file?.absolutePath) {
        val file = uiState.extractedFrame?.file
        val next = if (file != null && file.exists()) {
            withContext(Dispatchers.IO) {
                DesignCanvasRenderer.decodeUriBitmapSafe(context, Uri.fromFile(file).toString(), 640)
            }
        } else null
        previewBitmap?.let { if (!it.isRecycled) it.recycle() }
        previewBitmap = next
    }

    DisposableEffect(Unit) {
        onDispose { previewBitmap?.let { if (!it.isRecycled) it.recycle() } }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D31),
        title = { Text(Strings.get(currentLang, "design_video_frame_title"), color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Button(
                    onClick = { videoPicker.launch(arrayOf("video/*")) },
                    modifier = Modifier.fillMaxWidth().testTag("design_pick_video_btn")
                ) {
                    Icon(Icons.Default.VideoFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "design_pick_video_file"))
                }

                if (uiState.projectVideos.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        uiState.projectVideos.take(6).forEach { v ->
                            FilterChip(
                                selected = pickedVideoUri == v.localUri,
                                onClick = { pickedVideoUri = v.localUri },
                                label = { Text(v.displayName.take(16), fontSize = 11.sp) }
                            )
                        }
                    }
                }

                if (pickedVideoUri != null) {
                    Text(
                        text = "${Strings.get(currentLang, "design_frame_timestamp")}: ${positionMs.roundToInt() / 1000f}s",
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp
                    )
                    Slider(
                        value = positionMs,
                        onValueChange = { positionMs = it },
                        valueRange = 0f..durationMs.coerceAtLeast(1000L).toFloat()
                    )
                    OutlinedButton(
                        onClick = { viewModel.extractVideoFrame(pickedVideoUri!!, positionMs.toLong()) },
                        enabled = !uiState.isExtractingFrame,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(Strings.get(currentLang, "design_extract_frame_btn"))
                    }
                }

                if (uiState.isExtractingFrame) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                uiState.frameExtractError?.let {
                    Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }
                previewBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = Strings.get(currentLang, "design_video_frame_title"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
            }
        },
        confirmButton = {
            val frame = uiState.extractedFrame
            Button(
                onClick = {
                    if (frame != null) {
                        viewModel.addImageLayer(frame.uriString, isVideoFrame = true)
                        viewModel.clearExtractedFrame()
                        onDismiss()
                    }
                },
                enabled = frame != null
            ) {
                Text(Strings.get(currentLang, "design_use_frame_btn"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8)) }
        }
    )
}

@Composable
fun AddBarcodeLayerDialog(
    currentLang: AppLanguage,
    onDismiss: () -> Unit,
    onAdd: (StudioBarcodeFormat, String, Long, Long, Boolean) -> Result<Unit>
) {
    var format by remember { mutableStateOf(StudioBarcodeFormat.QR_CODE) }
    var payload by remember { mutableStateOf("https://arcreator.studio") }
    var includeText by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val validation = remember(format, payload) { BarcodeEngine.validateInput(format, payload) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D31),
        title = { Text(Strings.get(currentLang, "design_tool_qr_barcode"), color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        StudioBarcodeFormat.QR_CODE,
                        StudioBarcodeFormat.CODE_128,
                        StudioBarcodeFormat.EAN_13,
                        StudioBarcodeFormat.UPC_A
                    ).forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = {
                                format = fmt
                                errorText = null
                            },
                            label = { Text(fmt.displayName, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = payload,
                    onValueChange = {
                        payload = it
                        errorText = null
                    },
                    label = { Text(Strings.get(currentLang, "design_barcode_payload_label")) },
                    isError = !validation.isValid,
                    supportingText = {
                        if (!validation.isValid) Text(validation.message ?: "Invalid payload")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                validation.suggestedCompleteCode?.let { suggested ->
                    TextButton(onClick = { payload = suggested }) {
                        Text("${Strings.get(currentLang, "apply_checksum")}: $suggested", color = Color(0xFF00E5FF), fontSize = 12.sp)
                    }
                }
                if (format.isOneDimensional) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(Strings.get(currentLang, "design_show_code_text"), color = Color.White, fontSize = 12.sp)
                        Switch(checked = includeText, onCheckedChange = { includeText = it })
                    }
                }
                errorText?.let { Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val res = onAdd(format, payload, 0xFF000000, 0xFFFFFFFF, includeText)
                    if (res.isFailure) {
                        errorText = res.exceptionOrNull()?.localizedMessage
                    }
                },
                enabled = validation.isValid
            ) { Text(Strings.get(currentLang, "design_add_to_canvas")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8)) }
        }
    )
}

@Composable
fun HeadlinePresetDialog(
    currentLang: AppLanguage,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D31),
        title = { Text(Strings.get(currentLang, "design_tool_hooks"), color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DesignTemplatesCatalog.headlinePresets.forEach { preset ->
                    OutlinedButton(
                        onClick = { onPick(preset) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(preset, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.get(currentLang, "close"), color = Color(0xFF94A3B8)) }
        }
    )
}

@Composable
fun ShapePickerDialog(
    currentLang: AppLanguage,
    onDismiss: () -> Unit,
    onPick: (DesignVectorShape) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D31),
        title = { Text(Strings.get(currentLang, "design_tool_shape"), color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DesignVectorShape.entries.forEach { shape ->
                    OutlinedButton(
                        onClick = { onPick(shape) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(shape.name.replace('_', ' '), color = Color.White)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.get(currentLang, "close"), color = Color(0xFF94A3B8)) }
        }
    )
}

@Composable
fun CustomPrintSizeDialog(
    currentLang: AppLanguage,
    onDismiss: () -> Unit,
    onCreate: (String, Float, Float, PhysicalUnit, Int) -> Unit
) {
    var title by remember { mutableStateOf("Custom Print") }
    var widthStr by remember { mutableStateOf("210") }
    var heightStr by remember { mutableStateOf("297") }
    var unit by remember { mutableStateOf(PhysicalUnit.MM) }
    var dpi by remember { mutableIntStateOf(300) }

    val wVal = widthStr.toFloatOrNull() ?: 0f
    val hVal = heightStr.toFloatOrNull() ?: 0f
    val pxW = if (wVal > 0f) DesignMeasurementMath.physicalToPixels(wVal, unit, dpi) else 0
    val pxH = if (hVal > 0f) DesignMeasurementMath.physicalToPixels(hVal, unit, dpi) else 0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D31),
        title = { Text(Strings.get(currentLang, "design_custom_size"), color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthStr,
                        onValueChange = { widthStr = it },
                        label = { Text("W") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = heightStr,
                        onValueChange = { heightStr = it },
                        label = { Text("H") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PhysicalUnit.entries.forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u.label.uppercase()) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(150, 200, 300).forEach { d ->
                        FilterChip(selected = dpi == d, onClick = { dpi = d }, label = { Text("$d DPI") })
                    }
                }
                Text("Output: ${pxW}×${pxH} px", color = Color(0xFF38BDF8), fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(title, wVal, hVal, unit, dpi) },
                enabled = wVal > 0f && hVal > 0f
            ) { Text(Strings.get(currentLang, "design_blank_canvas")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8)) }
        }
    )
}

@Composable
fun ThumbnailAiDialog(
    currentLang: AppLanguage,
    viewModel: DesignStudioViewModel,
    onDismiss: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var topic by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D31),
        title = { Text(Strings.get(currentLang, "design_ai_dialog_title"), color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text(Strings.get(currentLang, "design_ai_topic_hint")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { viewModel.generateAiThumbnailSuggestions(topic, currentLang) },
                    enabled = !uiState.isAiLoading && topic.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(Strings.get(currentLang, "generate"))
                }
                if (uiState.isAiLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                uiState.aiError?.let { err ->
                    Text(err, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }
                val sug = uiState.aiSuggestion
                if (sug != null) {
                    if (sug.headlines.isNotEmpty()) {
                        Text(Strings.get(currentLang, "design_ai_headlines"), color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        sug.headlines.forEach { hl ->
                            OutlinedButton(onClick = {
                                viewModel.applyAiHeadline(hl)
                                onDismiss()
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text(hl, color = Color.White)
                            }
                        }
                    }
                    if (sug.colorPalettes.isNotEmpty()) {
                        Text(Strings.get(currentLang, "design_ai_palettes"), color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            sug.colorPalettes.forEach { (c1, c2) ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF0F172A))
                                        .clickable { viewModel.applyAiPalette(c1, c2) }
                                        .padding(6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(modifier = Modifier.size(20.dp).clip(CircleShape).background(Color(c1)))
                                    Box(modifier = Modifier.size(20.dp).clip(CircleShape).background(Color(c2)))
                                }
                            }
                        }
                    }
                    if (sug.concepts.isNotEmpty()) {
                        Text(Strings.get(currentLang, "design_ai_concepts"), color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        sug.concepts.forEach { c -> Text("• $c", color = Color(0xFFCBD5E1), fontSize = 12.sp) }
                    }
                    if (sug.layoutIdeas.isNotEmpty()) {
                        Text(Strings.get(currentLang, "design_ai_layouts"), color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        sug.layoutIdeas.forEach { l -> Text("• $l", color = Color(0xFFCBD5E1), fontSize = 12.sp) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(Strings.get(currentLang, "close"), color = Color(0xFF94A3B8)) }
        }
    )
}
