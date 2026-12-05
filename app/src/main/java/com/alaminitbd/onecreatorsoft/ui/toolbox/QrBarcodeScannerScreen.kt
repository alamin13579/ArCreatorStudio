package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.services.ClipboardService
import com.alaminitbd.onecreatorsoft.services.ExternalIntentService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QrBarcodeScannerScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val duplicateFilter = remember { ScanDuplicateFilter() }
    var scanResult by remember { mutableStateOf<ScanDecodeResult?>(null) }
    var imageScanMessage by remember { mutableStateOf<String?>(null) }
    var isDecodingImage by remember { mutableStateOf(false) }

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var isTorchEnabled by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    var pendingOpenUrl by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isDecodingImage = true
        imageScanMessage = null
        scope.launch {
            val decodeOutcome = withContext(Dispatchers.IO) {
                ZxingBarcodeDecoder.decodeUri(context, uri)
            }
            isDecodingImage = false
            decodeOutcome.onSuccess { found ->
                if (found != null) {
                    scanResult = found
                } else {
                    imageScanMessage = Strings.get(currentLang, "scanner_no_code_in_image")
                }
            }.onFailure { err ->
                imageScanMessage = err.localizedMessage ?: Strings.get(currentLang, "scanner_image_error")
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
                            text = Strings.get(currentLang, "scanner_title"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = Strings.get(currentLang, "scanner_subtitle"),
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("scanner_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = Strings.get(currentLang, "back"),
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    if (hasCameraPermission && hasFlashUnit) {
                        IconButton(
                            onClick = {
                                val next = !isTorchEnabled
                                cameraRef?.cameraControl?.enableTorch(next)
                                isTorchEnabled = next
                            },
                            modifier = Modifier.testTag("scanner_torch_button")
                        ) {
                            Icon(
                                imageVector = if (isTorchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = Strings.get(currentLang, "toggle_torch"),
                                tint = if (isTorchEnabled) Color(0xFFFACC15) else Color.White
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("scanner_pick_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = Strings.get(currentLang, "scan_from_image"),
                            tint = Color(0xFF00E5FF)
                        )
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (hasCameraPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.Black)
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(22.dp))
                ) {
                    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                    val mainExecutor = remember { ContextCompat.getMainExecutor(context) }

                    val currentScanPaused by rememberUpdatedState(scanResult != null)

                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                providerFuture.addListener({
                                    try {
                                        val provider = providerFuture.get()
                                        val preview = Preview.Builder().build().also {
                                            it.surfaceProvider = surfaceProvider
                                        }
                                        val analysis = ImageAnalysis.Builder()
                                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                            .build()
                                            .also { imageAnalysis ->
                                                imageAnalysis.setAnalyzer(
                                                    analysisExecutor,
                                                    CameraXBarcodeAnalyzer(
                                                        duplicateFilter = duplicateFilter,
                                                        isScanningPaused = { currentScanPaused },
                                                        onDecoded = { decoded ->
                                                            mainExecutor.execute {
                                                                scanResult = decoded
                                                                imageScanMessage = null
                                                            }
                                                        }
                                                    )
                                                )
                                            }
                                        provider.unbindAll()
                                        val boundCamera = provider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            analysis
                                        )
                                        cameraRef = boundCamera
                                        hasFlashUnit = boundCamera.cameraInfo.hasFlashUnit()
                                        cameraError = null
                                    } catch (e: Exception) {
                                        Log.e("QrBarcodeScannerScreen", "Failed to bind CameraX", e)
                                        cameraError = e.localizedMessage ?: Strings.get(currentLang, "camera_unavailable_error")
                                    }
                                }, mainExecutor)
                            }
                        }
                    )

                    DisposableEffect(Unit) {
                        onDispose {
                            runCatching {
                                cameraRef?.cameraControl?.enableTorch(false)
                                ProcessCameraProvider.getInstance(context).get().unbindAll()
                            }
                            analysisExecutor.shutdownNow()
                        }
                    }

                    // Viewfinder Mask & Neon Corner Brackets
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    ) {
                        val boxSize = minOf(size.width, size.height) * 0.68f
                        val left = (size.width - boxSize) / 2f
                        val top = (size.height - boxSize) / 2f
                        drawRect(color = Color.Black.copy(alpha = 0.48f))
                        drawRoundRect(
                            color = Color.Transparent,
                            topLeft = Offset(left, top),
                            size = Size(boxSize, boxSize),
                            cornerRadius = CornerRadius(24f, 24f),
                            blendMode = BlendMode.Clear
                        )
                        val stroke = 6f
                        val corner = 42f
                        val bracketColor = if (scanResult == null) Color(0xFF00E5FF) else Color(0xFF00E676)
                        val rect = Rect(left, top, left + boxSize, top + boxSize)

                        // Top-left
                        drawLine(bracketColor, Offset(rect.left, rect.top + corner), Offset(rect.left, rect.top), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(rect.left, rect.top), Offset(rect.left + corner, rect.top), stroke, StrokeCap.Round)
                        // Top-right
                        drawLine(bracketColor, Offset(rect.right - corner, rect.top), Offset(rect.right, rect.top), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(rect.right, rect.top), Offset(rect.right, rect.top + corner), stroke, StrokeCap.Round)
                        // Bottom-left
                        drawLine(bracketColor, Offset(rect.left, rect.bottom - corner), Offset(rect.left, rect.bottom), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(rect.left, rect.bottom), Offset(rect.left + corner, rect.bottom), stroke, StrokeCap.Round)
                        // Bottom-right
                        drawLine(bracketColor, Offset(rect.right - corner, rect.bottom), Offset(rect.right, rect.bottom), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(rect.right, rect.bottom), Offset(rect.right, rect.bottom - corner), stroke, StrokeCap.Round)
                    }

                    if (cameraError != null) {
                        Surface(
                            color = Color(0xCC3B0D12),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(20.dp)
                        ) {
                            Text(
                                text = cameraError!!,
                                color = Color.White,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    // Bottom hint pill inside camera viewport
                    Surface(
                        color = Color(0xB30F172A),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                    ) {
                        Text(
                            text = Strings.get(currentLang, "scanner_supported_formats_hint"),
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                // Permission Rationale / Fallback Card (Photo Picker still works offline!)
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color(0x2200E5FF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = null,
                                tint = Color(0xFF00E5FF),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = Strings.get(currentLang, "camera_permission_required"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = Strings.get(currentLang, "scanner_permission_rationale"),
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = Strings.get(currentLang, "grant_permission"),
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(Strings.get(currentLang, "scan_from_image"), color = Color(0xFF38BDF8))
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = {
                                val settingsIntent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                                ExternalIntentService.launchIntent(context, settingsIntent)
                            }
                        ) {
                            Text(Strings.get(currentLang, "open_app_settings"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                        }
                    }
                }
            }

            if (isDecodingImage) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF00E5FF)
                )
            }

            if (imageScanMessage != null) {
                Surface(
                    color = Color(0xFF1E293B),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = imageScanMessage!!,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Decoded Result Card
            val currentResult = scanResult
            if (currentResult != null) {
                val classified = remember(currentResult) {
                    QrScanActionSafety.classify(currentResult.rawText, currentResult.format)
                }

                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFF00E676)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanner_result_card")
                ) {
                    Column(
                        modifier = Modifier
                            .padding(14.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = Color(0x2200E676),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = currentResult.format.displayName,
                                    color = Color(0xFF00E676),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }

                            TextButton(
                                onClick = {
                                    duplicateFilter.reset()
                                    scanResult = null
                                },
                                modifier = Modifier.testTag("scan_again_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(Strings.get(currentLang, "scan_again"), color = Color(0xFF38BDF8), fontSize = 12.sp)
                            }
                        }

                        if (classified.wifiInfo != null) {
                            Surface(
                                color = Color(0xFF0F172A),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${Strings.get(currentLang, "wifi_network_label")}: ${classified.wifiInfo.ssid}",
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "${Strings.get(currentLang, "wifi_security_label")}: ${classified.wifiInfo.encryptionType}",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp
                                    )
                                    if (classified.wifiInfo.password.isNotBlank()) {
                                        Text(
                                            text = "${Strings.get(currentLang, "password_label")}: ${classified.wifiInfo.password}",
                                            color = Color(0xFF00E5FF),
                                            fontSize = 12.sp
                                        )
                                    }
                                    Text(
                                        text = Strings.get(currentLang, "wifi_manual_connect_note"),
                                        color = Color(0xFF64748B),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        } else {
                            SelectionContainer {
                                Text(
                                    text = classified.displayText,
                                    color = Color.White,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        if (classified.blockedReason != null) {
                            Text(
                                text = classified.blockedReason,
                                color = Color(0xFFFACC15),
                                fontSize = 11.sp
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    ClipboardService.copyText(context, currentResult.rawText)
                                    Toast.makeText(context, Strings.get(currentLang, "copied"), Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("copy_scan_result_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(Strings.get(currentLang, "copy"), color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                            }

                            if (classified.kind == ScannedPayloadKind.SAFE_WEB_URL && classified.safeLaunchUrl != null) {
                                OutlinedButton(
                                    onClick = { pendingOpenUrl = classified.safeLaunchUrl },
                                    border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("open_scanned_url_button")
                                ) {
                                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(Strings.get(currentLang, "open_link"), color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Explicit URL confirmation dialog before leaving the app
    val confirmUrl = pendingOpenUrl
    if (confirmUrl != null) {
        AlertDialog(
            onDismissRequest = { pendingOpenUrl = null },
            containerColor = Color(0xFF0F172A),
            icon = {
                Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFFFACC15))
            },
            title = {
                Text(
                    text = Strings.get(currentLang, "confirm_open_scanned_url_title"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = Strings.get(currentLang, "confirm_open_scanned_url_desc"),
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                    Text(
                        text = confirmUrl,
                        color = Color(0xFF00E5FF),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingOpenUrl = null
                        ExternalIntentService.openUrl(
                            context = context,
                            url = confirmUrl,
                            fallbackMessage = Strings.get(currentLang, "no_app_for_link")
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
                ) {
                    Text(Strings.get(currentLang, "open_link"), color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingOpenUrl = null }) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            }
        )
    }
}
