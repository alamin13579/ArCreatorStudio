package com.alaminitbd.onecreatorsoft.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.net.Uri
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alaminitbd.onecreatorsoft.camera.CompatibilitySupportStatus
import com.alaminitbd.onecreatorsoft.camera.VideoControlMode
import com.alaminitbd.onecreatorsoft.camera.VideoProControlStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationStatus
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType
import com.alaminitbd.onecreatorsoft.camera.VideoStorageCalculator
import com.alaminitbd.onecreatorsoft.camera.VideoStorageSeverity
import com.alaminitbd.onecreatorsoft.camera.VideoThermalLevel
import com.alaminitbd.onecreatorsoft.data.*
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.screenrecord.GalleryExportResult
import com.alaminitbd.onecreatorsoft.ui.camera.*
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraStudioScreen(
    currentLang: AppLanguage,
    projectRepository: ProjectRepository,
    scope: CoroutineScope,
    initialProjectId: String? = null,
    onNavigateBack: () -> Unit,
    onNavigateToProject: (String) -> Unit = {},
    onOpenMicTest: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Permission state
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

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasCameraPermission = perms[Manifest.permission.CAMERA] ?: hasCameraPermission
        hasAudioPermission = perms[Manifest.permission.RECORD_AUDIO] ?: hasAudioPermission
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission || !hasAudioPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    if (!hasCameraPermission) {
        // Informative permission required screen
        CameraPermissionDeniedScreen(
            currentLang = currentLang,
            onGrantClicked = {
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                )
            },
            onBack = onNavigateBack
        )
        return
    }

    // ViewModel & persisted settings
    val prefsManager = remember(context) { PreferencesManager(context.applicationContext) }
    val cameraViewModel: CameraStudioViewModel = viewModel(
        factory = CameraStudioViewModel.Factory(
            preferencesManager = prefsManager,
            projectRepository = projectRepository,
            initialProjectId = initialProjectId
        )
    )
    val uiState by cameraViewModel.uiState.collectAsState()

    // Camera Studio Manager (hardware tied cleanly to LifecycleOwner)
    val cameraManager = remember(lifecycleOwner) { CameraStudioManager(context, lifecycleOwner) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var defaultsAppliedToManager by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.isDefaultsLoaded) {
        if (uiState.isDefaultsLoaded && !defaultsAppliedToManager) {
            defaultsAppliedToManager = true
            cameraManager.applyPersistedDefaults(uiState.videoSettings)
            cameraManager.applyPersistedPhotoDefaults(uiState.photoSettings)
            cameraManager.applyPersistedPhotoProDefaults(uiState.proSettings)
            cameraManager.applyPersistedVideoProDefaults(uiState.videoProSettings)
            previewViewRef?.let { pv -> cameraManager.initializeCamera(pv) }
        }
    }

    LaunchedEffect(cameraManager, cameraViewModel) {
        cameraViewModel.bindVideoProRuntime(
            controlStateFlow = cameraManager.videoProState,
            telemetryFlow = cameraManager.videoProTelemetry
        )
    }

    DisposableEffect(lifecycleOwner) {
        onDispose {
            cameraManager.release()
        }
    }

    // Projects state (independent of any Script or Teleprompter state)
    val activeProjectsFlow = remember { projectRepository.getProjectsByStatus(ProjectStatus.ACTIVE) }
    val activeProjects by activeProjectsFlow.collectAsState(initial = emptyList())

    LaunchedEffect(activeProjects, initialProjectId) {
        cameraViewModel.syncAvailableProjects(activeProjects, initialProjectId)
    }

    val selectedProjectId = uiState.selectedProjectId
    val currentProject = activeProjects.firstOrNull { it.id == selectedProjectId }

    // Active mode & Camera states from Manager
    val activeMode by cameraManager.activeMode.collectAsState()
    val isPhotoMode = activeMode == CameraStudioMode.PHOTO

    // Video hardware flows
    val recordingState by cameraManager.recordingState.collectAsState()
    val recordedDurationMs by cameraManager.recordedDurationMs.collectAsState()
    val lensFacing by cameraManager.currentLensFacing.collectAsState()
    val selectedQuality by cameraManager.selectedQuality.collectAsState()
    val supportedQualities by cameraManager.supportedQualities.collectAsState()
    val selectedFrameRate by cameraManager.selectedFrameRate.collectAsState()
    val supportedFrameRates by cameraManager.supportedFrameRates.collectAsState()
    val qualityNotice by cameraManager.qualityNotice.collectAsState()
    val isTorchOn by cameraManager.isTorchOn.collectAsState()
    val hasFlashUnit by cameraManager.hasFlashUnit.collectAsState()
    val zoomRatio by cameraManager.zoomRatio.collectAsState()
    val maxZoom by cameraManager.maxZoomRatio.collectAsState()
    val minZoom by cameraManager.minZoomRatio.collectAsState()
    val exposureIndex by cameraManager.exposureCompensationIndex.collectAsState()
    val exposureRange by cameraManager.exposureRange.collectAsState()
    val selectedWhiteBalance by cameraManager.selectedWhiteBalance.collectAsState()
    val supportedWhiteBalanceModes by cameraManager.supportedWhiteBalanceModes.collectAsState()
    val isAudioEnabled by cameraManager.isAudioEnabled.collectAsState()
    val isSessionAudioMuted by cameraManager.isSessionAudioMuted.collectAsState()
    val mirrorFrontCamera by cameraManager.mirrorFrontCamera.collectAsState()
    val cameraAudioRouting by cameraManager.cameraAudioRoutingState.collectAsState()
    val storageWarning by cameraManager.storageWarning.collectAsState()
    val storageSnapshot by cameraManager.storageSnapshot.collectAsState()
    val thermalState by cameraManager.thermalState.collectAsState()
    val audioMeterState by cameraManager.audioMeterState.collectAsState()
    val videoHardwareCapabilities by cameraManager.videoHardwareCapabilities.collectAsState()
    val videoStabilizationState by cameraManager.videoStabilizationState.collectAsState()
    val videoDynamicRangeCapabilities by cameraManager.videoDynamicRangeCapabilities.collectAsState()
    val videoCompatibilityMatrix by cameraManager.videoCompatibilityMatrix.collectAsState()

    // Photo hardware flows
    val photoCaptureState by cameraManager.photoCaptureState.collectAsState()
    val supportedPhotoResolutions by cameraManager.supportedPhotoResolutions.collectAsState()
    val selectedPhotoResolution by cameraManager.selectedPhotoResolution.collectAsState()
    val supportedPhotoAspectRatios by cameraManager.supportedPhotoAspectRatios.collectAsState()
    val selectedPhotoAspectRatio by cameraManager.selectedPhotoAspectRatio.collectAsState()
    val selectedPhotoFlashMode by cameraManager.selectedPhotoFlashMode.collectAsState()
    val photoCaptureQuality by cameraManager.photoCaptureQuality.collectAsState()
    val photoHasFlashUnit by cameraManager.photoHasFlashUnit.collectAsState()
    val photoZoomRatio by cameraManager.photoZoomRatio.collectAsState()
    val photoMinZoomRatio by cameraManager.photoMinZoomRatio.collectAsState()
    val photoMaxZoomRatio by cameraManager.photoMaxZoomRatio.collectAsState()
    val photoExposureIndex by cameraManager.photoExposureIndex.collectAsState()
    val photoExposureRange by cameraManager.photoExposureRange.collectAsState()
    val photoNotice by cameraManager.photoNotice.collectAsState()
    val photoStorageWarning by cameraManager.photoStorageWarning.collectAsState()
    val photoProCapabilities by cameraManager.photoProCapabilities.collectAsState()
    val photoProSettings by cameraManager.photoProSettings.collectAsState()
    val photoSensorTelemetry by cameraManager.photoSensorTelemetry.collectAsState()

    LaunchedEffect(photoProSettings, defaultsAppliedToManager, uiState.isDefaultsLoaded) {
        if (defaultsAppliedToManager && uiState.isDefaultsLoaded && photoProSettings != uiState.proSettings) {
            cameraViewModel.syncProSettings(photoProSettings)
        }
    }

    val isManualAeActiveInPhotoPro = isPhotoMode &&
        photoProSettings.controlMode == PhotoControlMode.PRO &&
        (photoProSettings.manualIso != null || photoProSettings.manualShutterNs != null) &&
        (photoProCapabilities.isManualIsoSupported || photoProCapabilities.isManualShutterSupported)

    val videoProUi = uiState.videoProUi
    val isManualAeActiveInVideoPro = !isPhotoMode &&
        videoProUi.controlMode == VideoControlMode.PRO &&
        (videoProUi.effectiveSettings.manualIso != null || videoProUi.effectiveSettings.manualShutterNs != null)
    val isManualAeActiveInPro = isManualAeActiveInPhotoPro || isManualAeActiveInVideoPro

    var isVideoProPanelExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(isPhotoMode) {
        if (isPhotoMode) {
            isVideoProPanelExpanded = false
        }
    }

    val displayZoom = if (isPhotoMode) photoZoomRatio else zoomRatio
    val displayMinZoom = if (isPhotoMode) photoMinZoomRatio else minZoom
    val displayMaxZoom = if (isPhotoMode) photoMaxZoomRatio else maxZoom
    val displayExposureIndex = if (isPhotoMode) photoExposureIndex else exposureIndex
    val displayExposureRange = if (isPhotoMode) photoExposureRange else exposureRange
    val displayNotice = if (isPhotoMode) photoNotice else qualityNotice
    val displayStorageWarning = if (isPhotoMode) photoStorageWarning else storageWarning

    LaunchedEffect(hasAudioPermission) {
        cameraManager.updateAudioPermissionState(hasAudioPermission)
    }

    // Task B: Lifecycle-safe FLAG_KEEP_SCREEN_ON during video countdown & recording; restore on exit/finish/discard/fail
    val hostActivity = remember(context) { context.findHostActivity() }
    val wasInitiallyKeepScreenOn = remember(hostActivity) {
        ((hostActivity?.window?.attributes?.flags ?: 0) and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
    }
    val shouldKeepScreenOn = !isPhotoMode && (
        uiState.isCountingDown ||
            recordingState == RecordingState.COUNTDOWN ||
            recordingState == RecordingState.RECORDING ||
            recordingState == RecordingState.PAUSED ||
            recordingState == RecordingState.FINALIZING
        )

    DisposableEffect(hostActivity, lifecycleOwner, shouldKeepScreenOn, wasInitiallyKeepScreenOn) {
        fun syncWakeFlag() {
            val win = hostActivity?.window ?: return
            if (shouldKeepScreenOn) {
                win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else if (!wasInitiallyKeepScreenOn) {
                win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
        syncWakeFlag()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                syncWakeFlag()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(hostActivity, wasInitiallyKeepScreenOn) {
        onDispose {
            if (!wasInitiallyKeepScreenOn) {
                hostActivity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    val configuration = LocalConfiguration.current
    LaunchedEffect(previewViewRef, configuration.orientation, activeMode) {
        if (activeMode == CameraStudioMode.PHOTO) {
            previewViewRef?.display?.rotation?.let { rot ->
                cameraManager.updatePhotoTargetRotation(rot)
            }
        }
    }

    // UI overlays & sheets (Camera Studio only)
    val showGrid = if (isPhotoMode) uiState.photoSettings.showGrid else uiState.videoSettings.showGrid
    val framingGuide = if (isPhotoMode) {
        val manual = uiState.photoSettings.framingGuide
        if (manual != FramingGuide.NONE) {
            manual
        } else {
            when (selectedPhotoAspectRatio) {
                PhotoAspectRatio.RATIO_1_1 -> FramingGuide.GUIDE_1_1
                PhotoAspectRatio.RATIO_4_5 -> FramingGuide.GUIDE_4_5
                PhotoAspectRatio.RATIO_4_3,
                PhotoAspectRatio.RATIO_16_9 -> FramingGuide.NONE
            }
        }
    } else {
        uiState.videoSettings.framingGuide
    }

    var showSettingsMenu by remember { mutableStateOf(false) }
    var showProjectSelectorSheet by remember { mutableStateOf(false) }
    var showAudioInputSheet by remember { mutableStateOf(false) }
    var showVideoHardwareSheet by remember { mutableStateOf(false) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var showZoomSlider by remember { mutableStateOf(false) }
    var showExposureSlider by remember { mutableStateOf(false) }
    var showWhiteBalancePanel by remember { mutableStateOf(false) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }

    // Tap to focus animation state
    var focusPoint by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    // Countdown & review state managed by ViewModel
    val countdownValue = uiState.countdownValue
    val isCountingDown = uiState.isCountingDown
    val reviewResult = uiState.reviewResult
    val showDiscardConfirmation = uiState.showDiscardConfirmation
    val photoReviewResult = uiState.photoReviewResult
    val showPhotoDiscardConfirmation = uiState.showPhotoDiscardConfirmation
    val isSavingMedia = uiState.isSavingMedia

    // Handle back press gracefully: cancel countdown / protect unsaved review / stop recording / pop
    BackHandler {
        when {
            isCountingDown -> {
                countdownJob?.cancel()
                countdownJob = null
                cameraViewModel.setCountdownState(isCountingDown = false, value = 0)
            }
            photoReviewResult != null -> {
                cameraViewModel.requestPhotoDiscardConfirmation(true)
            }
            reviewResult != null -> {
                cameraViewModel.requestDiscardConfirmation(true)
            }
            recordingState == RecordingState.RECORDING || recordingState == RecordingState.PAUSED -> {
                cameraManager.stopRecording()
            }
            else -> onNavigateBack()
        }
    }

    fun startRecordingFlow() {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            Toast.makeText(context, Strings.get(currentLang, "login_required"), Toast.LENGTH_LONG).show()
            return
        }
        if (isCountingDown || recordingState != RecordingState.IDLE) return

        countdownJob = scope.launch {
            val projId = cameraViewModel.resolveOrCreateStandaloneProjectId(
                defaultProjectName = Strings.get(currentLang, "camera_capture_project"),
                languageCode = currentLang.code
            ) ?: run {
                Toast.makeText(context, Strings.get(currentLang, "select_project"), Toast.LENGTH_SHORT).show()
                showProjectSelectorSheet = true
                return@launch
            }

            // 3-second countdown
            cameraViewModel.setCountdownState(isCountingDown = true, value = 3)
            var remaining = 3
            while (remaining > 0) {
                delay(1000L)
                remaining -= 1
                cameraViewModel.setCountdownState(isCountingDown = remaining > 0, value = remaining)
            }
            cameraViewModel.setCountdownState(isCountingDown = false, value = 0)

            cameraManager.startRecording(
                projectId = projId,
                hasAudioPermission = hasAudioPermission,
                onRecordingStarted = {},
                onRecordingCompleted = { result ->
                    if (result.stopReasonName == "CRITICAL_STORAGE") {
                        Toast.makeText(context, Strings.get(currentLang, "video_storage_stopped_notice"), Toast.LENGTH_LONG).show()
                    } else if (result.stopReasonName == "CRITICAL_THERMAL") {
                        Toast.makeText(context, Strings.get(currentLang, "video_thermal_stopped_notice"), Toast.LENGTH_LONG).show()
                    }
                    cameraViewModel.onRecordingCompleted(result)
                },
                onRecordingError = { err ->
                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    fun startPhotoCaptureFlow() {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            Toast.makeText(context, Strings.get(currentLang, "login_required"), Toast.LENGTH_LONG).show()
            return
        }
        if (isCountingDown) {
            countdownJob?.cancel()
            countdownJob = null
            cameraViewModel.setCountdownState(isCountingDown = false, value = 0)
            return
        }
        if (photoCaptureState != PhotoCaptureState.IDLE || photoReviewResult != null) return

        val timerSeconds = uiState.photoSettings.timer.seconds
        countdownJob = scope.launch {
            if (timerSeconds > 0) {
                cameraViewModel.setCountdownState(isCountingDown = true, value = timerSeconds)
                var remaining = timerSeconds
                while (remaining > 0) {
                    delay(1000L)
                    remaining -= 1
                    cameraViewModel.setCountdownState(isCountingDown = remaining > 0, value = remaining)
                }
                cameraViewModel.setCountdownState(isCountingDown = false, value = 0)
            }

            showShutterFlash = true
            launch {
                delay(120L)
                showShutterFlash = false
            }

            cameraManager.capturePhoto(
                previewView = previewViewRef,
                onPhotoCaptured = { result ->
                    cameraViewModel.onPhotoCaptured(result)
                },
                onCaptureError = { err ->
                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    val latestZoom by rememberUpdatedState(displayZoom)
    val latestMinZoom by rememberUpdatedState(displayMinZoom)
    val latestMaxZoom by rememberUpdatedState(displayMaxZoom)
    val latestGestureLocked by rememberUpdatedState(
        recordingState == RecordingState.FINALIZING || photoCaptureState == PhotoCaptureState.CAPTURING
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Camera Preview (with live Tap-to-Focus and Pinch-to-Zoom gestures)
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    previewViewRef = this
                    cameraManager.initializeCamera(this)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        if (!latestGestureLocked) {
                            val showAfRing = isPhotoMode ||
                                (videoProUi.effectiveSettings.manualFocusDiopters == null && !videoProUi.effectiveSettings.afLocked)
                            if (showAfRing) {
                                focusPoint = Pair(offset.x, offset.y)
                            } else {
                                val hintKey = if (videoProUi.effectiveSettings.manualFocusDiopters != null) {
                                    "video_pro_tap_focus_manual_hint"
                                } else {
                                    "video_pro_tap_focus_aflock_hint"
                                }
                                Toast.makeText(context, Strings.get(currentLang, hintKey), Toast.LENGTH_SHORT).show()
                            }
                            previewViewRef?.let { pv ->
                                cameraManager.tapToFocus(pv, offset.x, offset.y)
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        if (!latestGestureLocked && zoomChange != 1f) {
                            val newZoom = (latestZoom * zoomChange).coerceIn(
                                latestMinZoom,
                                latestMaxZoom.coerceAtMost(10f)
                            )
                            cameraManager.setZoom(newZoom)
                        }
                    }
                }
        )

        // Tap-to-focus indicator ring (convert pixel coordinates to dp properly)
        val density = LocalDensity.current
        focusPoint?.let { (fx, fy) ->
            LaunchedEffect(fx, fy) {
                delay(1500L)
                focusPoint = null
            }
            val focusX = with(density) { fx.toDp() - 32.dp }
            val focusY = with(density) { fy.toDp() - 32.dp }
            Box(
                modifier = Modifier
                    .offset(x = focusX, y = focusY)
                    .size(64.dp)
                    .border(2.dp, Color(0xFF38BDF8), CircleShape)
            )
        }

        // 2. Framing Guide Overlay
        FramingGuideOverlay(
            guide = framingGuide,
            showGrid = showGrid,
            showSensorNote = !isPhotoMode,
            modifier = Modifier.fillMaxSize()
        )

        // Brief visual shutter pulse for Photo Mode
        AnimatedVisibility(
            visible = showShutterFlash,
            enter = fadeIn(tween(40)),
            exit = fadeOut(tween(100)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.45f))
            )
        }

        // 4. Quality Notice & Storage Warning Banner at Top
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 64.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            displayNotice?.let { notice ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1E293B).copy(alpha = 0.9f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(notice, color = Color.White, fontSize = 11.sp)
                    }
                }
            }

            if (isPhotoMode) {
                photoStorageWarning?.let { warning ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF451A03).copy(alpha = 0.9f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFB703))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFFB703), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(warning, color = Color(0xFFFFD166), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                // Task C: Localized Continuous Storage Warning (Low / Critical + Free space & Est. time when available)
                if (storageSnapshot.severity == VideoStorageSeverity.LOW || storageSnapshot.severity == VideoStorageSeverity.CRITICAL) {
                    val isCrit = storageSnapshot.severity == VideoStorageSeverity.CRITICAL
                    val bannerBg = if (isCrit) Color(0xFF450A0A) else Color(0xFF451A03)
                    val bannerBorder = if (isCrit) Color(0xFFFF5252) else Color(0xFFFFB703)
                    val bannerTitle = Strings.get(
                        currentLang,
                        if (isCrit) "video_storage_critical_warning" else "video_storage_low_warning"
                    )
                    val freeLabel = "${Strings.get(currentLang, "video_storage_available")}: ${VideoStorageCalculator.formatStorageSize(storageSnapshot.availableBytes)}"
                    val remTime = VideoStorageCalculator.formatRemainingTime(storageSnapshot.estimatedRemainingSeconds)
                    val detailLine = if (remTime != null) {
                        "$freeLabel • ${Strings.get(currentLang, "video_storage_est_time")}: ~$remTime"
                    } else {
                        freeLabel
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = bannerBg.copy(alpha = 0.92f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, bannerBorder),
                        modifier = Modifier.testTag("video_storage_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = bannerBorder, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bannerTitle, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(detailLine, color = Color(0xFFFFD166), fontSize = 10.sp)
                            }
                        }
                    }
                }

                // Task D: Localized Device Thermal Status Banner (API 29+ PowerManager)
                if (thermalState.shouldWarnUser) {
                    val isSevere = thermalState.isSevereOrAbove
                    val thermBg = if (isSevere) Color(0xFF450A0A) else Color(0xFF451A03)
                    val thermBorder = if (isSevere) Color(0xFFFF5252) else Color(0xFFFFB703)
                    val thermKey = if (isSevere) "video_thermal_severe_warning" else "video_thermal_moderate_warning"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = thermBg.copy(alpha = 0.92f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, thermBorder),
                        modifier = Modifier.testTag("video_thermal_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Thermostat, contentDescription = null, tint = thermBorder, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = Strings.get(currentLang, thermKey),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (!isPhotoMode) {
                cameraAudioRouting.disconnectAlertDeviceName?.let { lostMicName ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF450A0A).copy(alpha = 0.92f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF5252))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.MicOff, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${Strings.get(currentLang, "camera_mic_disconnected_banner")}: $lostMicName",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { cameraManager.dismissMicDisconnectAlert() },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = Strings.get(currentLang, "dismiss"), tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                if (videoProUi.didFallbackToAuto || videoProUi.controlStatus == VideoProControlStatus.FALLBACK_AUTO) {
                    val fallbackMsg = videoProUi.lastErrorNotice?.takeIf { it.isNotBlank() }
                        ?: Strings.get(currentLang, "video_pro_fallback_auto_banner")
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF451A03).copy(alpha = 0.92f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFB703)),
                        modifier = Modifier.testTag("video_pro_top_fallback_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFFB703), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = fallbackMsg,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 5. Countdown Animated Overlay
        if (isCountingDown && countdownValue > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center
            ) {
                val infiniteTransition = rememberInfiniteTransition(label = "countdown")
                val scale by infiniteTransition.animateFloat(
                    initialValue = 0.8f,
                    targetValue = 1.25f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(500, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "scale"
                )
                Text(
                    text = "$countdownValue",
                    fontSize = 120.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFFFB703),
                    modifier = Modifier.scale(scale)
                )
            }
        }

        // 6. Top Studio Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Back button
            IconButton(
                onClick = onNavigateBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f))
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }

            // Project Selector Chip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .clickable { showProjectSelectorSheet = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Folder, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = currentProject?.name ?: Strings.get(currentLang, "camera_standalone_ready"),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
            }

            // Quick actions: Flash/Torch, Timer (Photo), Flip, Settings
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isPhotoMode) {
                    // Photo Flash Mode cycle (AUTO -> ON -> OFF); disabled when Manual ISO/Shutter active
                    IconButton(
                        onClick = {
                            val nextFlash = when (selectedPhotoFlashMode) {
                                PhotoFlashMode.AUTO -> PhotoFlashMode.ON
                                PhotoFlashMode.ON -> PhotoFlashMode.OFF
                                PhotoFlashMode.OFF -> PhotoFlashMode.AUTO
                            }
                            cameraManager.setPhotoFlashMode(nextFlash)
                            cameraViewModel.syncPhotoHardwareSelections(
                                flashMode = cameraManager.selectedPhotoFlashMode.value
                            )
                        },
                        enabled = !isManualAeActiveInPro,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .testTag("photo_flash_button")
                    ) {
                        val effectiveFlashIcon = if (isManualAeActiveInPro) {
                            Icons.Default.FlashOff
                        } else when (selectedPhotoFlashMode) {
                            PhotoFlashMode.AUTO -> Icons.Default.FlashAuto
                            PhotoFlashMode.ON -> Icons.Default.FlashOn
                            PhotoFlashMode.OFF -> Icons.Default.FlashOff
                        }
                        Icon(
                            imageVector = effectiveFlashIcon,
                            contentDescription = Strings.get(currentLang, "photo_flash_label"),
                            tint = when {
                                !photoHasFlashUnit || isManualAeActiveInPro -> Color(0xFF64748B)
                                selectedPhotoFlashMode == PhotoFlashMode.ON -> Color(0xFFFFD166)
                                selectedPhotoFlashMode == PhotoFlashMode.AUTO -> Color(0xFF38BDF8)
                                else -> Color.White
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Photo Timer cycle (OFF -> 3s -> 5s -> 10s)
                    val activeTimer = uiState.photoSettings.timer
                    Surface(
                        shape = CircleShape,
                        color = if (activeTimer != PhotoTimerOption.OFF) Color(0xFF38BDF8) else Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !isCountingDown && photoCaptureState == PhotoCaptureState.IDLE) {
                                val entries = PhotoTimerOption.entries
                                val nextTimer = entries[(entries.indexOf(activeTimer) + 1) % entries.size]
                                cameraViewModel.setPhotoTimer(nextTimer)
                            }
                            .testTag("photo_timer_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = Strings.get(currentLang, "photo_timer_label"),
                                tint = if (activeTimer != PhotoTimerOption.OFF) Color(0xFF0F172A) else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            if (activeTimer != PhotoTimerOption.OFF) {
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "${activeTimer.seconds}s",
                                    color = Color(0xFF0F172A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                } else if (hasFlashUnit) {
                    // Video Torch toggle (preserved)
                    IconButton(
                        onClick = { cameraManager.toggleTorch() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = if (isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = "Torch",
                            tint = if (isTorchOn) Color(0xFFFFD166) else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Flip Camera
                IconButton(
                    onClick = {
                        previewViewRef?.let { pv ->
                            cameraManager.flipCamera(pv) {
                                if (!isPhotoMode) {
                                    cameraViewModel.syncHardwareSelections(
                                        lensFacing = cameraManager.currentLensFacing.value,
                                        quality = cameraManager.selectedQuality.value,
                                        frameRate = cameraManager.selectedFrameRate.value,
                                        whiteBalance = cameraManager.selectedWhiteBalance.value,
                                        stabilizationType = cameraManager.videoStabilizationState.value.selectedType
                                    )
                                }
                            }
                            if (isPhotoMode) {
                                cameraViewModel.syncPhotoHardwareSelections(
                                    lensFacing = cameraManager.photoLensFacing.value,
                                    resolutionKey = cameraManager.selectedPhotoResolution.value?.key ?: ""
                                )
                            }
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .testTag("camera_flip_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FlipCameraAndroid,
                        contentDescription = "Flip Camera",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Studio Settings
                Box {
                    IconButton(
                        onClick = { showSettingsMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .testTag("camera_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Camera Settings", tint = Color.White, modifier = Modifier.size(20.dp))
                    }

                    // Camera Settings Dropdown (mode-specific)
                    DropdownMenu(
                        expanded = showSettingsMenu,
                        onDismissRequest = { showSettingsMenu = false },
                        modifier = Modifier.background(Color(0xFF0F172A))
                    ) {
                        if (isPhotoMode) {
                            PhotoSettingsDropdownContent(
                                currentLang = currentLang,
                                supportedResolutions = supportedPhotoResolutions,
                                selectedResolution = selectedPhotoResolution,
                                supportedAspectRatios = supportedPhotoAspectRatios,
                                selectedAspectRatio = selectedPhotoAspectRatio,
                                captureQuality = photoCaptureQuality,
                                saveDestination = uiState.photoSettings.saveDestination,
                                framingGuide = uiState.photoSettings.framingGuide,
                                showGrid = uiState.photoSettings.showGrid,
                                onSelectResolution = { opt ->
                                    previewViewRef?.let { pv ->
                                        cameraManager.setPhotoResolution(opt, pv)
                                        cameraViewModel.syncPhotoHardwareSelections(
                                            resolutionKey = cameraManager.selectedPhotoResolution.value?.key ?: "",
                                            aspectRatio = cameraManager.selectedPhotoAspectRatio.value
                                        )
                                    }
                                    showSettingsMenu = false
                                },
                                onSelectAspectRatio = { ar ->
                                    previewViewRef?.let { pv ->
                                        cameraManager.setPhotoAspectRatio(ar, pv)
                                        cameraViewModel.syncPhotoHardwareSelections(
                                            aspectRatio = cameraManager.selectedPhotoAspectRatio.value,
                                            resolutionKey = cameraManager.selectedPhotoResolution.value?.key ?: ""
                                        )
                                    }
                                    showSettingsMenu = false
                                },
                                onSelectCaptureQuality = { q ->
                                    previewViewRef?.let { pv ->
                                        cameraManager.setPhotoCaptureQuality(q, pv)
                                        cameraViewModel.syncPhotoHardwareSelections(
                                            captureQuality = cameraManager.photoCaptureQuality.value
                                        )
                                    }
                                    showSettingsMenu = false
                                },
                                onSelectSaveDestination = { dest ->
                                    cameraViewModel.setPhotoSaveDestination(dest)
                                    showSettingsMenu = false
                                },
                                onSelectFramingGuide = { g ->
                                    cameraViewModel.setPhotoFramingGuide(g)
                                    showSettingsMenu = false
                                },
                                onSetShowGrid = { enabled ->
                                    cameraViewModel.setPhotoGrid(enabled)
                                }
                            )
                        } else {
                            // Resolution Header
                            Text(
                                text = "Resolution",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )

                            CameraQuality.entries.forEach { q ->
                                val isSupported = supportedQualities.contains(q)
                                val pairStatus = videoCompatibilityMatrix.statusFor(q, selectedFrameRate)
                                val isSel = selectedQuality == q
                                val suffix = when {
                                    !isSupported -> " (${Strings.get(currentLang, "unsupported")})"
                                    pairStatus == CompatibilitySupportStatus.UNKNOWN -> " (${Strings.get(currentLang, "video_compat_unverified")})"
                                    pairStatus == CompatibilitySupportStatus.UNSUPPORTED -> " (${Strings.get(currentLang, "unsupported")})"
                                    else -> ""
                                }
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = q.label + suffix,
                                                color = if (!isSupported) Color(0xFF64748B) else if (isSel) Color(0xFF38BDF8) else Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    },
                                    onClick = {
                                        previewViewRef?.let { pv ->
                                            cameraManager.setQuality(q, pv)
                                            cameraViewModel.syncHardwareSelections(quality = cameraManager.selectedQuality.value)
                                        }
                                        showSettingsMenu = false
                                    },
                                    enabled = isSupported
                                )
                            }

                            HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

                            // Frame Rate Header
                            Text(
                                text = "Frame Rate (Sensor AE)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )

                            FrameRate.entries.forEach { fr ->
                                val isSupported = supportedFrameRates.contains(fr)
                                val pairStatus = videoCompatibilityMatrix.statusFor(selectedQuality, fr)
                                val isSel = selectedFrameRate == fr
                                val suffix = when {
                                    !isSupported -> " (${Strings.get(currentLang, "unsupported")})"
                                    pairStatus == CompatibilitySupportStatus.UNKNOWN -> " (${Strings.get(currentLang, "video_compat_unverified")})"
                                    pairStatus == CompatibilitySupportStatus.UNSUPPORTED -> " (${Strings.get(currentLang, "unsupported")})"
                                    else -> ""
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = fr.label + suffix,
                                            color = if (!isSupported) Color(0xFF64748B) else if (isSel) Color(0xFF38BDF8) else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        cameraManager.setFrameRate(fr, previewViewRef)
                                        cameraViewModel.syncHardwareSelections(frameRate = cameraManager.selectedFrameRate.value)
                                        showSettingsMenu = false
                                    },
                                    enabled = isSupported
                                )
                            }

                            HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

                            // White Balance Header
                            Text(
                                text = Strings.get(currentLang, "white_balance"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )

                            WhiteBalanceMode.entries.forEach { wb ->
                                val isSupported = supportedWhiteBalanceModes.contains(wb)
                                val isSel = selectedWhiteBalance == wb
                                val wbLabel = Strings.get(currentLang, wb.labelKey)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = wbLabel + if (!isSupported) " (${Strings.get(currentLang, "unsupported")})" else "",
                                            color = if (!isSupported) Color(0xFF64748B) else if (isSel) Color(0xFF38BDF8) else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        cameraManager.setWhiteBalance(wb)
                                        val resolvedWb = cameraManager.selectedWhiteBalance.value
                                        if (videoProUi.controlMode == VideoControlMode.PRO) {
                                            cameraViewModel.setVideoProWhiteBalance(
                                                VideoProWhiteBalanceMode.fromWhiteBalanceMode(resolvedWb)
                                            )
                                        } else {
                                            cameraViewModel.syncHardwareSelections(whiteBalance = resolvedWb)
                                        }
                                        showSettingsMenu = false
                                    },
                                    enabled = isSupported
                                )
                            }

                            HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

                            // Framing Guide Header
                            Text(
                                text = "Framing Guide",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )

                            FramingGuide.entries.forEach { g ->
                                val isSel = uiState.videoSettings.framingGuide == g
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = g.label,
                                            color = if (isSel) Color(0xFF38BDF8) else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    onClick = {
                                        cameraViewModel.setFramingGuide(g)
                                        showSettingsMenu = false
                                    }
                                )
                            }

                            HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

                            // Grid Toggle
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Rule of Thirds Grid", color = Color.White, fontSize = 12.sp)
                                        Switch(
                                            checked = uiState.videoSettings.showGrid,
                                            onCheckedChange = { cameraViewModel.setShowGrid(it) },
                                            modifier = Modifier.scale(0.75f)
                                        )
                                    }
                                },
                                onClick = { cameraViewModel.toggleGrid() }
                            )

                            // Audio Toggle
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Record Audio", color = Color.White, fontSize = 12.sp)
                                        Switch(
                                            checked = isAudioEnabled,
                                            onCheckedChange = {
                                                cameraManager.toggleAudio()
                                                cameraViewModel.syncHardwareSelections(isAudioEnabled = cameraManager.isAudioEnabled.value)
                                            },
                                            modifier = Modifier.scale(0.75f)
                                        )
                                    }
                                },
                                onClick = {
                                    cameraManager.toggleAudio()
                                    cameraViewModel.syncHardwareSelections(isAudioEnabled = cameraManager.isAudioEnabled.value)
                                }
                            )

                            // Front Camera Mirror Mode (CAM_VIDEO_MIRROR_FRONT)
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = Strings.get(currentLang, "video_mirror_front_label"),
                                                color = Color.White,
                                                fontSize = 12.sp
                                            )
                                            Text(
                                                text = Strings.get(currentLang, "video_mirror_front_note"),
                                                color = Color(0xFF94A3B8),
                                                fontSize = 10.sp
                                            )
                                        }
                                        Switch(
                                            checked = mirrorFrontCamera,
                                            enabled = recordingState == RecordingState.IDLE,
                                            onCheckedChange = { enabled ->
                                                cameraManager.setMirrorFrontCamera(enabled, previewViewRef)
                                                cameraViewModel.setMirrorFrontCamera(enabled)
                                            },
                                            modifier = Modifier.scale(0.75f)
                                        )
                                    }
                                },
                                enabled = recordingState == RecordingState.IDLE,
                                onClick = {
                                    val next = !mirrorFrontCamera
                                    cameraManager.setMirrorFrontCamera(next, previewViewRef)
                                    cameraViewModel.setMirrorFrontCamera(next)
                                },
                                modifier = Modifier.testTag("video_mirror_front_toggle")
                            )

                            // Auto-Save Video to Gallery Preference (CAM_VIDEO_GALLERY_EXPORT_ENABLED)
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = Strings.get(currentLang, "video_auto_gallery_export_label"),
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        Switch(
                                            checked = uiState.videoSettings.autoExportToGallery,
                                            onCheckedChange = { enabled ->
                                                cameraViewModel.setAutoExportToGallery(enabled)
                                            },
                                            modifier = Modifier.scale(0.75f)
                                        )
                                    }
                                },
                                onClick = {
                                    cameraViewModel.setAutoExportToGallery(!uiState.videoSettings.autoExportToGallery)
                                },
                                modifier = Modifier.testTag("video_auto_gallery_toggle")
                            )

                            HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

                            // Video Stabilization Selector (Phase 04C)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Strings.get(currentLang, "video_stab_title"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF38BDF8)
                                )
                                StabilizationStatusBadge(
                                    currentLang = currentLang,
                                    status = videoStabilizationState.effectiveStatus
                                )
                            }

                            listOf(
                                VideoStabilizationType.OFF,
                                VideoStabilizationType.ELECTRONIC,
                                VideoStabilizationType.AUTO
                            ).forEach { stabMode ->
                                val isAllowed = videoStabilizationState.selectableTypes.contains(stabMode)
                                val isSel = videoStabilizationState.selectedType == stabMode
                                val label = stabilizationTypeLabel(currentLang, stabMode) +
                                    if (!isAllowed) " (${Strings.get(currentLang, "unsupported")})" else ""
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            color = if (!isAllowed) Color(0xFF64748B) else if (isSel) Color(0xFF38BDF8) else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    enabled = recordingState == RecordingState.IDLE && isAllowed,
                                    onClick = {
                                        cameraManager.setVideoStabilizationType(stabMode, previewViewRef)
                                        cameraViewModel.setVideoStabilizationType(
                                            cameraManager.videoStabilizationState.value.selectedType
                                        )
                                        showSettingsMenu = false
                                    },
                                    modifier = Modifier.testTag("video_menu_stab_${stabMode.name}")
                                )
                            }

                            HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

                            // External Microphone Input Selector
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = Strings.get(currentLang, "camera_mic_input_title"),
                                        color = Color(0xFF38BDF8),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    showSettingsMenu = false
                                    cameraManager.refreshAudioInputDevices()
                                    showAudioInputSheet = true
                                }
                            )

                            // Video Hardware & Dynamic Range Capability Sheet Trigger
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = Strings.get(currentLang, "video_hw_caps_button"),
                                        color = Color(0xFF38BDF8),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                onClick = {
                                    showSettingsMenu = false
                                    showVideoHardwareSheet = true
                                },
                                modifier = Modifier.testTag("video_hw_info_button")
                            )
                        }
                    }
                }
            }
        }

        // 7. Right Edge Vertical Sliders (Zoom & Exposure for both modes; White Balance for Video)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Zoom Toggle Button
            IconButton(
                onClick = {
                    showZoomSlider = !showZoomSlider
                    showExposureSlider = false
                    showWhiteBalancePanel = false
                },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (showZoomSlider) Color(0xFF38BDF8) else Color.Black.copy(alpha = 0.5f))
            ) {
                Text(
                    text = "${"%.1f".format(displayZoom)}x",
                    color = if (showZoomSlider) Color(0xFF0F172A) else Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Exposure Toggle Button (inactive when Camera2 Manual ISO/Shutter controls AE)
            IconButton(
                onClick = {
                    if (!isManualAeActiveInPro) {
                        showExposureSlider = !showExposureSlider
                        showZoomSlider = false
                        showWhiteBalancePanel = false
                    }
                },
                enabled = !isManualAeActiveInPro,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isManualAeActiveInPro -> Color.Black.copy(alpha = 0.25f)
                            showExposureSlider -> Color(0xFF38BDF8)
                            else -> Color.Black.copy(alpha = 0.5f)
                        }
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Brightness6,
                    contentDescription = "Exposure",
                    tint = when {
                        isManualAeActiveInPro -> Color(0xFF64748B)
                        showExposureSlider -> Color(0xFF0F172A)
                        else -> Color.White
                    },
                    modifier = Modifier.size(18.dp)
                )
            }

            if (!isPhotoMode) {
                // White Balance Toggle Button (Video mode)
                IconButton(
                    onClick = {
                        showWhiteBalancePanel = !showWhiteBalancePanel
                        showZoomSlider = false
                        showExposureSlider = false
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (showWhiteBalancePanel || selectedWhiteBalance != WhiteBalanceMode.AUTO) Color(0xFF38BDF8) else Color.Black.copy(alpha = 0.5f))
                ) {
                    Icon(
                        imageVector = Icons.Default.WbSunny,
                        contentDescription = Strings.get(currentLang, "white_balance"),
                        tint = if (showWhiteBalancePanel || selectedWhiteBalance != WhiteBalanceMode.AUTO) Color(0xFF0F172A) else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Expandable Zoom Slider Overlay
        if (showZoomSlider) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0F172A).copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 56.dp)
                    .width(180.dp)
                    .padding(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Zoom: ${"%.1f".format(displayZoom)}x", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Slider(
                        value = displayZoom,
                        onValueChange = { cameraManager.setZoom(it) },
                        valueRange = displayMinZoom..displayMaxZoom.coerceAtMost(10f).coerceAtLeast(displayMinZoom + 0.1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF38BDF8),
                            activeTrackColor = Color(0xFF38BDF8)
                        )
                    )
                }
            }
        }

        // Expandable Exposure Slider Overlay (hidden when Manual AE is active)
        if (showExposureSlider && !isManualAeActiveInPro) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0F172A).copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 56.dp)
                    .width(180.dp)
                    .padding(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Exposure: $displayExposureIndex", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Slider(
                        value = displayExposureIndex.toFloat(),
                        onValueChange = { cameraManager.setExposureIndex(it.toInt()) },
                        valueRange = displayExposureRange.first.toFloat()..displayExposureRange.last.toFloat(),
                        steps = (displayExposureRange.last - displayExposureRange.first - 1).coerceAtLeast(0),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFFFFB703),
                            activeTrackColor = Color(0xFFFFB703)
                        )
                    )
                }
            }
        }

        // Expandable White Balance Quick Selector Overlay (Video mode)
        if (showWhiteBalancePanel && !isPhotoMode) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0F172A).copy(alpha = 0.92f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 56.dp)
                    .width(196.dp)
                    .padding(10.dp)
            ) {
                Column(
                    modifier = Modifier.padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = Strings.get(currentLang, "white_balance"),
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = Strings.get(currentLang, "wb_auto"),
                            color = Color(0xFFFFB703),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    cameraManager.resetWhiteBalance()
                                    if (videoProUi.controlMode == VideoControlMode.PRO) {
                                        cameraViewModel.setVideoProWhiteBalance(VideoProWhiteBalanceMode.AUTO)
                                    } else {
                                        cameraViewModel.syncHardwareSelections(whiteBalance = WhiteBalanceMode.AUTO)
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    WhiteBalanceMode.entries.forEach { wb ->
                        val isSupported = supportedWhiteBalanceModes.contains(wb)
                        val isSelected = selectedWhiteBalance == wb
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = when {
                                isSelected -> Color(0xFF38BDF8)
                                isSupported -> Color(0xFF1E293B)
                                else -> Color(0xFF0B1120)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = isSupported) {
                                    cameraManager.setWhiteBalance(wb)
                                    val resolvedWb = cameraManager.selectedWhiteBalance.value
                                    if (videoProUi.controlMode == VideoControlMode.PRO) {
                                        cameraViewModel.setVideoProWhiteBalance(
                                            VideoProWhiteBalanceMode.fromWhiteBalanceMode(resolvedWb)
                                        )
                                    } else {
                                        cameraViewModel.syncHardwareSelections(whiteBalance = resolvedWb)
                                    }
                                }
                        ) {
                            Text(
                                text = Strings.get(currentLang, wb.labelKey) +
                                    if (!isSupported) " (${Strings.get(currentLang, "unsupported")})" else "",
                                color = when {
                                    isSelected -> Color(0xFF0F172A)
                                    isSupported -> Color.White
                                    else -> Color(0xFF64748B)
                                },
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // 8. Bottom Controls Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Pro Telemetry HUD & Manual Controls (Photo PRO Mode only)
            if (isPhotoMode && photoProSettings.controlMode == PhotoControlMode.PRO && !isCountingDown) {
                PhotoTelemetryHudStrip(
                    currentLang = currentLang,
                    capabilities = photoProCapabilities,
                    settings = photoProSettings,
                    telemetry = photoSensorTelemetry
                )
                PhotoProControlsPanel(
                    currentLang = currentLang,
                    capabilities = photoProCapabilities,
                    settings = photoProSettings,
                    telemetry = photoSensorTelemetry,
                    enabled = photoCaptureState == PhotoCaptureState.IDLE && !isCountingDown,
                    onSelectIso = { iso -> cameraManager.setProIso(iso) },
                    onSelectShutterNs = { ns -> cameraManager.setProShutterNs(ns) },
                    onSelectFocusDiopters = { diopters -> cameraManager.setProFocusDiopters(diopters) },
                    onSelectWhiteBalance = { wb -> cameraManager.setProWhiteBalance(wb) },
                    onToggleAeLock = { locked -> cameraManager.setProAeLocked(locked) },
                    onToggleAfLock = { locked -> cameraManager.setProAfLocked(locked, previewViewRef) },
                    onResetToAuto = { cameraManager.resetProToAuto(keepProModeActive = true) }
                )
            }

            // Video Pro Telemetry HUD & Collapsible Manual Controls Panel (Video Mode only)
            if (!isPhotoMode && !isCountingDown &&
                (videoProUi.controlMode == VideoControlMode.PRO || isVideoProPanelExpanded)
            ) {
                VideoProLiveTelemetryHudStrip(
                    currentLang = currentLang,
                    videoProUi = videoProUi,
                    stabilizationState = videoStabilizationState
                )
            }
            AnimatedVisibility(
                visible = !isPhotoMode && isVideoProPanelExpanded && !isCountingDown,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                VideoProControlsPanel(
                    currentLang = currentLang,
                    videoProUi = videoProUi,
                    stabilizationState = videoStabilizationState,
                    activeFrameRate = selectedFrameRate,
                    enabled = recordingState != RecordingState.FINALIZING && !isCountingDown,
                    onSelectControlMode = { mode ->
                        if (mode == VideoControlMode.AUTO) {
                            isVideoProPanelExpanded = false
                        } else {
                            showExposureSlider = false
                            showWhiteBalancePanel = false
                        }
                        cameraManager.setVideoControlMode(mode)
                        cameraViewModel.setVideoControlMode(mode)
                    },
                    onSelectIso = { iso ->
                        showExposureSlider = false
                        cameraManager.setVideoProManualIso(iso)
                        cameraViewModel.setVideoProManualIso(iso)
                    },
                    onSelectShutterNs = { ns ->
                        showExposureSlider = false
                        cameraManager.setVideoProManualShutterNs(ns)
                        cameraViewModel.setVideoProManualShutterNs(ns)
                    },
                    onSelectFocusDiopters = { diopters ->
                        cameraManager.setVideoProManualFocusDiopters(diopters)
                        cameraViewModel.setVideoProManualFocusDiopters(diopters)
                    },
                    onSelectWhiteBalance = { wb ->
                        cameraManager.setVideoProWhiteBalance(wb)
                        cameraViewModel.setVideoProWhiteBalance(wb)
                    },
                    onToggleAeLock = { locked ->
                        cameraManager.setVideoProAeLocked(locked)
                        cameraViewModel.setVideoProAeLocked(locked)
                    },
                    onToggleAfLock = { locked ->
                        cameraManager.setVideoProAfLocked(locked)
                        cameraViewModel.setVideoProAfLocked(locked)
                    },
                    onResetToAuto = {
                        cameraManager.resetVideoProToAuto()
                        cameraViewModel.resetVideoProToAuto()
                        isVideoProPanelExpanded = false
                    },
                    onClosePanel = { isVideoProPanelExpanded = false }
                )
            }

            // Status Badges & AUTO / PRO Mode Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPhotoMode) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        selectedPhotoResolution?.let { resOpt ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = "${resOpt.megapixelsLabel} JPEG",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = Strings.get(currentLang, photoCaptureQuality.labelKey),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        PhotoAutoProModeTogglePill(
                            currentLang = currentLang,
                            controlMode = photoProSettings.controlMode,
                            enabled = photoCaptureState == PhotoCaptureState.IDLE && !isCountingDown,
                            onSelectMode = { mode ->
                                if (mode == PhotoControlMode.AUTO) {
                                    showExposureSlider = false
                                }
                                cameraManager.setPhotoControlMode(mode, previewViewRef)
                            }
                        )
                    }
                } else if (recordingState == RecordingState.RECORDING || recordingState == RecordingState.PAUSED) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Task E: Compact Live Audio VU Meter + Safe Mute Toggle
                        VideoAudioMeterBar(
                            currentLang = currentLang,
                            meterState = audioMeterState,
                            canToggleMuteDuringRecording = isAudioEnabled && hasAudioPermission,
                            isMuted = isSessionAudioMuted,
                            onToggleMute = { cameraManager.setRecordingMuted(!isSessionAudioMuted) }
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Blinking REC dot & Timer
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.Black.copy(alpha = 0.72f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF5252))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val infiniteTransition = rememberInfiniteTransition(label = "rec")
                                    val alpha by infiniteTransition.animateFloat(
                                        initialValue = 0.2f,
                                        targetValue = 1f,
                                        animationSpec = infiniteRepeatable(
                                            animation = tween(600, easing = LinearEasing),
                                            repeatMode = RepeatMode.Reverse
                                        ),
                                        label = "alpha"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (recordingState == RecordingState.PAUSED) Color(0xFFFFB703)
                                                else Color(0xFFFF1744).copy(alpha = alpha)
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val totalSeconds = recordedDurationMs / 1000
                                    val minutes = totalSeconds / 60
                                    val seconds = totalSeconds % 60
                                    Text(
                                        text = if (recordingState == RecordingState.PAUSED) "PAUSED %02d:%02d".format(minutes, seconds)
                                        else "REC %02d:%02d".format(minutes, seconds),
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }

                            // Compact Live Free Storage & Meaningful Time Remaining Pill
                            if (storageSnapshot.availableBytes >= 0L) {
                                val freeStr = VideoStorageCalculator.formatStorageSize(storageSnapshot.availableBytes)
                                val estStr = VideoStorageCalculator.formatRemainingTime(storageSnapshot.estimatedRemainingSeconds)
                                val pillColor = when (storageSnapshot.severity) {
                                    VideoStorageSeverity.CRITICAL -> Color(0xFFFF5252)
                                    VideoStorageSeverity.LOW -> Color(0xFFFFB703)
                                    else -> Color(0xFF94A3B8)
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.Black.copy(alpha = 0.7f),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, pillColor.copy(alpha = 0.45f)),
                                    modifier = Modifier.testTag("video_live_storage_pill")
                                ) {
                                    Text(
                                        text = if (estStr != null) "$freeStr (~$estStr)" else freeStr,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Quality, Stabilization, Audio & Video Pro AUTO/PRO toggle badges
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.6f)
                            ) {
                                Text(
                                    text = selectedQuality.label.substringBefore(" "),
                                    color = Color(0xFF38BDF8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (videoStabilizationState.effectiveStatus == VideoStabilizationStatus.CONFIRMED ||
                            videoStabilizationState.effectiveStatus == VideoStabilizationStatus.CONFIGURED
                        ) {
                            item {
                                val isConfirmed = videoStabilizationState.effectiveStatus == VideoStabilizationStatus.CONFIRMED
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.65f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        if (isConfirmed) Color(0xFF00E676).copy(alpha = 0.55f) else Color(0xFF38BDF8).copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier
                                        .clickable { showVideoHardwareSheet = true }
                                        .testTag("video_stab_status_pill")
                                ) {
                                    Text(
                                        text = if (isConfirmed) "EIS ✓" else "EIS",
                                        color = if (isConfirmed) Color(0xFF00E676) else Color(0xFF38BDF8),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        item {
                            val micTint = when (cameraAudioRouting.supportLevel) {
                                CameraAudioRouteSupportLevel.SILENT_OR_UNPERMITTED -> Color(0xFFFF5252)
                                CameraAudioRouteSupportLevel.LIMITED_BLUETOOTH_BEST_EFFORT -> Color(0xFFFFB703)
                                CameraAudioRouteSupportLevel.SYSTEM_POLICY_WIRED_EXTERNAL -> Color(0xFF00E676)
                                CameraAudioRouteSupportLevel.BUILTIN_SYSTEM_DEFAULT -> Color(0xFF38BDF8)
                            }
                            val micLabel = if (!isAudioEnabled || !hasAudioPermission) {
                                Strings.get(currentLang, cameraAudioRouting.statusLabelKey)
                            } else {
                                cameraAudioRouting.selectedDevice?.name ?: Strings.get(currentLang, cameraAudioRouting.statusLabelKey)
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, micTint.copy(alpha = 0.45f)),
                                modifier = Modifier.clickable(enabled = recordingState == RecordingState.IDLE) {
                                    cameraManager.refreshAudioInputDevices()
                                    showAudioInputSheet = true
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isAudioEnabled && hasAudioPermission) Icons.Default.Mic else Icons.Default.MicOff,
                                        contentDescription = Strings.get(currentLang, "camera_mic_input_title"),
                                        tint = micTint,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = micLabel,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        item {
                            VideoAutoProModeTogglePill(
                                currentLang = currentLang,
                                controlMode = videoProUi.controlMode,
                                isPanelExpanded = isVideoProPanelExpanded,
                                enabled = recordingState != RecordingState.FINALIZING && !isCountingDown,
                                onSelectMode = { mode ->
                                    if (mode == VideoControlMode.PRO) {
                                        showExposureSlider = false
                                        showWhiteBalancePanel = false
                                        isVideoProPanelExpanded = true
                                    } else {
                                        isVideoProPanelExpanded = false
                                    }
                                    cameraManager.setVideoControlMode(mode)
                                    cameraViewModel.setVideoControlMode(mode)
                                },
                                onTogglePanelExpanded = {
                                    isVideoProPanelExpanded = !isVideoProPanelExpanded
                                }
                            )
                        }
                    }
                }
            }

            // PHOTO / VIDEO Mode Switcher Pill
            CameraModeSelectorPill(
                currentLang = currentLang,
                activeMode = activeMode,
                enabled = recordingState == RecordingState.IDLE &&
                    photoCaptureState == PhotoCaptureState.IDLE &&
                    !isCountingDown,
                onSelectMode = { targetMode ->
                    showSettingsMenu = false
                    showWhiteBalancePanel = false
                    cameraViewModel.setMode(targetMode)
                    cameraManager.switchMode(targetMode, previewViewRef)
                }
            )

            // Big Shutter / Recording Buttons Row
            if (isPhotoMode) {
                PhotoBottomBarControls(
                    currentLang = currentLang,
                    captureState = photoCaptureState,
                    isCountingDown = isCountingDown,
                    countdownValue = countdownValue,
                    lastThumbnailUri = uiState.lastCapturedPhotoThumbnailUri,
                    showGrid = showGrid,
                    selectedAspectRatio = selectedPhotoAspectRatio,
                    onThumbnailClick = {
                        selectedProjectId?.let { pId -> onNavigateToProject(pId) }
                    },
                    onShutterClick = { startPhotoCaptureFlow() },
                    onToggleGrid = { cameraViewModel.togglePhotoGrid() },
                    onCycleAspectRatio = {
                        val ratios = supportedPhotoAspectRatios.ifEmpty { listOf(PhotoAspectRatio.RATIO_4_3) }
                        val nextIdx = (ratios.indexOf(selectedPhotoAspectRatio) + 1) % ratios.size
                        val nextAspect = ratios[nextIdx]
                        previewViewRef?.let { pv ->
                            cameraManager.setPhotoAspectRatio(nextAspect, pv)
                            cameraViewModel.syncPhotoHardwareSelections(
                                aspectRatio = cameraManager.selectedPhotoAspectRatio.value,
                                resolutionKey = cameraManager.selectedPhotoResolution.value?.key ?: ""
                            )
                        }
                    }
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Left: Rule of Thirds Grid Quick Toggle (Camera Studio only)
                    IconButton(
                        onClick = { cameraViewModel.toggleGrid() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (showGrid) Color(0xFF38BDF8) else Color.Black.copy(alpha = 0.6f))
                            .testTag("camera_grid_toggle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridOn,
                            contentDescription = "Rule of Thirds Grid",
                            tint = if (showGrid) Color(0xFF0F172A) else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                // Center: Big Shutter / Record Button
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.2f))
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (recordingState) {
                        RecordingState.IDLE -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(Color(0xFFFF5252), Color(0xFFFF1744))))
                                    .clickable { startRecordingFlow() }
                                    .testTag("camera_record_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                )
                            }
                        }
                        RecordingState.COUNTDOWN -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(Color(0xFFFFB703)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("$countdownValue", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Color.Black)
                            }
                        }
                        RecordingState.RECORDING, RecordingState.PAUSED -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF1744))
                                    .clickable { cameraManager.stopRecording() }
                                    .testTag("camera_stop_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.White)
                                )
                            }
                        }
                        RecordingState.FINALIZING -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(40.dp),
                                color = Color.White,
                                strokeWidth = 3.dp
                            )
                        }
                    }
                }

                // Right: Pause / Resume during recording OR quick Mic Mute/Unmute when idle
                if (recordingState == RecordingState.RECORDING || recordingState == RecordingState.PAUSED) {
                    IconButton(
                        onClick = {
                            if (recordingState == RecordingState.RECORDING) cameraManager.pauseRecording()
                            else cameraManager.resumeRecording()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                            .testTag("camera_pause_resume_button")
                    ) {
                        Icon(
                            imageVector = if (recordingState == RecordingState.RECORDING) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (recordingState == RecordingState.RECORDING) "Pause" else "Resume",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            cameraManager.toggleAudio()
                            cameraViewModel.syncHardwareSelections(isAudioEnabled = cameraManager.isAudioEnabled.value)
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (isAudioEnabled) Color.Black.copy(alpha = 0.6f) else Color(0xFF450A0A).copy(alpha = 0.8f))
                            .testTag("camera_audio_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isAudioEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                            contentDescription = "Toggle Microphone",
                            tint = if (isAudioEnabled) Color.White else Color(0xFFFF5252),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                }
            }
        }
    }

    // 9. Project Selector Bottom Sheet
    if (showProjectSelectorSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProjectSelectorSheet = false },
            containerColor = Color(0xFF0F172A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Strings.get(currentLang, "select_project"),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    IconButton(onClick = { showNewProjectDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "New Project", tint = Color(0xFF38BDF8))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (activeProjects.isEmpty()) {
                    Text(
                        text = Strings.get(currentLang, "no_projects_found"),
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activeProjects) { proj ->
                            val isSel = proj.id == selectedProjectId
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) Color(0xFF1E293B) else Color(0xFF131D31),
                                border = if (isSel) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8)) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        cameraViewModel.selectProject(proj.id)
                                        showProjectSelectorSheet = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = if (isSel) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(proj.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        if (proj.description.isNotBlank()) {
                                            Text(proj.description, color = Color(0xFF94A3B8), fontSize = 11.sp, maxLines = 1)
                                        }
                                    }
                                    if (isSel) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF38BDF8))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // (Teleprompter/script sheets and dialogs removed from Camera Studio)

    // 12. New Project Dialog
    if (showNewProjectDialog) {
        var newProjName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            title = { Text(Strings.get(currentLang, "create_project"), color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newProjName,
                    onValueChange = { newProjName = it },
                    label = { Text(Strings.get(currentLang, "project_name")) },
                    placeholder = { Text(Strings.get(currentLang, "default_project_name"), color = Color(0xFF64748B)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF38BDF8)
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = if (newProjName.isNotBlank()) newProjName.trim() else Strings.get(currentLang, "default_project_name")
                        scope.launch {
                            val p = projectRepository.createProject(
                                name = finalName,
                                projectType = "video",
                                language = currentLang.code
                            )
                            cameraViewModel.selectProject(p.id)
                            showNewProjectDialog = false
                            showProjectSelectorSheet = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8))
                ) {
                    Text(Strings.get(currentLang, "create"), color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            },
            containerColor = Color(0xFF0F172A)
        )
    }

    // 13. Post-Recording Review Dialog (with truthful metadata summary & optional Gallery export)
    reviewResult?.let { result ->
        var isExportingGalleryOnly by remember(result.uriString) { mutableStateOf(false) }
        var galleryExportedForReview by remember(result.uriString) { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { /* Require deliberate action */ },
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

                    val fpsTag = result.extractedFrameRate?.let { " @ ${"%.0f".format(it)}fps" }.orEmpty()
                    val codecTag = result.codecMimeType?.substringAfter("video/")?.uppercase(Locale.US)?.let { " • $it" }.orEmpty()
                    Text("${Strings.get(currentLang, "resolution")}: ${result.width} x ${result.height}$fpsTag$codecTag", color = Color(0xFF94A3B8), fontSize = 12.sp)

                    Text("Saved location: project/recorded_media/", color = Color(0xFF38BDF8), fontSize = 11.sp)

                    OutlinedButton(
                        onClick = {
                            if (isSavingMedia || isExportingGalleryOnly) return@OutlinedButton
                            isExportingGalleryOnly = true
                            scope.launch {
                                val exp = cameraViewModel.exportReviewedRecordingToGalleryOnly(context.applicationContext)
                                isExportingGalleryOnly = false
                                when (exp) {
                                    is GalleryExportResult.Success -> {
                                        galleryExportedForReview = true
                                        Toast.makeText(context, Strings.get(currentLang, "video_gallery_export_success"), Toast.LENGTH_SHORT).show()
                                    }
                                    is GalleryExportResult.Failure -> {
                                        Toast.makeText(context, "${Strings.get(currentLang, "video_gallery_export_failed")}: ${exp.reason}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        enabled = !isSavingMedia && !isExportingGalleryOnly,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (galleryExportedForReview) Color(0xFF00E676) else Color(0xFF38BDF8)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_save_gallery_button")
                    ) {
                        if (isExportingGalleryOnly) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color(0xFF38BDF8), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = if (galleryExportedForReview) Icons.Default.Check else Icons.Default.SaveAlt,
                                contentDescription = null,
                                tint = if (galleryExportedForReview) Color(0xFF00E676) else Color(0xFF38BDF8),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = Strings.get(currentLang, "video_save_to_gallery"),
                                color = if (galleryExportedForReview) Color(0xFF00E676) else Color(0xFF38BDF8),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val pId = selectedProjectId ?: return@Button
                            if (isSavingMedia || isExportingGalleryOnly) return@Button
                            val shouldAutoExport = uiState.videoSettings.autoExportToGallery && !galleryExportedForReview
                            scope.launch {
                                val outcome = cameraViewModel.saveReviewedRecordingWithOutcome(
                                    projectId = pId,
                                    appContext = context.applicationContext,
                                    exportToGallery = shouldAutoExport
                                )
                                if (outcome.savedToProject) {
                                    val msg = when (val exp = outcome.galleryExportResult) {
                                        is GalleryExportResult.Success -> Strings.get(currentLang, "video_saved_project_and_gallery")
                                        is GalleryExportResult.Failure -> "${Strings.get(currentLang, "recording_saved")} (${exp.reason})"
                                        null -> Strings.get(currentLang, "recording_saved")
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    onNavigateToProject(pId)
                                }
                            }
                        },
                        enabled = !isSavingMedia && !isExportingGalleryOnly,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8))
                    ) {
                        if (isSavingMedia) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color(0xFF0F172A), strokeWidth = 2.dp)
                        } else {
                            Text("Save & Open", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }

                    Button(
                        onClick = {
                            val pId = selectedProjectId ?: return@Button
                            if (isSavingMedia || isExportingGalleryOnly) return@Button
                            val shouldAutoExport = uiState.videoSettings.autoExportToGallery && !galleryExportedForReview
                            scope.launch {
                                val outcome = cameraViewModel.saveReviewedRecordingWithOutcome(
                                    projectId = pId,
                                    appContext = context.applicationContext,
                                    exportToGallery = shouldAutoExport
                                )
                                if (outcome.savedToProject) {
                                    val msg = when (val exp = outcome.galleryExportResult) {
                                        is GalleryExportResult.Success -> Strings.get(currentLang, "video_saved_project_and_gallery")
                                        is GalleryExportResult.Failure -> "${Strings.get(currentLang, "recording_saved")} (${exp.reason})"
                                        null -> Strings.get(currentLang, "recording_saved")
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = !isSavingMedia && !isExportingGalleryOnly,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                    ) {
                        if (isSavingMedia) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.Black, strokeWidth = 2.dp)
                        } else {
                            Text(Strings.get(currentLang, "save_to_project"), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        if (!isSavingMedia && !isExportingGalleryOnly) {
                            cameraViewModel.requestDiscardConfirmation(true)
                        }
                    },
                    enabled = !isSavingMedia && !isExportingGalleryOnly
                ) {
                    Text(Strings.get(currentLang, "discard"), color = Color(0xFFFF5252))
                }
            },
            containerColor = Color(0xFF0F172A)
        )
    }

    // Discard Confirmation Dialog (Video)
    if (showDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { cameraViewModel.requestDiscardConfirmation(false) },
            title = { Text(Strings.get(currentLang, "discard"), color = Color(0xFFFF5252), fontWeight = FontWeight.Bold) },
            text = { Text(Strings.get(currentLang, "discard_warning"), color = Color.White) },
            confirmButton = {
                Button(
                    onClick = {
                        cameraViewModel.discardReviewedRecording()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252))
                ) {
                    Text(Strings.get(currentLang, "delete"), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { cameraViewModel.requestDiscardConfirmation(false) }) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            },
            containerColor = Color(0xFF0F172A)
        )
    }

    // 13b. Post-Photo Review Dialog & Discard Confirmation
    photoReviewResult?.let { photoResult ->
        PhotoCaptureReviewDialog(
            currentLang = currentLang,
            result = photoResult,
            defaultDestination = uiState.photoSettings.saveDestination,
            isSavingMedia = isSavingMedia,
            onSaveProjectOnly = {
                scope.launch {
                    val pId = cameraViewModel.resolveOrCreateStandaloneProjectId(
                        defaultProjectName = Strings.get(currentLang, "camera_capture_project"),
                        languageCode = currentLang.code
                    ) ?: return@launch
                    val outcome = cameraViewModel.saveReviewedPhoto(
                        projectId = pId,
                        appContext = context.applicationContext,
                        exportToGallery = false
                    )
                    if (outcome.savedToProject) {
                        Toast.makeText(context, Strings.get(currentLang, "photo_saved_project"), Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, Strings.get(currentLang, "error"), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onSaveProjectAndGallery = {
                scope.launch {
                    val pId = cameraViewModel.resolveOrCreateStandaloneProjectId(
                        defaultProjectName = Strings.get(currentLang, "camera_capture_project"),
                        languageCode = currentLang.code
                    ) ?: return@launch
                    val outcome = cameraViewModel.saveReviewedPhoto(
                        projectId = pId,
                        appContext = context.applicationContext,
                        exportToGallery = true
                    )
                    if (outcome.savedToProject) {
                        val export = outcome.galleryExportResult
                        val msg = if (export is GalleryExportResult.Failure) {
                            "${Strings.get(currentLang, "photo_saved_project")} (${export.reason})"
                        } else {
                            Strings.get(currentLang, "photo_saved_gallery")
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, Strings.get(currentLang, "error"), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onRetake = {
                cameraViewModel.discardReviewedPhoto()
            },
            onRequestDiscard = {
                cameraViewModel.requestPhotoDiscardConfirmation(true)
            }
        )
    }

    if (showPhotoDiscardConfirmation) {
        AlertDialog(
            onDismissRequest = { cameraViewModel.requestPhotoDiscardConfirmation(false) },
            title = { Text(Strings.get(currentLang, "discard"), color = Color(0xFFFF5252), fontWeight = FontWeight.Bold) },
            text = { Text(Strings.get(currentLang, "photo_discard_warning"), color = Color.White) },
            confirmButton = {
                Button(
                    onClick = {
                        cameraViewModel.discardReviewedPhoto()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252))
                ) {
                    Text(Strings.get(currentLang, "delete"), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { cameraViewModel.requestPhotoDiscardConfirmation(false) }) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            },
            containerColor = Color(0xFF0F172A)
        )
    }

    // 14. External Microphone Input & Routing Transparency Bottom Sheet
    if (showAudioInputSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAudioInputSheet = false },
            containerColor = Color(0xFF0F172A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Strings.get(currentLang, "camera_mic_input_title"),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { cameraManager.refreshAudioInputDevices() }) {
                            Icon(Icons.Default.Refresh, contentDescription = Strings.get(currentLang, "refresh"), tint = Color(0xFF38BDF8))
                        }
                        TextButton(
                            onClick = {
                                showAudioInputSheet = false
                                onOpenMicTest()
                            }
                        ) {
                            Text(Strings.get(currentLang, "camera_mic_open_test"), color = Color(0xFF00E676), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Honest Platform Routing Capability & Limitation Notice
                val noteKey = cameraAudioRouting.limitationNoticeKey ?: "camera_mic_policy_note"
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (cameraAudioRouting.supportLevel == CameraAudioRouteSupportLevel.LIMITED_BLUETOOTH_BEST_EFFORT) {
                        Color(0xFF451A03)
                    } else {
                        Color(0xFF131D31)
                    },
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (cameraAudioRouting.supportLevel == CameraAudioRouteSupportLevel.LIMITED_BLUETOOTH_BEST_EFFORT) Color(0xFFFFB703) else Color(0xFF1E293B)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = if (cameraAudioRouting.supportLevel == CameraAudioRouteSupportLevel.LIMITED_BLUETOOTH_BEST_EFFORT) Color(0xFFFFB703) else Color(0xFF38BDF8),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Strings.get(currentLang, noteKey),
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp
                        )
                    }
                }

                if (cameraAudioRouting.availableDevices.isEmpty()) {
                    Text(
                        text = Strings.get(currentLang, "camera_mic_none_detected"),
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(cameraAudioRouting.availableDevices) { dev ->
                            val isSel = cameraAudioRouting.selectedDevice?.id == dev.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) Color(0xFF1E293B) else Color(0xFF131D31),
                                border = if (isSel) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8)) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        cameraManager.selectCameraMicrophone(dev)
                                        showAudioInputSheet = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (dev.isUsbDevice) Icons.Default.Usb else if (dev.type.isExternal) Icons.Default.HeadsetMic else Icons.Default.Mic,
                                        contentDescription = null,
                                        tint = if (isSel) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dev.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = Strings.get(currentLang, dev.type.displayNameKey),
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                    }
                                    if (isSel) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF38BDF8))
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

    // 15. Phase 04C Video Hardware Capabilities, Stabilization, Dynamic Range & Compatibility Sheet
    if (showVideoHardwareSheet && !isPhotoMode) {
        VideoHardwareCapabilitySheet(
            currentLang = currentLang,
            capabilities = videoHardwareCapabilities,
            stabilizationState = videoStabilizationState,
            dynamicRangeCapabilities = videoDynamicRangeCapabilities,
            compatibilityMatrix = videoCompatibilityMatrix,
            canChangeStabilization = recordingState == RecordingState.IDLE,
            onSelectStabilization = { stabMode ->
                cameraManager.setVideoStabilizationType(stabMode, previewViewRef)
                cameraViewModel.setVideoStabilizationType(
                    cameraManager.videoStabilizationState.value.selectedType
                )
            },
            onDismiss = { showVideoHardwareSheet = false }
        )
    }
}

@Composable
fun CameraPermissionDeniedScreen(
    currentLang: AppLanguage,
    onGrantClicked: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = Color(0xFF0F172A)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AppLogo(
                size = 44.dp,
                contentDescription = Strings.get(currentLang, "app_name")
            )
            Spacer(modifier = Modifier.height(16.dp))
            Icon(
                imageVector = Icons.Default.Videocam,
                contentDescription = null,
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = Strings.get(currentLang, "camera_permission_required"),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = Strings.get(currentLang, "camera_permission_desc"),
                fontSize = 14.sp,
                color = Color(0xFF94A3B8),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onGrantClicked,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(0.8f)
            ) {
                Text(Strings.get(currentLang, "grant_permission"), color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))
            TextButton(onClick = onBack) {
                Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
            }
        }
    }
}
