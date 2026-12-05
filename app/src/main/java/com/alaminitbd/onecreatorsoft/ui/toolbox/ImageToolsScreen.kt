package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.services.ExternalIntentService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageToolsScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit,
    onOpenMockup: () -> Unit = {},
    initialImageUri: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var inspectedInfo by remember { mutableStateOf<InspectedImageInfo?>(null) }
    var originalPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedOutcome by remember { mutableStateOf<ProcessedImageOutcome?>(null) }

    var widthInput by remember { mutableStateOf("") }
    var heightInput by remember { mutableStateOf("") }
    var aspectRatioLocked by remember { mutableStateOf(true) }
    var selectedFormat by remember { mutableStateOf(ImageExportFormat.JPEG) }
    var quality by remember { mutableStateOf(85f) }
    var showAfterPreview by remember { mutableStateOf(true) }

    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var savedFilePathNote by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            originalPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
            processedOutcome?.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    fun loadImageFromUri(uri: Uri) {
        isProcessing = true
        errorMessage = null
        savedFilePathNote = null

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val infoRes = ImageToolsEngine.inspectUri(context, uri)
                if (infoRes.isFailure) return@withContext Result.failure<Pair<InspectedImageInfo, Bitmap?>>(
                    infoRes.exceptionOrNull() ?: IllegalStateException("Inspect failed")
                )
                val info = infoRes.getOrThrow()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = ImageToolsEngine.calculateSampleSize(bounds.outWidth, bounds.outHeight, 960)
                }
                val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                val oriented = if (raw != null) {
                    val rotated = ImageToolsEngine.applyExifOrientation(raw, info.exifOrientation)
                    if (rotated !== raw && !raw.isRecycled) raw.recycle()
                    rotated
                } else null
                Result.success(info to oriented)
            }

            isProcessing = false
            result.onSuccess { (info, previewBmp) ->
                originalPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
                processedOutcome?.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
                processedOutcome = null

                inspectedInfo = info
                originalPreviewBitmap = previewBmp
                widthInput = info.width.toString()
                heightInput = info.height.toString()
                selectedFormat = when {
                    info.mimeType.contains("png", true) -> ImageExportFormat.PNG
                    info.mimeType.contains("webp", true) -> ImageExportFormat.WEBP
                    else -> ImageExportFormat.JPEG
                }
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: Strings.get(currentLang, "image_load_error")
            }
        }
    }

    LaunchedEffect(initialImageUri) {
        if (!initialImageUri.isNullOrBlank()) {
            loadImageFromUri(Uri.parse(initialImageUri))
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) loadImageFromUri(uri)
    }

    fun runProcessing() {
        val info = inspectedInfo ?: return
        val targetW = widthInput.toIntOrNull()
        val targetH = heightInput.toIntOrNull()
        if (targetW == null || targetH == null || targetW < ImageToolsEngine.MIN_DIMENSION || targetH < ImageToolsEngine.MIN_DIMENSION) {
            errorMessage = Strings.get(currentLang, "image_invalid_dimensions")
            return
        }
        val clampedW = targetW.coerceIn(ImageToolsEngine.MIN_DIMENSION, ImageToolsEngine.MAX_DIMENSION)
        val clampedH = targetH.coerceIn(ImageToolsEngine.MIN_DIMENSION, ImageToolsEngine.MAX_DIMENSION)
        widthInput = clampedW.toString()
        heightInput = clampedH.toString()

        isProcessing = true
        errorMessage = null
        savedFilePathNote = null

        scope.launch {
            val outcomeRes = withContext(Dispatchers.IO) {
                ImageToolsEngine.processImage(
                    context = context,
                    info = info,
                    targetWidth = clampedW,
                    targetHeight = clampedH,
                    format = selectedFormat,
                    quality = quality.toInt()
                )
            }
            isProcessing = false
            outcomeRes.onSuccess { newOutcome ->
                processedOutcome?.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
                processedOutcome = newOutcome
                showAfterPreview = true
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: Strings.get(currentLang, "image_process_error")
            }
        }
    }

    Scaffold(
        containerColor = Color(0xFF090D16),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = Strings.get(currentLang, "image_tools_title"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = Strings.get(currentLang, "image_tools_subtitle"),
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("image_tools_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
                    }
                },
                actions = {
                    TextButton(onClick = onOpenMockup, modifier = Modifier.testTag("open_mockup_from_image_tools")) {
                        Icon(Icons.Default.Devices, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(Strings.get(currentLang, "mockup_short"), color = Color(0xFF00E5FF), fontSize = 12.sp)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF090D16))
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
            // Select Image Button (Zero storage permissions via Android Photo Picker)
            Button(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("pick_image_button")
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = Color(0xFF0F172A))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (inspectedInfo == null) Strings.get(currentLang, "select_image") else Strings.get(currentLang, "change_image"),
                    color = Color(0xFF0F172A),
                    fontWeight = FontWeight.Bold
                )
            }

            if (isProcessing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF00E5FF)
                )
            }

            if (errorMessage != null) {
                Surface(
                    color = Color(0xFF3B0D12),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage!!,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            val info = inspectedInfo
            if (info == null) {
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.PhotoSizeSelectLarge, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(44.dp))
                        Text(
                            text = Strings.get(currentLang, "image_tools_empty_title"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = Strings.get(currentLang, "image_tools_empty_desc"),
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // Image Info Card
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("image_info_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = Strings.get(currentLang, "image_info_heading"),
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        InfoLine(Strings.get(currentLang, "file_name_label"), info.displayName)
                        InfoLine(Strings.get(currentLang, "format_label"), info.mimeType)
                        InfoLine(Strings.get(currentLang, "dimensions_label"), "${info.width} × ${info.height} px (${info.aspectRatioLabel})")
                        InfoLine(Strings.get(currentLang, "file_size"), Formatter.formatShortFileSize(context, info.fileSizeBytes))
                        InfoLine(
                            Strings.get(currentLang, "transparency_label"),
                            if (info.hasAlpha) Strings.get(currentLang, "yes_label") else Strings.get(currentLang, "no_label")
                        )
                    }
                }

                // Resize Controls Card
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Strings.get(currentLang, "resize_section_title"),
                                color = Color(0xFF38BDF8),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = Strings.get(currentLang, "aspect_ratio_lock"),
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.sp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = aspectRatioLocked,
                                    onCheckedChange = { locked ->
                                        aspectRatioLocked = locked
                                        if (locked) {
                                            widthInput.toIntOrNull()?.let { w ->
                                                heightInput = ImageToolsEngine.calculateAspectLockedHeight(w, info.width, info.height).toString()
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("aspect_lock_switch")
                                )
                            }
                        }

                        // Presets Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = widthInput == info.width.toString() && heightInput == info.height.toString(),
                                onClick = {
                                    widthInput = info.width.toString()
                                    heightInput = info.height.toString()
                                },
                                label = { Text("${Strings.get(currentLang, "original_label")} (${info.width}×${info.height})", fontSize = 11.sp) }
                            )
                            ImageToolsEngine.standardPresets.forEach { preset ->
                                FilterChip(
                                    selected = widthInput == preset.width.toString() && heightInput == preset.height.toString(),
                                    onClick = {
                                        widthInput = preset.width.toString()
                                        heightInput = if (aspectRatioLocked) {
                                            ImageToolsEngine.calculateAspectLockedHeight(preset.width, info.width, info.height).toString()
                                        } else {
                                            preset.height.toString()
                                        }
                                    },
                                    label = { Text(preset.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        // Custom Width & Height Inputs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = widthInput,
                                onValueChange = { next ->
                                    val digits = next.filter { it.isDigit() }
                                    widthInput = digits
                                    if (aspectRatioLocked) {
                                        digits.toIntOrNull()?.let { w ->
                                            if (w >= ImageToolsEngine.MIN_DIMENSION) {
                                                heightInput = ImageToolsEngine.calculateAspectLockedHeight(w, info.width, info.height).toString()
                                            }
                                        }
                                    }
                                },
                                label = { Text(Strings.get(currentLang, "width_px")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF00E5FF),
                                    unfocusedBorderColor = Color(0xFF334155),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("resize_width_input")
                            )

                            OutlinedTextField(
                                value = heightInput,
                                onValueChange = { next ->
                                    val digits = next.filter { it.isDigit() }
                                    heightInput = digits
                                    if (aspectRatioLocked) {
                                        digits.toIntOrNull()?.let { h ->
                                            if (h >= ImageToolsEngine.MIN_DIMENSION) {
                                                widthInput = ImageToolsEngine.calculateAspectLockedWidth(h, info.width, info.height).toString()
                                            }
                                        }
                                    }
                                },
                                label = { Text(Strings.get(currentLang, "height_px")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFF00E5FF),
                                    unfocusedBorderColor = Color(0xFF334155),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("resize_height_input")
                            )
                        }
                    }
                }

                // Format & Compression Quality Card
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = Strings.get(currentLang, "compression_section_title"),
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ImageExportFormat.values().forEach { fmt ->
                                FilterChip(
                                    selected = selectedFormat == fmt,
                                    onClick = { selectedFormat = fmt },
                                    label = { Text(fmt.label, fontSize = 12.sp) },
                                    modifier = Modifier.testTag("format_chip_${fmt.name.lowercase()}")
                                )
                            }
                        }

                        if (selectedFormat.supportsQuality) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = Strings.get(currentLang, "quality_label"),
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = "${quality.toInt()}%",
                                        color = Color(0xFF00E5FF),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                                Slider(
                                    value = quality,
                                    onValueChange = { quality = it },
                                    valueRange = 10f..100f,
                                    steps = 8,
                                    modifier = Modifier.testTag("compression_quality_slider")
                                )
                            }
                        } else {
                            Text(
                                text = Strings.get(currentLang, "png_lossless_note"),
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }

                        Button(
                            onClick = { runProcessing() },
                            enabled = !isProcessing,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("process_image_button")
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = Color(0xFF0F172A))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Strings.get(currentLang, "apply_resize_compress"),
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Before / After Preview & Export Card
                val outcome = processedOutcome
                val shownBitmap = if (showAfterPreview && outcome != null) outcome.previewBitmap else originalPreviewBitmap
                if (shownBitmap != null) {
                    Surface(
                        color = Color(0xFF131D31),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (outcome != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = !showAfterPreview,
                                        onClick = { showAfterPreview = false },
                                        label = { Text(Strings.get(currentLang, "before_label"), fontSize = 12.sp) }
                                    )
                                    FilterChip(
                                        selected = showAfterPreview,
                                        onClick = { showAfterPreview = true },
                                        label = { Text(Strings.get(currentLang, "after_label"), fontSize = 12.sp) }
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 180.dp, max = 260.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF090D16)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = shownBitmap.asImageBitmap(),
                                    contentDescription = Strings.get(currentLang, "image_preview"),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            if (outcome != null) {
                                val delta = outcome.sizeDeltaPercent
                                val deltaText = if (delta >= 0.0) {
                                    String.format(Locale.US, "%.1f%% %s", delta, Strings.get(currentLang, "smaller_label"))
                                } else {
                                    String.format(Locale.US, "+%.1f%% %s", abs(delta), Strings.get(currentLang, "larger_label"))
                                }

                                Surface(
                                    color = Color(0xFF0F172A),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        InfoLine(
                                            Strings.get(currentLang, "original_size_label"),
                                            "${Formatter.formatShortFileSize(context, outcome.originalBytes)} (${info.width}×${info.height})"
                                        )
                                        InfoLine(
                                            Strings.get(currentLang, "output_size_label"),
                                            "${Formatter.formatShortFileSize(context, outcome.compressedBytes)} (${outcome.outputWidth}×${outcome.outputHeight})"
                                        )
                                        InfoLine(Strings.get(currentLang, "size_change_label"), deltaText)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val savedRes = withContext(Dispatchers.IO) {
                                                    ImageToolsEngine.saveProcessedImage(context, outcome, info.displayName)
                                                }
                                                savedRes.onSuccess { file ->
                                                    savedFilePathNote = file.name
                                                    Toast.makeText(context, Strings.get(currentLang, "image_saved_separately"), Toast.LENGTH_LONG).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.localizedMessage ?: "Save failed", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("save_processed_image_button")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF0F172A))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(Strings.get(currentLang, "save_copy"), color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                                    }

                                    Button(
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    val file = withContext(Dispatchers.IO) {
                                                        ImageToolsEngine.writeShareTempFile(context, outcome)
                                                    }
                                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = outcome.format.mimeType
                                                        putExtra(Intent.EXTRA_STREAM, uri)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    ExternalIntentService.shareChooser(
                                                        context = context,
                                                        intent = shareIntent,
                                                        chooserTitle = Strings.get(currentLang, "share"),
                                                        fallbackMessage = Strings.get(currentLang, "no_app_for_link")
                                                    )
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFA855F7)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("share_processed_image_button")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(Strings.get(currentLang, "share"), color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (savedFilePathNote != null) {
                                    Text(
                                        text = "${Strings.get(currentLang, "saved_new_file_note")}: $savedFilePathNote",
                                        color = Color(0xFF00E676),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = Color(0xFF94A3B8), fontSize = 12.sp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(text = value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
