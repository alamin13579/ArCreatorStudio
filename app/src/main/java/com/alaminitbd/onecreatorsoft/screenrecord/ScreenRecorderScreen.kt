package com.alaminitbd.onecreatorsoft.screenrecord

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.data.ProjectRepository
import com.alaminitbd.onecreatorsoft.data.ProjectStatus
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScreenRecorderScreen(
    currentLang: AppLanguage,
    projectRepository: ProjectRepository,
    scope: CoroutineScope,
    initialProjectId: String? = null,
    onNavigateBack: () -> Unit,
    onNavigateToProject: (String) -> Unit = {},
    onNavigateToCompressor: (projectId: String, assetId: String) -> Unit = { _, _ -> },
    onNavigateToAudioExtractor: (projectId: String, assetId: String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val preferencesManager = remember { PreferencesManager(context.applicationContext) }

    val recordState by ScreenRecorderStateHolder.state.collectAsState()
    val elapsedMs by ScreenRecorderStateHolder.elapsedMs.collectAsState()
    val countdownRemainingSec by ScreenRecorderStateHolder.countdownRemainingSec.collectAsState()
    val errorMessage by ScreenRecorderStateHolder.errorMessage.collectAsState()
    val completedRecording by ScreenRecorderStateHolder.completedRecording.collectAsState()
    val activeConfigSummary by ScreenRecorderStateHolder.activeConfigSummary.collectAsState()
    val audioTelemetry by ScreenRecorderStateHolder.audioTelemetry.collectAsState()
    val runtimeAudioNotice by ScreenRecorderStateHolder.runtimeAudioNotice.collectAsState()

    val activeProjectsFlow = remember { projectRepository.getProjectsByStatus(ProjectStatus.ACTIVE) }
    val activeProjects by activeProjectsFlow.collectAsState(initial = emptyList())

    val savedSettings by preferencesManager.screenRecorderSettingsFlow.collectAsState(
        initial = ScreenRecordSettings()
    )

    var selectedProjectId by remember { mutableStateOf(initialProjectId) }
    LaunchedEffect(activeProjects, initialProjectId) {
        if (selectedProjectId == null && activeProjects.isNotEmpty()) {
            selectedProjectId = initialProjectId ?: activeProjects.first().id
        }
    }
    val currentProject = activeProjects.firstOrNull { it.id == selectedProjectId }

    var activeTabIndex by remember { mutableIntStateOf(0) } // 0 = Recorder, 1 = My Captures
    var showProjectSheet by remember { mutableStateOf(false) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var isSavingMedia by remember { mutableStateOf(false) }
    var isExportingGallery by remember { mutableStateOf(false) }

    val (screenW, screenH, densityDpi) = remember { readDisplayMetrics(context) }
    val capabilities = remember(screenW, screenH) {
        ScreenRecorderCapabilityHelper.probeDeviceAvcCapabilities(screenW, screenH)
    }
    val resolvedPreview = remember(savedSettings, screenW, screenH, capabilities) {
        ScreenRecorderCapabilityHelper.resolveAndValidate(
            settings = savedSettings,
            displayWidth = screenW,
            displayHeight = screenH,
            capabilities = capabilities
        )
    }

    var availableBytes by remember { mutableStateOf(ProjectStorageManager.getAvailableStorageBytes(context)) }
    val hasEnoughStorage = ScreenRecorderDimensionHelper.hasSufficientStorage(availableBytes)
    val availableMb = (availableBytes / (1024L * 1024L)).coerceAtLeast(0L)

    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasNotificationPerm by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    var countdownJob by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            countdownJob?.cancel()
            if (ScreenRecorderStateHolder.state.value == ScreenRecordState.COUNTDOWN) {
                ScreenRecorderStateHolder.cancelCountdown()
            }
        }
    }

    fun updateSettings(transform: (ScreenRecordSettings) -> ScreenRecordSettings) {
        val next = transform(savedSettings)
        scope.launch { preferencesManager.updateScreenRecorderSettings(next) }
    }

    fun dispatchServiceStart(
        resultCode: Int,
        dataIntent: Intent,
        projectId: String,
        settingsToUse: ScreenRecordSettings
    ) {
        val matchingQuality = settingsToUse.matchingQualityPreset() ?: ScreenRecordQuality.FHD_1080P
        val (effectiveAudio, _) = ScreenRecorderCapabilityHelper.resolveEffectiveAudioMode(
            requested = settingsToUse.audioMode,
            sdkInt = Build.VERSION.SDK_INT,
            hasRecordAudioPermission = hasAudioPerm,
            hasAacEncoder = capabilities.hasAacEncoder
        )
        val serviceIntent = ScreenRecorderService.createStartIntent(
            context = context,
            resultCode = resultCode,
            projectionData = dataIntent,
            projectId = projectId,
            quality = matchingQuality,
            audioMode = effectiveAudio,
            width = screenW,
            height = screenH,
            densityDpi = densityDpi,
            settings = settingsToUse.copy(audioMode = effectiveAudio),
            sessionId = ScreenRecorderStateHolder.activeSessionId.value
        )
        ContextCompat.startForegroundService(context, serviceIntent)
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pId = selectedProjectId
        val dataIntent = result.data
        if (result.resultCode == Activity.RESULT_OK && dataIntent != null && !pId.isNullOrBlank()) {
            val capturedSettings = savedSettings
            val countdownSeconds = capturedSettings.countdown.seconds
            if (countdownSeconds > 0) {
                if (!ScreenRecorderStateHolder.tryStartCountdown(pId, countdownSeconds)) {
                    Toast.makeText(context, Strings.get(currentLang, "screen_rec_already_active"), Toast.LENGTH_SHORT).show()
                    return@rememberLauncherForActivityResult
                }
                countdownJob?.cancel()
                countdownJob = scope.launch {
                    for (sec in countdownSeconds downTo 1) {
                        if (ScreenRecorderStateHolder.state.value != ScreenRecordState.COUNTDOWN) return@launch
                        ScreenRecorderStateHolder.updateCountdownSeconds(sec)
                        delay(1000L)
                    }
                    if (ScreenRecorderStateHolder.transitionCountdownToPreparing()) {
                        dispatchServiceStart(result.resultCode, dataIntent, pId, capturedSettings)
                    }
                }
            } else {
                if (!ScreenRecorderStateHolder.tryAcquireSession(pId)) {
                    Toast.makeText(context, Strings.get(currentLang, "screen_rec_already_active"), Toast.LENGTH_SHORT).show()
                    return@rememberLauncherForActivityResult
                }
                dispatchServiceStart(result.resultCode, dataIntent, pId, capturedSettings)
            }
        } else {
            Toast.makeText(context, Strings.get(currentLang, "screen_rec_consent_denied"), Toast.LENGTH_SHORT).show()
        }
    }

    fun launchSystemScreenCaptureConsent() {
        val projId = selectedProjectId
        if (projId.isNullOrBlank()) {
            showProjectSheet = true
            return
        }
        if (!ScreenRecorderStateHolder.canStartNewSession()) {
            Toast.makeText(context, Strings.get(currentLang, "screen_rec_already_active"), Toast.LENGTH_SHORT).show()
            return
        }
        availableBytes = ProjectStorageManager.getAvailableStorageBytes(context)
        if (!ScreenRecorderDimensionHelper.hasSufficientStorage(availableBytes)) {
            Toast.makeText(context, Strings.get(currentLang, "screen_rec_low_storage"), Toast.LENGTH_LONG).show()
            return
        }
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mpm == null) {
            ScreenRecorderStateHolder.markError("MediaProjection service unavailable on this device.")
            return
        }
        mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    val runtimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasNotificationPerm = perms[Manifest.permission.POST_NOTIFICATIONS] ?: hasNotificationPerm
        }
        hasAudioPerm = perms[Manifest.permission.RECORD_AUDIO] ?: hasAudioPerm

        if (savedSettings.audioMode.requiresRecordAudioPermission && !hasAudioPerm) {
            updateSettings { it.copy(audioMode = ScreenRecordAudioMode.VIDEO_ONLY) }
            Toast.makeText(context, Strings.get(currentLang, "screen_rec_mic_fallback"), Toast.LENGTH_SHORT).show()
        }
        launchSystemScreenCaptureConsent()
    }

    fun startScreenRecordingFlow() {
        if (!com.alaminitbd.onecreatorsoft.auth.AuthGateManager.isAuthenticated()) {
            Toast.makeText(context, Strings.get(currentLang, "login_required"), Toast.LENGTH_LONG).show()
            return
        }
        val selectedAvail = ScreenRecorderCapabilityHelper.evaluateAudioModeAvailability(
            mode = savedSettings.audioMode,
            sdkInt = Build.VERSION.SDK_INT,
            hasRecordAudioPermission = hasAudioPerm,
            hasAacEncoder = capabilities.hasAacEncoder
        )
        if (!selectedAvail.isReadyToRecord) {
            val reasonText = selectedAvail.unavailabilityReasonKey?.let { Strings.get(currentLang, it) }
                ?: Strings.get(currentLang, "screen_rec_internal_unsupported")
            Toast.makeText(context, reasonText, Toast.LENGTH_LONG).show()
            return
        }
        val missing = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPerm) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (savedSettings.audioMode.requiresRecordAudioPermission && !hasAudioPerm) {
            missing.add(Manifest.permission.RECORD_AUDIO)
        }
        if (missing.isNotEmpty()) {
            runtimePermissionLauncher.launch(missing.toTypedArray())
        } else {
            launchSystemScreenCaptureConsent()
        }
    }

    val isSessionLocked = recordState == ScreenRecordState.RECORDING ||
        recordState == ScreenRecordState.PAUSED ||
        recordState == ScreenRecordState.PREPARING ||
        recordState == ScreenRecordState.COUNTDOWN ||
        recordState == ScreenRecordState.FINALIZING

    BackHandler {
        when (recordState) {
            ScreenRecordState.COUNTDOWN -> {
                countdownJob?.cancel()
                ScreenRecorderStateHolder.cancelCountdown()
            }
            ScreenRecordState.RECORDING,
            ScreenRecordState.PAUSED,
            ScreenRecordState.PREPARING -> {
                context.startService(ScreenRecorderService.createStopIntent(context))
            }
            else -> onNavigateBack()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppLogo(
                            size = 24.dp,
                            contentDescription = Strings.get(currentLang, "app_name")
                        )
                        Text(
                            text = Strings.get(currentLang, "screen_recorder_title"),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 18.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            when (recordState) {
                                ScreenRecordState.COUNTDOWN -> {
                                    countdownJob?.cancel()
                                    ScreenRecorderStateHolder.cancelCountdown()
                                }
                                ScreenRecordState.RECORDING,
                                ScreenRecordState.PAUSED,
                                ScreenRecordState.PREPARING -> {
                                    context.startService(ScreenRecorderService.createStopIntent(context))
                                }
                                else -> onNavigateBack()
                            }
                        },
                        modifier = Modifier.testTag("screen_recorder_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = Strings.get(currentLang, "back"),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TabRow(
                selectedTabIndex = activeTabIndex,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(
                    selected = activeTabIndex == 0,
                    onClick = { activeTabIndex = 0 },
                    text = {
                        Text(
                            text = Strings.get(currentLang, "screen_rec_tab_recorder"),
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier.testTag("screen_recorder_tab_recorder")
                )
                Tab(
                    selected = activeTabIndex == 1,
                    onClick = { activeTabIndex = 1 },
                    text = {
                        Text(
                            text = Strings.get(currentLang, "screen_rec_tab_captures"),
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier.testTag("screen_recorder_tab_captures")
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (activeTabIndex == 1) {
                        MyCapturesGallerySection(
                            currentLang = currentLang,
                            projectRepository = projectRepository,
                            projects = activeProjects,
                            scope = scope,
                            onEditInVideoEditor = { pId -> onNavigateToProject(pId) },
                            onCompressVideo = onNavigateToCompressor,
                            onExtractAudio = onNavigateToAudioExtractor
                        )
                    } else {
                        // Target Project Picker Card
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("screen_recorder_project_picker")
                                .clickable(enabled = !isSessionLocked) {
                                    showProjectSheet = true
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = Strings.get(currentLang, "select_project"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = Strings.get(currentLang, "select_project"),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = currentProject?.name ?: Strings.get(currentLang, "screen_rec_pick_or_create_project"),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                TextButton(
                                    onClick = { showNewProjectDialog = true },
                                    enabled = !isSessionLocked
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(Strings.get(currentLang, "create"), fontSize = 12.sp)
                                }
                            }
                        }

                        // Storage Warning Banner if < 50 MB
                        if (!hasEnoughStorage) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = Strings.get(currentLang, "screen_rec_insufficient_storage"),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = Strings.get(currentLang, "screen_rec_low_storage"),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Live Recording / Countdown / Completed Status Card
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.5.dp,
                                when (recordState) {
                                    ScreenRecordState.RECORDING,
                                    ScreenRecordState.ERROR -> MaterialTheme.colorScheme.error
                                    ScreenRecordState.PAUSED -> MaterialTheme.colorScheme.tertiary
                                    ScreenRecordState.COMPLETED,
                                    ScreenRecordState.COUNTDOWN -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                when (recordState) {
                                    ScreenRecordState.IDLE, ScreenRecordState.ERROR -> {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(64.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Videocam,
                                                    contentDescription = Strings.get(currentLang, "screen_recorder_title"),
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(32.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = Strings.get(currentLang, "screen_rec_ready_title"),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Text(
                                                text = resolvedPreview.summaryLabel,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (!errorMessage.isNullOrBlank()) {
                                            Text(
                                                text = errorMessage!!,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        updateSettings { it.copy(audioMode = ScreenRecordAudioMode.MICROPHONE) }
                                                        ScreenRecorderStateHolder.clearCompletedAndReset()
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("screen_record_fallback_mic_btn")
                                                ) {
                                                    Text(Strings.get(currentLang, "screen_rec_switch_to_mic"), fontSize = 11.sp)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        updateSettings { it.copy(audioMode = ScreenRecordAudioMode.VIDEO_ONLY) }
                                                        ScreenRecorderStateHolder.clearCompletedAndReset()
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("screen_record_fallback_video_btn")
                                                ) {
                                                    Text(Strings.get(currentLang, "screen_rec_switch_to_video_only"), fontSize = 11.sp)
                                                }
                                            }
                                        } else {
                                            Text(
                                                text = Strings.get(currentLang, "screen_rec_ready_subtitle"),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (resolvedPreview.fallbackWarnings.isNotEmpty()) {
                                            Text(
                                                text = "${Strings.get(currentLang, "screen_rec_unsupported_config")}: ${resolvedPreview.fallbackWarnings.first()}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                        }
                                        Button(
                                            onClick = { startScreenRecordingFlow() },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = MaterialTheme.colorScheme.onError
                                            ),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .testTag("screen_record_start_button")
                                        ) {
                                            Icon(Icons.Default.FiberManualRecord, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = Strings.get(currentLang, "screen_rec_start_btn"),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                        }
                                    }

                                    ScreenRecordState.COUNTDOWN -> {
                                        Text(
                                            text = Strings.get(currentLang, "screen_rec_countdown_starting"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(84.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "$countdownRemainingSec",
                                                    fontSize = 36.sp,
                                                    fontWeight = FontWeight.Black,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                countdownJob?.cancel()
                                                ScreenRecorderStateHolder.cancelCountdown()
                                            },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("screen_record_cancel_countdown_btn")
                                        ) {
                                            Text(Strings.get(currentLang, "screen_rec_cancel_countdown"))
                                        }
                                    }

                                    ScreenRecordState.PREPARING, ScreenRecordState.FINALIZING -> {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(40.dp)
                                        )
                                        Text(
                                            text = if (recordState == ScreenRecordState.PREPARING) {
                                                Strings.get(currentLang, "screen_rec_preparing")
                                            } else {
                                                Strings.get(currentLang, "screen_rec_finalizing")
                                            },
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp
                                        )
                                    }

                                    ScreenRecordState.RECORDING, ScreenRecordState.PAUSED -> {
                                        val isCurrentlyPaused = recordState == ScreenRecordState.PAUSED
                                        val pulse = rememberInfiniteTransition(label = "rec_pulse")
                                        val dotAlpha by pulse.animateFloat(
                                            initialValue = 0.3f,
                                            targetValue = 1.0f,
                                            animationSpec = infiniteRepeatable(
                                                animation = tween(600, easing = LinearEasing),
                                                repeatMode = RepeatMode.Reverse
                                            ),
                                            label = "pulse_alpha"
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isCurrentlyPaused) {
                                                            MaterialTheme.colorScheme.tertiary
                                                        } else {
                                                            MaterialTheme.colorScheme.error.copy(alpha = dotAlpha)
                                                        }
                                                    )
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            val sec = elapsedMs / 1000L
                                            val prefix = if (isCurrentlyPaused) {
                                                Strings.get(currentLang, "screen_rec_paused_status")
                                            } else {
                                                Strings.get(currentLang, "screen_rec_recording_status")
                                            }
                                            Text(
                                                text = "$prefix %02d:%02d".format(sec / 60L, sec % 60L),
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Black,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = activeConfigSummary.ifBlank { resolvedPreview.summaryLabel } +
                                                " • ${Strings.get(currentLang, savedSettings.audioMode.labelKey)}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        if (savedSettings.audioMode.usesCustomMuxerPipeline) {
                                            AudioTelemetryMonitorCard(
                                                currentLang = currentLang,
                                                audioMode = savedSettings.audioMode,
                                                telemetry = audioTelemetry,
                                                runtimeNotice = runtimeAudioNotice
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    val svcIntent = if (isCurrentlyPaused) {
                                                        ScreenRecorderService.createResumeIntent(context)
                                                    } else {
                                                        ScreenRecorderService.createPauseIntent(context)
                                                    }
                                                    context.startService(svcIntent)
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                                ),
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(50.dp)
                                                    .testTag("screen_record_pause_resume_button")
                                            ) {
                                                Icon(
                                                    imageVector = if (isCurrentlyPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                                    contentDescription = null
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = if (isCurrentlyPaused) {
                                                        Strings.get(currentLang, "screen_rec_resume_btn")
                                                    } else {
                                                        Strings.get(currentLang, "screen_rec_pause_btn")
                                                    },
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            Button(
                                                onClick = { context.startService(ScreenRecorderService.createStopIntent(context)) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                                ),
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(50.dp)
                                                    .testTag("screen_record_stop_button")
                                            ) {
                                                Icon(Icons.Default.Stop, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = Strings.get(currentLang, "screen_rec_stop_btn"),
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    ScreenRecordState.COMPLETED -> {
                                        val rec = completedRecording
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(42.dp)
                                        )
                                        Text(
                                            text = Strings.get(currentLang, "recording_details"),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (rec != null) {
                                            val sizeMb = "%.1f MB".format(rec.fileSizeBytes / (1024f * 1024f))
                                            val durSec = rec.durationMs / 1000L
                                            Text(
                                                text = "${rec.file.name}\n${rec.width}x${rec.height} • ${rec.fps}fps • %02d:%02d • $sizeMb".format(durSec / 60L, durSec % 60L),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (rec.noAudioCapturedWarning && rec.audioModeUsed != ScreenRecordAudioMode.VIDEO_ONLY) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        text = "${Strings.get(currentLang, "screen_rec_no_audio_captured")}: ${runtimeAudioNotice ?: Strings.get(currentLang, "screen_rec_audio_capture_not_allowed")}",
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                        fontSize = 11.sp,
                                                        modifier = Modifier.padding(10.dp)
                                                    )
                                                }
                                            }

                                            // Preserved Save to Project + Dedicated Edit in Video Editor
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    onClick = {
                                                        if (isSavingMedia || !rec.file.exists() || rec.file.length() <= 0L) {
                                                            Toast.makeText(context, Strings.get(currentLang, "screen_rec_file_missing"), Toast.LENGTH_SHORT).show()
                                                            return@Button
                                                        }
                                                        isSavingMedia = true
                                                        scope.launch {
                                                            try {
                                                                projectRepository.registerRecordedVideo(
                                                                    projectId = rec.projectId,
                                                                    videoFile = rec.file,
                                                                    durationMs = rec.durationMs,
                                                                    width = rec.width,
                                                                    height = rec.height
                                                                )
                                                                Toast.makeText(context, Strings.get(currentLang, "recording_saved"), Toast.LENGTH_SHORT).show()
                                                                ScreenRecorderStateHolder.clearCompletedAndReset()
                                                                activeTabIndex = 1
                                                            } finally {
                                                                isSavingMedia = false
                                                            }
                                                        }
                                                    },
                                                    enabled = !isSavingMedia,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("screen_record_save_button")
                                                ) {
                                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = Strings.get(currentLang, "save_to_project"),
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp
                                                    )
                                                }

                                                Button(
                                                    onClick = {
                                                        if (isSavingMedia || !rec.file.exists() || rec.file.length() <= 0L) {
                                                            Toast.makeText(context, Strings.get(currentLang, "screen_rec_file_missing"), Toast.LENGTH_SHORT).show()
                                                            return@Button
                                                        }
                                                        isSavingMedia = true
                                                        scope.launch {
                                                            try {
                                                                val asset = projectRepository.registerRecordedVideo(
                                                                    projectId = rec.projectId,
                                                                    videoFile = rec.file,
                                                                    durationMs = rec.durationMs,
                                                                    width = rec.width,
                                                                    height = rec.height
                                                                )
                                                                Toast.makeText(context, Strings.get(currentLang, "recording_saved"), Toast.LENGTH_SHORT).show()
                                                                ScreenRecorderStateHolder.clearCompletedAndReset()
                                                                onNavigateToProject(asset.projectId)
                                                            } finally {
                                                                isSavingMedia = false
                                                            }
                                                        }
                                                    },
                                                    enabled = !isSavingMedia,
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = MaterialTheme.colorScheme.secondary,
                                                        contentColor = MaterialTheme.colorScheme.onSecondary
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("screen_record_edit_button")
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = Strings.get(currentLang, "screen_rec_edit_video"),
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                            }

                                            // Device Gallery Export + Share + Discard
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    enabled = !isSavingMedia && !isExportingGallery,
                                                    onClick = {
                                                        if (!rec.file.exists() || rec.file.length() <= 0L) {
                                                            Toast.makeText(context, Strings.get(currentLang, "screen_rec_file_missing"), Toast.LENGTH_SHORT).show()
                                                            return@OutlinedButton
                                                        }
                                                        isExportingGallery = true
                                                        scope.launch {
                                                            try {
                                                                projectRepository.registerRecordedVideo(
                                                                    projectId = rec.projectId,
                                                                    videoFile = rec.file,
                                                                    durationMs = rec.durationMs,
                                                                    width = rec.width,
                                                                    height = rec.height
                                                                )
                                                                val result = ScreenRecorderMediaStoreExporter.exportVideoToGallery(
                                                                    context = context,
                                                                    sourceFile = rec.file,
                                                                    displayName = rec.file.name,
                                                                    durationMs = rec.durationMs
                                                                )
                                                                val msg = when (result) {
                                                                    is GalleryExportResult.Success -> Strings.get(currentLang, "screen_rec_export_success")
                                                                    is GalleryExportResult.Failure -> "${Strings.get(currentLang, "screen_rec_export_failed")}: ${result.reason}"
                                                                }
                                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                            } finally {
                                                                isExportingGallery = false
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("screen_record_save_gallery_button")
                                                ) {
                                                    if (isExportingGallery) {
                                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                                    } else {
                                                        Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    }
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = Strings.get(currentLang, "screen_rec_save_to_gallery"),
                                                        fontSize = 11.sp
                                                    )
                                                }

                                                OutlinedButton(
                                                    onClick = {
                                                        val shareUri = FileProvider.getUriForFile(
                                                            context,
                                                            "${context.packageName}.fileprovider",
                                                            rec.file
                                                        )
                                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "video/mp4"
                                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                        }
                                                        context.startActivity(Intent.createChooser(shareIntent, rec.file.name))
                                                    },
                                                    modifier = Modifier
                                                        .height(48.dp)
                                                        .testTag("screen_record_share_button")
                                                ) {
                                                    Icon(Icons.Default.Share, contentDescription = Strings.get(currentLang, "share"))
                                                }

                                                IconButton(
                                                    onClick = {
                                                        if (rec.file.exists()) rec.file.delete()
                                                        ScreenRecorderStateHolder.clearCompletedAndReset()
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("screen_record_discard_button")
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = Strings.get(currentLang, "discard"),
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Section 1: Recording Quality Quick Presets
                        SetupSectionCard(title = Strings.get(currentLang, "screen_rec_quality_label")) {
                            val activePreset = savedSettings.matchingQualityPreset()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ScreenRecordQuality.entries.forEach { q ->
                                    val isSel = activePreset == q
                                    FilterChip(
                                        selected = isSel,
                                        enabled = !isSessionLocked,
                                        onClick = {
                                            updateSettings { current ->
                                                ScreenRecordSettings.fromQualityPreset(
                                                    quality = q,
                                                    audioMode = current.audioMode,
                                                    orientation = current.orientation,
                                                    countdown = current.countdown
                                                )
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = q.id,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    )
                                }
                            }
                        }

                        // Section 2: Resolution
                        val resOptions = remember(capabilities) {
                            ScreenRecorderCapabilityHelper.availableResolutions(capabilities)
                        }
                        SetupSectionCard(title = Strings.get(currentLang, "screen_rec_resolution_label")) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                resOptions.forEach { res ->
                                    FilterChip(
                                        selected = savedSettings.resolution == res,
                                        enabled = !isSessionLocked,
                                        onClick = { updateSettings { it.copy(resolution = res) } },
                                        label = { Text(Strings.get(currentLang, res.labelKey), fontSize = 12.sp) }
                                    )
                                }
                            }
                        }

                        // Section 3: Frame Rate
                        SetupSectionCard(title = Strings.get(currentLang, "screen_rec_fps_label")) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ScreenRecordFps.entries.forEach { fpsOpt ->
                                    val supported = fpsOpt == ScreenRecordFps.AUTO || fpsOpt.fps <= capabilities.maxFrameRate
                                    FilterChip(
                                        selected = savedSettings.fps == fpsOpt,
                                        enabled = !isSessionLocked && supported,
                                        onClick = { updateSettings { it.copy(fps = fpsOpt) } },
                                        label = { Text(Strings.get(currentLang, fpsOpt.labelKey), fontSize = 12.sp) }
                                    )
                                }
                            }
                        }

                        // Section 4: Bitrate
                        SetupSectionCard(title = Strings.get(currentLang, "screen_rec_bitrate_label")) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ScreenRecordBitrate.entries.forEach { brOpt ->
                                    val supported = brOpt == ScreenRecordBitrate.AUTO || brOpt.bitrateBps <= capabilities.maxBitrateBps
                                    FilterChip(
                                        selected = savedSettings.bitrate == brOpt,
                                        enabled = !isSessionLocked && supported,
                                        onClick = { updateSettings { it.copy(bitrate = brOpt) } },
                                        label = { Text(Strings.get(currentLang, brOpt.labelKey), fontSize = 12.sp) }
                                    )
                                }
                            }
                        }

                        // Section 5: Advanced Audio Source, Availability, Gains & Meters (Batch 2)
                        SetupSectionCard(title = Strings.get(currentLang, "screen_rec_audio_label")) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ScreenRecordAudioMode.entries.forEach { mode ->
                                    val avail = remember(mode, hasAudioPerm, capabilities.hasAacEncoder) {
                                        ScreenRecorderCapabilityHelper.evaluateAudioModeAvailability(
                                            mode = mode,
                                            sdkInt = Build.VERSION.SDK_INT,
                                            hasRecordAudioPermission = hasAudioPerm,
                                            hasAacEncoder = capabilities.hasAacEncoder
                                        )
                                    }
                                    val isSel = savedSettings.audioMode == mode
                                    val iconVec = when (mode) {
                                        ScreenRecordAudioMode.VIDEO_ONLY -> Icons.Default.MicOff
                                        ScreenRecordAudioMode.MICROPHONE -> Icons.Default.Mic
                                        ScreenRecordAudioMode.INTERNAL_AUDIO_ONLY -> Icons.Default.VolumeUp
                                        ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE -> Icons.Default.GraphicEq
                                    }
                                    FilterChip(
                                        selected = isSel,
                                        enabled = !isSessionLocked && avail.isReadyToRecord,
                                        onClick = { updateSettings { it.copy(audioMode = mode) } },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = iconVec,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = Strings.get(currentLang, mode.labelKey),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("audio_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }

                            val currentAvail = remember(savedSettings.audioMode, hasAudioPerm, capabilities.hasAacEncoder) {
                                ScreenRecorderCapabilityHelper.evaluateAudioModeAvailability(
                                    mode = savedSettings.audioMode,
                                    sdkInt = Build.VERSION.SDK_INT,
                                    hasRecordAudioPermission = hasAudioPerm,
                                    hasAacEncoder = capabilities.hasAacEncoder
                                )
                            }

                            if (savedSettings.audioMode.usesInternalAudio && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                                Text(
                                    text = "${Strings.get(currentLang, "screen_rec_internal_unsupported")} • ${Strings.get(currentLang, "screen_rec_internal_api29_required")}",
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 11.sp
                                )
                            } else if (savedSettings.audioMode.requiresRecordAudioPermission && !hasAudioPerm) {
                                Text(
                                    text = Strings.get(currentLang, "screen_rec_mic_permission_required"),
                                    color = MaterialTheme.colorScheme.tertiary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else if (!currentAvail.hasAacEncoder) {
                                Text(
                                    text = Strings.get(currentLang, "screen_rec_audio_encoder_unavailable"),
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 11.sp
                                )
                            }

                            // Gain sliders for Internal / Internal + Mic modes (allowed live while recording)
                            if (savedSettings.audioMode.usesInternalAudio && currentAvail.isReadyToRecord) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = Strings.get(currentLang, "screen_rec_internal_gain"),
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${savedSettings.sanitizedInternalGainPercent}%",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Slider(
                                        value = savedSettings.sanitizedInternalGainPercent.toFloat(),
                                        onValueChange = { v ->
                                            val pct = v.toInt().coerceIn(0, 100)
                                            updateSettings { it.copy(internalGainPercent = pct) }
                                            if (recordState == ScreenRecordState.RECORDING || recordState == ScreenRecordState.PAUSED) {
                                                context.startService(
                                                    ScreenRecorderService.createUpdateGainsIntent(
                                                        context = context,
                                                        internalGainPercent = pct,
                                                        micGainPercent = savedSettings.sanitizedMicGainPercent
                                                    )
                                                )
                                            }
                                        },
                                        valueRange = 0f..100f,
                                        modifier = Modifier.testTag("screen_record_internal_gain_slider")
                                    )
                                }

                                if (savedSettings.audioMode == ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = Strings.get(currentLang, "screen_rec_mic_gain"),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${savedSettings.sanitizedMicGainPercent}%",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Slider(
                                            value = savedSettings.sanitizedMicGainPercent.toFloat(),
                                            onValueChange = { v ->
                                                val pct = v.toInt().coerceIn(0, 100)
                                                updateSettings { it.copy(micGainPercent = pct) }
                                                if (recordState == ScreenRecordState.RECORDING || recordState == ScreenRecordState.PAUSED) {
                                                    context.startService(
                                                        ScreenRecorderService.createUpdateGainsIntent(
                                                            context = context,
                                                            internalGainPercent = savedSettings.sanitizedInternalGainPercent,
                                                            micGainPercent = pct
                                                        )
                                                    )
                                                }
                                            },
                                            valueRange = 0f..100f,
                                            modifier = Modifier.testTag("screen_record_mic_gain_slider")
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = Strings.get(currentLang, "screen_rec_audio_limitation_note"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        // Section 6: Orientation
                        SetupSectionCard(title = Strings.get(currentLang, "screen_rec_orientation_label")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ScreenRecordOrientation.entries.forEach { ori ->
                                    FilterChip(
                                        selected = savedSettings.orientation == ori,
                                        enabled = !isSessionLocked,
                                        onClick = { updateSettings { it.copy(orientation = ori) } },
                                        label = { Text(Strings.get(currentLang, ori.labelKey), fontSize = 12.sp) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    )
                                }
                            }
                        }

                        // Section 7: Countdown
                        SetupSectionCard(title = Strings.get(currentLang, "screen_rec_countdown_label")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ScreenRecordCountdown.entries.forEach { cd ->
                                    FilterChip(
                                        selected = savedSettings.countdown == cd,
                                        enabled = !isSessionLocked,
                                        onClick = { updateSettings { it.copy(countdown = cd) } },
                                        label = { Text(Strings.get(currentLang, cd.labelKey), fontSize = 12.sp) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    )
                                }
                            }
                        }

                        // Section 8: Storage Info
                        SetupSectionCard(title = Strings.get(currentLang, "screen_rec_storage_label")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Storage,
                                        contentDescription = null,
                                        tint = if (hasEnoughStorage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = Strings.get(currentLang, "screen_rec_storage_free_value")
                                            .replace("{mb}", availableMb.toString()),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "${resolvedPreview.width}x${resolvedPreview.height}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProjectSheet) {
        ModalBottomSheet(
            onDismissRequest = { showProjectSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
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
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = {
                        showProjectSheet = false
                        showNewProjectDialog = true
                    }) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = Strings.get(currentLang, "create_project"),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (activeProjects.isEmpty()) {
                    Text(
                        text = Strings.get(currentLang, "no_projects_found"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activeProjects) { proj ->
                            val isSel = proj.id == selectedProjectId
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                border = if (isSel) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedProjectId = proj.id
                                        showProjectSheet = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        proj.name,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSel) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showNewProjectDialog) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            title = {
                Text(
                    Strings.get(currentLang, "create_project"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(Strings.get(currentLang, "project_name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = if (newName.isNotBlank()) newName.trim() else Strings.get(currentLang, "default_project_name")
                        scope.launch {
                            val created = projectRepository.createProject(
                                name = finalName,
                                projectType = "video",
                                language = currentLang.code
                            )
                            selectedProjectId = created.id
                            showNewProjectDialog = false
                        }
                    }
                ) {
                    Text(Strings.get(currentLang, "create"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) {
                    Text(Strings.get(currentLang, "cancel"))
                }
            }
        )
    }
}

@Composable
private fun AudioTelemetryMonitorCard(
    currentLang: AppLanguage,
    audioMode: ScreenRecordAudioMode,
    telemetry: AudioTelemetrySnapshot,
    runtimeNotice: String?
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (telemetry.isClipping) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("screen_record_audio_telemetry_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Strings.get(currentLang, "screen_rec_audio_level"),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (telemetry.isClipping) {
                    Text(
                        text = Strings.get(currentLang, "screen_rec_clipping_detected"),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                } else if (telemetry.isCombinedSilent) {
                    Text(
                        text = Strings.get(currentLang, "screen_rec_no_audio_captured"),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "${Strings.get(currentLang, "screen_rec_peak_level")} ${(telemetry.peakLevel * 100f).toInt()}%",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            TelemetryLevelRow(
                label = Strings.get(currentLang, "screen_rec_audio_internal"),
                level = telemetry.internalLevel,
                highlightClip = false
            )
            if (audioMode == ScreenRecordAudioMode.INTERNAL_AUDIO_AND_MICROPHONE) {
                TelemetryLevelRow(
                    label = Strings.get(currentLang, "screen_rec_audio_mic"),
                    level = telemetry.micLevel,
                    highlightClip = false
                )
                TelemetryLevelRow(
                    label = Strings.get(currentLang, "screen_rec_combined_level"),
                    level = telemetry.combinedLevel,
                    highlightClip = telemetry.isClipping
                )
            }
            if (!runtimeNotice.isNullOrBlank()) {
                Text(
                    text = runtimeNotice,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

@Composable
private fun TelemetryLevelRow(
    label: String,
    level: Float,
    highlightClip: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${(level.coerceIn(0f, 1f) * 100f).toInt()}%",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (highlightClip) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        }
        LinearProgressIndicator(
            progress = { level.coerceIn(0f, 1f) },
            color = if (highlightClip) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun SetupSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            content()
        }
    }
}

@Suppress("DEPRECATION")
private fun readDisplayMetrics(context: Context): Triple<Int, Int, Int> {
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    val density = context.resources.displayMetrics.densityDpi.coerceAtLeast(160)
    if (wm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = wm.currentWindowMetrics.bounds
        val w = bounds.width().coerceAtLeast(720)
        val h = bounds.height().coerceAtLeast(1280)
        return Triple(w, h, density)
    }
    val metrics = DisplayMetrics()
    wm?.defaultDisplay?.getRealMetrics(metrics)
    val w = metrics.widthPixels.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels.coerceAtLeast(720)
    val h = metrics.heightPixels.takeIf { it > 0 } ?: context.resources.displayMetrics.heightPixels.coerceAtLeast(1280)
    return Triple(w, h, density)
}
