package com.alaminitbd.onecreatorsoft.ui.script

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.camera.RecordingState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartTeleprompterComponent(
    currentLang: AppLanguage = AppLanguage.ENGLISH,
    title: String,
    content: String,
    language: String,
    initialScrollPosition: Float = 0f,
    onPositionChanged: (Float) -> Unit,
    teleprompterViewModel: TeleprompterStudioViewModel = viewModel(),
    onBack: () -> Unit,
    onNavigateToVideoEditor: (String) -> Unit = {},
    onNavigateToProjects: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val uiState by teleprompterViewModel.uiState.collectAsStateWithLifecycle()

    // Dedicated Teleprompter Hardware Recorder (completely independent from CameraStudio)
    val recorderController = remember(context, lifecycleOwner) {
        TeleprompterRecorderController(context, lifecycleOwner)
    }
    DisposableEffect(recorderController) {
        onDispose {
            recorderController.release()
        }
    }

    val recordingState by recorderController.recordingState.collectAsStateWithLifecycle()
    val recordedDurationMs by recorderController.recordedDurationMs.collectAsStateWithLifecycle()
    val isAudioEnabled by recorderController.isAudioEnabled.collectAsStateWithLifecycle()
    val storageWarning by recorderController.storageWarning.collectAsStateWithLifecycle()

    // Permissions checked & requested ONLY when Camera Mode / Recording is requested
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var showPermissionHint by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val camGranted = perms[Manifest.permission.CAMERA] ?: hasCameraPermission
        val micGranted = perms[Manifest.permission.RECORD_AUDIO] ?: hasAudioPermission
        hasCameraPermission = camGranted
        hasAudioPermission = micGranted
        if (camGranted) {
            showPermissionHint = false
            teleprompterViewModel.setCameraModeEnabled(true)
        } else {
            showPermissionHint = true
            teleprompterViewModel.setCameraModeEnabled(false)
        }
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    // Bind / unbind preview cleanly when Camera Mode is toggled
    LaunchedEffect(uiState.isCameraModeEnabled, hasCameraPermission, previewViewRef) {
        if (uiState.isCameraModeEnabled && hasCameraPermission) {
            previewViewRef?.let { pv ->
                recorderController.initializePreview(pv)
            }
        } else if (!uiState.isCameraModeEnabled && recordingState == RecordingState.IDLE) {
            recorderController.deactivateCameraPreview()
        }
    }

    // Teleprompter Config States
    var scrollSpeed by remember { mutableStateOf(3.0f) } // 0.5 to 10.0
    var fontSizeSp by remember { mutableStateOf(28f) } // 16 to 54
    var textAlign by remember { mutableStateOf(TextAlign.Center) }
    var lineSpacing by remember { mutableStateOf(1.5f) }
    var isMirrored by remember { mutableStateOf(false) }
    var isFullScreen by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var textColorIndex by remember { mutableStateOf(0) }
    var bgColorIndex by remember { mutableStateOf(0) }
    var bgOpacity by remember { mutableStateOf(0.85f) }
    var overlayOpacity by remember { mutableStateOf(0.55f) }
    var topBottomMarginDp by remember { mutableStateOf(120.dp) }
    var showPerformanceCues by remember { mutableStateOf(true) }

    // Automatically adjust overlay opacity when switching into Camera Mode if user hasn't lowered it
    LaunchedEffect(uiState.isCameraModeEnabled) {
        if (uiState.isCameraModeEnabled && bgOpacity > 0.75f) {
            // keep overlayOpacity separate so pure reading opacity stays intact
        }
    }

    val textColors = listOf(Color.White, Color(0xFF00E676), Color(0xFF00E5FF), Color(0xFFFFB300), Color(0xFFFF1744))
    val bgColors = listOf(Color(0xFF090D16), Color.Black, Color(0xFF1E1B4B), Color(0xFF0F172A), Color(0xFF311026))

    val effectiveOpacity = if (uiState.isCameraModeEnabled && hasCameraPermission) overlayOpacity else bgOpacity
    val activeTextColor = textColors[textColorIndex]
    val activeBgColor = bgColors[bgColorIndex].copy(alpha = effectiveOpacity)

    val scrollState = rememberScrollState()

    // Keep screen awake during auto-scroll OR active recording
    val keepScreenOn = uiState.isAutoScrolling ||
        recordingState == RecordingState.RECORDING ||
        recordingState == RecordingState.PAUSED ||
        uiState.isCountingDown
    DisposableEffect(keepScreenOn) {
        val window = (context as? android.app.Activity)?.window
        if (keepScreenOn) {
            window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Restore initial scroll position once
    LaunchedEffect(initialScrollPosition) {
        if (initialScrollPosition > 0f) {
            try {
                scrollState.scrollTo((initialScrollPosition * scrollState.maxValue).roundToInt())
            } catch (_: Exception) {}
        }
    }

    // Lifecycle-aware frame-based auto-scroll loop
    LaunchedEffect(uiState.isAutoScrolling, scrollSpeed) {
        if (!uiState.isAutoScrolling) {
            val currentPos = if (scrollState.maxValue > 0) scrollState.value.toFloat() / scrollState.maxValue else 0f
            onPositionChanged(currentPos)
            return@LaunchedEffect
        }

        var lastFrameNanos = 0L
        var lastPersistTime = System.currentTimeMillis()
        val basePixelsPerSec = 50f // Smooth 50px/sec at 1.0x

        while (uiState.isAutoScrolling) {
            val dt = withFrameNanos { nowNanos ->
                val delta = if (lastFrameNanos != 0L) (nowNanos - lastFrameNanos) / 1_000_000_000f else 0f
                lastFrameNanos = nowNanos
                delta
            }

            if (dt > 0f) {
                val distance = dt * scrollSpeed * basePixelsPerSec
                if (scrollState.value + distance >= scrollState.maxValue) {
                    scrollState.scrollTo(scrollState.maxValue)
                    teleprompterViewModel.setAutoScrolling(false)
                } else {
                    scrollState.scrollBy(distance)
                }
            }

            val now = System.currentTimeMillis()
            if (now - lastPersistTime >= 1000L) {
                lastPersistTime = now
                val currentPos = if (scrollState.maxValue > 0) scrollState.value.toFloat() / scrollState.maxValue else 0f
                onPositionChanged(currentPos)
            }
        }

        val finalPos = if (scrollState.maxValue > 0) scrollState.value.toFloat() / scrollState.maxValue else 0f
        onPositionChanged(finalPos)
    }

    // Countdown & recording start helper
    var countdownJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun toggleCameraMode() {
        if (recordingState != RecordingState.IDLE) return
        if (!uiState.isCameraModeEnabled) {
            val camGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            hasCameraPermission = camGranted
            hasAudioPermission = micGranted
            if (!camGranted) {
                cameraPermissionLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                )
            } else {
                showPermissionHint = false
                teleprompterViewModel.setCameraModeEnabled(true)
            }
        } else {
            teleprompterViewModel.setCameraModeEnabled(false)
        }
    }

    fun startTeleprompterRecordingFlow() {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
            return
        }
        if (recordingState != RecordingState.IDLE || uiState.isCountingDown) return

        countdownJob?.cancel()
        countdownJob = scope.launch {
            teleprompterViewModel.setCountdownState(isCountingDown = true, countdownValue = 3)
            for (sec in 3 downTo 1) {
                teleprompterViewModel.setCountdownState(isCountingDown = true, countdownValue = sec)
                delay(1000L)
            }
            teleprompterViewModel.setCountdownState(isCountingDown = false, countdownValue = 0)

            val defaultProjName = "${Strings.get(currentLang, "teleprompter_capture_project")}: ${title.take(24)}"
            val projectId = teleprompterViewModel.resolveOrCreateTeleprompterProjectId(
                defaultProjectName = defaultProjName,
                languageCode = currentLang.code
            ) ?: "teleprompter_default"

            recorderController.startRecording(
                projectId = projectId,
                hasAudioPermission = hasAudioPermission,
                onRecordingStarted = {
                    teleprompterViewModel.onRecordingLifecycleEvent(RecordingState.RECORDING)
                },
                onRecordingPaused = {
                    teleprompterViewModel.onRecordingLifecycleEvent(RecordingState.PAUSED)
                },
                onRecordingResumed = {
                    teleprompterViewModel.onRecordingLifecycleEvent(RecordingState.RECORDING)
                },
                onRecordingCompleted = { result ->
                    teleprompterViewModel.onRecordingCompleted(result)
                },
                onRecordingError = { errMsg ->
                    teleprompterViewModel.onRecordingFailed()
                    Toast.makeText(context, errMsg, Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    BackHandler {
        when {
            uiState.isCountingDown -> {
                countdownJob?.cancel()
                teleprompterViewModel.setCountdownState(isCountingDown = false, countdownValue = 0)
            }
            recordingState == RecordingState.RECORDING || recordingState == RecordingState.PAUSED -> {
                recorderController.stopRecording()
            }
            isFullScreen -> {
                isFullScreen = false
            }
            else -> onBack()
        }
    }

    val isRtl = language == "ar" || language == "ur"
    val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090D16))
        ) {
            // Layer 1: CameraX Preview (NEVER mirrored by Teleprompter Glass Rig transform)
            if (uiState.isCameraModeEnabled && hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }.also { previewViewRef = it }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Layer 2: Translucent Script Surface
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(activeBgColor)
            ) {
                // Scrolling Script Content ONLY receives the mirror transform
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = if (isMirrored) -1f else 1f
                        }
                        .verticalScroll(scrollState)
                        .padding(horizontal = 24.dp)
                        .padding(top = topBottomMarginDp, bottom = topBottomMarginDp + 64.dp)
                ) {
                    val annotatedContent = remember(content, showPerformanceCues) {
                        if (content.isBlank()) {
                            androidx.compose.ui.text.AnnotatedString("No script content available.")
                        } else if (!showPerformanceCues) {
                            androidx.compose.ui.text.AnnotatedString(PerformanceCueParser.extractSpokenText(content))
                        } else {
                            val builder = androidx.compose.ui.text.AnnotatedString.Builder()
                            var lastIndex = 0
                            val matches = PerformanceCueParser.CUE_REGEX.findAll(content)
                            for (match in matches) {
                                if (match.range.first > lastIndex) {
                                    builder.append(content.substring(lastIndex, match.range.first))
                                }
                                val cueType = PerformanceCueType.fromTag(match.value)
                                val cueColor = if (cueType != null) Color(cueType.colorHex) else Color(0xFF00E5FF)
                                builder.pushStyle(
                                    androidx.compose.ui.text.SpanStyle(
                                        color = cueColor,
                                        fontWeight = FontWeight.ExtraBold,
                                        background = cueColor.copy(alpha = 0.25f)
                                    )
                                )
                                builder.append(match.value)
                                builder.pop()
                                lastIndex = match.range.last + 1
                            }
                            if (lastIndex < content.length) {
                                builder.append(content.substring(lastIndex))
                            }
                            builder.toAnnotatedString()
                        }
                    }

                    SelectionContainer {
                        Text(
                            text = annotatedContent,
                            fontSize = fontSizeSp.sp,
                            color = activeTextColor,
                            textAlign = textAlign,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (fontSizeSp * lineSpacing).sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Center Reading Guide Reticle Line (unmirrored)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .align(Alignment.Center)
                        .background(Color(0xFFFF1744).copy(alpha = 0.5f))
                )
            }

            // Layer 3: Unmirrored Controls, Status, Countdown & Toolbars
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                if (!isFullScreen) {
                    Surface(
                        color = Color(0xFF0F172A).copy(alpha = 0.92f),
                        shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                        border = BorderStroke(1.dp, Color(0xFF334155)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (recordingState == RecordingState.RECORDING || recordingState == RecordingState.PAUSED) {
                                            recorderController.stopRecording()
                                        } else {
                                            onBack()
                                        }
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("teleprompter_back_button")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = Strings.get(currentLang, "back"),
                                        tint = Color.White
                                    )
                                }
                                Text(
                                    text = title,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                // Dedicated Teleprompter Camera Recording Mode Toggle
                                IconButton(
                                    onClick = { toggleCameraMode() },
                                    enabled = recordingState == RecordingState.IDLE,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("teleprompter_camera_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isCameraModeEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                        contentDescription = Strings.get(currentLang, "teleprompter_camera_mode"),
                                        tint = if (uiState.isCameraModeEnabled) Color(0xFF00E676) else Color(0xFF94A3B8)
                                    )
                                }

                                if (uiState.isCameraModeEnabled && hasCameraPermission) {
                                    IconButton(
                                        onClick = { previewViewRef?.let { recorderController.flipCamera(it) } },
                                        enabled = recordingState == RecordingState.IDLE,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("teleprompter_flip_camera_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Cameraswitch,
                                            contentDescription = "Flip Camera",
                                            tint = if (recordingState == RecordingState.IDLE) Color.White else Color(0xFF475569)
                                        )
                                    }

                                    IconButton(
                                        onClick = { recorderController.toggleAudio() },
                                        enabled = recordingState == RecordingState.IDLE,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("teleprompter_audio_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (isAudioEnabled && hasAudioPermission) Icons.Default.Mic else Icons.Default.MicOff,
                                            contentDescription = "Toggle Microphone",
                                            tint = if (isAudioEnabled && hasAudioPermission) Color(0xFF38BDF8) else Color(0xFFFF5252)
                                        )
                                    }
                                }

                                // Reset Position
                                IconButton(
                                    onClick = { scope.launch { scrollState.scrollTo(0) } },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.FirstPage,
                                        contentDescription = "Reset",
                                        tint = Color(0xFF00E5FF)
                                    )
                                }

                                // Fullscreen
                                IconButton(
                                    onClick = { isFullScreen = true },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Fullscreen,
                                        contentDescription = "Fullscreen",
                                        tint = Color.White
                                    )
                                }

                                // Settings Sheet
                                IconButton(
                                    onClick = { showSettingsSheet = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("teleprompter_settings_button")
                                ) {
                                    Icon(
                                        Icons.Default.Tune,
                                        contentDescription = Strings.get(currentLang, "settings"),
                                        tint = Color(0xFF00E676)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        contentAlignment = Alignment.TopEnd
                    ) {
                        IconButton(
                            onClick = { isFullScreen = false },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                Icons.Default.FullscreenExit,
                                contentDescription = "Exit Fullscreen",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Live Recording Pill
                if (recordingState == RecordingState.RECORDING || recordingState == RecordingState.PAUSED) {
                    val totalSecs = recordedDurationMs / 1000
                    val mins = totalSecs / 60
                    val secs = totalSecs % 60
                    val timerText = "%02d:%02d".format(mins, secs)
                    val isRec = recordingState == RecordingState.RECORDING
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.Black.copy(alpha = 0.8f),
                        border = BorderStroke(1.dp, if (isRec) Color(0xFFFF1744) else Color(0xFFFFB703)),
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(top = 8.dp)
                            .testTag("teleprompter_recording_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (isRec) Color(0xFFFF1744) else Color(0xFFFFB703))
                            )
                            Text(
                                text = "${if (isRec) "REC" else Strings.get(currentLang, "paused").uppercase()} $timerText",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                // Camera permission hint (non-blocking — script reading remains usable)
                if (showPermissionHint && !hasCameraPermission) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1E293B).copy(alpha = 0.95f),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = Strings.get(currentLang, "teleprompter_camera_permission_hint"),
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    cameraPermissionLauncher.launch(
                                        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                    )
                                }
                            ) {
                                Text(Strings.get(currentLang, "grant_permission"), color = Color(0xFF38BDF8), fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Low storage warning banner
                storageWarning?.let { warning ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF7F1D1D).copy(alpha = 0.92f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
                            Text(warning, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Countdown Overlay (3..2..1)
            if (uiState.isCountingDown) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${uiState.countdownValue}",
                            fontSize = 84.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF00E676)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                countdownJob?.cancel()
                                teleprompterViewModel.setCountdownState(false, 0)
                            },
                            border = BorderStroke(1.dp, Color.White)
                        ) {
                            Text(Strings.get(currentLang, "cancel"), color = Color.White)
                        }
                    }
                }
            }

            // Bottom Floating Play/Pause, Speed, Opacity & Dedicated Recording Controls
            Surface(
                color = Color(0xFF0F172A).copy(alpha = 0.92f),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                border = BorderStroke(1.dp, Color(0xFF334155)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Speed slider & value
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Speed: ${"%.1f".format(scrollSpeed)}x", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Slider(
                            value = scrollSpeed,
                            onValueChange = { scrollSpeed = it },
                            valueRange = 0.5f..10f,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                            colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
                        )
                        Text("Font: ${fontSizeSp.toInt()}sp", color = Color(0xFF00E676), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    if (uiState.isCameraModeEnabled && hasCameraPermission) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = Strings.get(currentLang, "teleprompter_overlay_opacity"),
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                            Slider(
                                value = overlayOpacity,
                                onValueChange = { overlayOpacity = it },
                                valueRange = 0.15f..0.95f,
                                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = Color(0xFF38BDF8))
                            )
                            Text(
                                text = "${(overlayOpacity * 100).roundToInt()}%",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Action Row: Auto-Scroll + Optional Dedicated Camera Record / Pause / Stop
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { teleprompterViewModel.toggleAutoScrolling() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.isAutoScrolling) Color(0xFFFFB703) else Color(0xFF00E676)
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("teleprompter_play_pause_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isAutoScrolling) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isAutoScrolling) "PAUSE" else "AUTO-SCROLL",
                                color = Color.Black,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }

                        if (uiState.isCameraModeEnabled && hasCameraPermission) {
                            when (recordingState) {
                                RecordingState.IDLE -> {
                                    Button(
                                        onClick = { startTeleprompterRecordingFlow() },
                                        enabled = !uiState.isCountingDown,
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF1744)),
                                        shape = RoundedCornerShape(24.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("teleprompter_record_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.FiberManualRecord,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = Strings.get(currentLang, "teleprompter_start_recording"),
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                RecordingState.COUNTDOWN,
                                RecordingState.FINALIZING -> {
                                    Button(
                                        onClick = {},
                                        enabled = false,
                                        colors = ButtonDefaults.buttonColors(disabledContainerColor = Color(0xFF334155)),
                                        shape = RoundedCornerShape(24.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }
                                RecordingState.RECORDING,
                                RecordingState.PAUSED -> {
                                    IconButton(
                                        onClick = {
                                            if (recordingState == RecordingState.RECORDING) {
                                                recorderController.pauseRecording()
                                            } else {
                                                recorderController.resumeRecording()
                                            }
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF1E293B))
                                            .testTag("teleprompter_pause_resume_rec_button")
                                    ) {
                                        Icon(
                                            imageVector = if (recordingState == RecordingState.RECORDING) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (recordingState == RecordingState.RECORDING) "Pause Recording" else "Resume Recording",
                                            tint = Color.White
                                        )
                                    }
                                    Button(
                                        onClick = { recorderController.stopRecording() },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF1744)),
                                        shape = RoundedCornerShape(24.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("teleprompter_stop_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Stop,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = Strings.get(currentLang, "teleprompter_stop_recording"),
                                            color = Color.White,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Settings Bottom Sheet
        if (showSettingsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSettingsSheet = false },
                containerColor = Color(0xFF0F172A)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = Strings.get(currentLang, "tool_teleprompter"),
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )

                    // Font Size Slider
                    Column {
                        Text("Font Size (${fontSizeSp.toInt()}sp)", color = Color(0xFF94A3B8), fontSize = 12.sp)
                        Slider(
                            value = fontSizeSp,
                            onValueChange = { fontSizeSp = it },
                            valueRange = 16f..54f
                        )
                    }

                    // Overlay Opacity Slider
                    Column {
                        Text(
                            text = "${Strings.get(currentLang, "teleprompter_overlay_opacity")} (${((if (uiState.isCameraModeEnabled) overlayOpacity else bgOpacity) * 100).roundToInt()}%)",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                        Slider(
                            value = if (uiState.isCameraModeEnabled) overlayOpacity else bgOpacity,
                            onValueChange = {
                                if (uiState.isCameraModeEnabled) overlayOpacity = it else bgOpacity = it
                            },
                            valueRange = 0.15f..1.0f,
                            modifier = Modifier.testTag("teleprompter_opacity_slider")
                        )
                    }

                    // Synchronize Auto-Scroll with Recording
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Strings.get(currentLang, "teleprompter_sync_scroll"),
                            color = Color.White,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Switch(
                            checked = uiState.syncScrollWithRecording,
                            onCheckedChange = { teleprompterViewModel.setSyncScrollWithRecording(it) },
                            modifier = Modifier.testTag("teleprompter_sync_scroll_switch")
                        )
                    }

                    // Mirror Mode Toggle (applies only to scrolling script text)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mirror Mode (Glass Rig)", color = Color.White, fontSize = 14.sp)
                        Switch(
                            checked = isMirrored,
                            onCheckedChange = { isMirrored = it },
                            modifier = Modifier.testTag("teleprompter_mirror_switch")
                        )
                    }

                    // Performance Cues Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Vocal Performance Cues", color = Color.White, fontSize = 14.sp)
                        Switch(checked = showPerformanceCues, onCheckedChange = { showPerformanceCues = it })
                    }

                    // Text Alignment
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Text Alignment", color = Color.White, fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { textAlign = TextAlign.Start },
                                colors = ButtonDefaults.buttonColors(containerColor = if (textAlign == TextAlign.Start) Color(0xFF00E5FF) else Color(0xFF1E293B))
                            ) { Text("Left", color = Color.Black, fontSize = 11.sp) }
                            Button(
                                onClick = { textAlign = TextAlign.Center },
                                colors = ButtonDefaults.buttonColors(containerColor = if (textAlign == TextAlign.Center) Color(0xFF00E5FF) else Color(0xFF1E293B))
                            ) { Text("Center", color = Color.Black, fontSize = 11.sp) }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        // Post-Recording Review & Video Editor Handoff Dialog
        uiState.reviewResult?.let { result ->
            AlertDialog(
                onDismissRequest = { /* Require deliberate save or discard */ },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF00E676))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(Strings.get(currentLang, "recording_details"), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("File: ${result.file.name}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                        val durSec = result.durationMs / 1000
                        val mins = durSec / 60
                        val secs = durSec % 60
                        Text("${Strings.get(currentLang, "duration")}: %02d:%02d".format(mins, secs), color = Color(0xFF94A3B8), fontSize = 12.sp)

                        val sizeMb = "%.1f MB".format(result.fileSize / (1024f * 1024f))
                        Text("${Strings.get(currentLang, "file_size")}: $sizeMb", color = Color(0xFF94A3B8), fontSize = 12.sp)

                        Text("${Strings.get(currentLang, "resolution")}: ${result.width} x ${result.height}", color = Color(0xFF94A3B8), fontSize = 12.sp)
                    }
                },
                confirmButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (uiState.isSavingMedia) return@Button
                                scope.launch {
                                    val defaultName = "${Strings.get(currentLang, "teleprompter_capture_project")}: ${title.take(24)}"
                                    val pId = teleprompterViewModel.resolveOrCreateTeleprompterProjectId(defaultName, currentLang.code)
                                        ?: return@launch
                                    val saved = teleprompterViewModel.saveReviewedRecording(pId)
                                    if (saved) {
                                        Toast.makeText(context, Strings.get(currentLang, "recording_saved"), Toast.LENGTH_SHORT).show()
                                        onNavigateToVideoEditor(pId)
                                    }
                                }
                            },
                            enabled = !uiState.isSavingMedia,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
                            modifier = Modifier.testTag("teleprompter_save_edit_button")
                        ) {
                            if (uiState.isSavingMedia) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color(0xFF0F172A), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    text = Strings.get(currentLang, "teleprompter_save_and_edit"),
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (uiState.isSavingMedia) return@Button
                                scope.launch {
                                    val defaultName = "${Strings.get(currentLang, "teleprompter_capture_project")}: ${title.take(24)}"
                                    val pId = teleprompterViewModel.resolveOrCreateTeleprompterProjectId(defaultName, currentLang.code)
                                        ?: return@launch
                                    val saved = teleprompterViewModel.saveReviewedRecording(pId)
                                    if (saved) {
                                        Toast.makeText(context, Strings.get(currentLang, "recording_saved"), Toast.LENGTH_SHORT).show()
                                        onNavigateToProjects()
                                    }
                                }
                            },
                            enabled = !uiState.isSavingMedia,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                            modifier = Modifier.testTag("teleprompter_save_project_button")
                        ) {
                            Text(
                                text = Strings.get(currentLang, "save_to_project"),
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            if (!uiState.isSavingMedia) {
                                teleprompterViewModel.requestDiscardConfirmation(true)
                            }
                        },
                        enabled = !uiState.isSavingMedia,
                        modifier = Modifier.testTag("teleprompter_discard_button")
                    ) {
                        Text(Strings.get(currentLang, "discard"), color = Color(0xFFFF5252))
                    }
                },
                containerColor = Color(0xFF0F172A)
            )
        }

        // Discard Confirmation Dialog
        if (uiState.showDiscardConfirmation) {
            AlertDialog(
                onDismissRequest = { teleprompterViewModel.requestDiscardConfirmation(false) },
                title = { Text(Strings.get(currentLang, "discard"), color = Color(0xFFFF5252), fontWeight = FontWeight.Bold) },
                text = { Text(Strings.get(currentLang, "discard_warning"), color = Color.White) },
                confirmButton = {
                    Button(
                        onClick = { teleprompterViewModel.discardReviewedRecording() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252))
                    ) {
                        Text(Strings.get(currentLang, "delete"), color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { teleprompterViewModel.requestDiscardConfirmation(false) }) {
                        Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                    }
                },
                containerColor = Color(0xFF0F172A)
            )
        }
    }
}
