package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageMockupScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var renderedMockup by remember { mutableStateOf<Bitmap?>(null) }
    var selectedLayout by remember { mutableStateOf(MockupLayoutPreset.SOCIAL_POST) }
    var selectedBg by remember { mutableStateOf(ImageMockupEngine.backgrounds.first()) }
    var paddingPx by remember { mutableStateOf(72f) }
    var cornerRadiusPx by remember { mutableStateOf(36f) }
    var dropShadow by remember { mutableStateOf(true) }
    var captionText by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            sourceBitmap?.let { if (!it.isRecycled) it.recycle() }
            renderedMockup?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    LaunchedEffect(sourceBitmap, selectedLayout, selectedBg, paddingPx, cornerRadiusPx, dropShadow, captionText) {
        val src = sourceBitmap
        if (src != null && !src.isRecycled) {
            val config = MockupRenderConfig(
                layout = selectedLayout,
                background = selectedBg,
                paddingPx = paddingPx.toInt(),
                cornerRadiusPx = cornerRadiusPx.toInt(),
                dropShadow = dropShadow,
                captionText = captionText
            )
            val newBitmap = withContext(Dispatchers.Default) {
                ImageMockupEngine.renderMockup(src, config)
            }
            val old = renderedMockup
            renderedMockup = newBitmap
            if (old != null && old !== newBitmap && !old.isRecycled) {
                old.recycle()
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        errorMessage = null
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val info = ImageToolsEngine.inspectUri(context, uri).getOrThrow()
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = ImageToolsEngine.calculateSampleSize(bounds.outWidth, bounds.outHeight, 1280)
                    }
                    val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                        ?: throw IllegalStateException("Could not decode image")
                    val oriented = ImageToolsEngine.applyExifOrientation(raw, info.exifOrientation)
                    if (oriented !== raw && !raw.isRecycled) raw.recycle()
                    oriented
                }
            }
            loaded.onSuccess { bmp ->
                val old = sourceBitmap
                sourceBitmap = bmp
                if (old != null && old !== bmp && !old.isRecycled) old.recycle()
            }.onFailure { err ->
                errorMessage = err.localizedMessage ?: Strings.get(currentLang, "image_load_error")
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
                            text = Strings.get(currentLang, "mockup_tools_title"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = Strings.get(currentLang, "mockup_lightweight_note"),
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("mockup_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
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
                    .height(48.dp)
                    .testTag("mockup_pick_image_button")
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = Color(0xFF0F172A))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (sourceBitmap == null) Strings.get(currentLang, "select_image") else Strings.get(currentLang, "change_image"),
                    color = Color(0xFF0F172A),
                    fontWeight = FontWeight.Bold
                )
            }

            if (errorMessage != null) {
                Surface(color = Color(0xFF3B0D12), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(errorMessage!!, color = Color(0xFFFCA5A5), fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                }
            }

            // Preview Surface
            val preview = renderedMockup
            Surface(
                color = Color(0xFF131D31),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (preview != null) {
                    Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            bitmap = preview.asImageBitmap(),
                            contentDescription = Strings.get(currentLang, "mockup_preview"),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 300.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "${selectedLayout.displayName} • ${preview.width}×${preview.height} px",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Devices, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(40.dp))
                        Text(
                            text = Strings.get(currentLang, "mockup_empty_title"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = Strings.get(currentLang, "mockup_empty_desc"),
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Layout Presets
            Surface(
                color = Color(0xFF131D31),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(Strings.get(currentLang, "mockup_layout_label"), color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MockupLayoutPreset.values().forEach { layout ->
                            FilterChip(
                                selected = selectedLayout == layout,
                                onClick = { selectedLayout = layout },
                                label = { Text(layout.displayName, fontSize = 11.sp) }
                            )
                        }
                    }

                    Text(Strings.get(currentLang, "mockup_background_label"), color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ImageMockupEngine.backgrounds.forEach { bg ->
                            val isSel = selectedBg == bg
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFF1E293B) else Color(0xFF0F172A))
                                    .border(
                                        width = if (isSel) 2.dp else 1.dp,
                                        color = if (isSel) Color(0xFF00E5FF) else Color(0xFF334155),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { selectedBg = bg }
                                    .padding(vertical = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(Color(bg.startColor), Color(bg.endColor))))
                                        .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(bg.label, color = Color.White, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(Strings.get(currentLang, "padding_label"), color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        Text("${paddingPx.toInt()} px", color = Color(0xFF00E5FF), fontSize = 12.sp)
                    }
                    Slider(value = paddingPx, onValueChange = { paddingPx = it }, valueRange = 24f..140f)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(Strings.get(currentLang, "corner_radius_label"), color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        Text("${cornerRadiusPx.toInt()} px", color = Color(0xFF00E5FF), fontSize = 12.sp)
                    }
                    Slider(value = cornerRadiusPx, onValueChange = { cornerRadiusPx = it }, valueRange = 0f..64f)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(Strings.get(currentLang, "drop_shadow_label"), color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        Switch(checked = dropShadow, onCheckedChange = { dropShadow = it })
                    }

                    OutlinedTextField(
                        value = captionText,
                        onValueChange = { captionText = it },
                        label = { Text(Strings.get(currentLang, "mockup_caption_optional")) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF00E5FF),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (preview != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    ImageMockupEngine.saveMockupPng(context, preview, selectedLayout)
                                }
                                res.onSuccess { file ->
                                    Toast.makeText(context, "${Strings.get(currentLang, "saved")}: ${file.name}", Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.localizedMessage ?: "Save failed", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_mockup_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF0F172A))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(Strings.get(currentLang, "save_as_png"), color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                runCatching {
                                    val shareFile = withContext(Dispatchers.IO) {
                                        ImageMockupEngine.writeMockupShareFile(context, preview)
                                    }
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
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
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_mockup_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(Strings.get(currentLang, "share"), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
