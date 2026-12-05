package com.alaminitbd.onecreatorsoft.ui.audio

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.AudioWaveformExtractor
import com.alaminitbd.onecreatorsoft.audio.model.AudioPresetType
import com.alaminitbd.onecreatorsoft.audio.model.AudioRecordingPreset
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.data.MediaType
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectRepository
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

// Cyber Studio Dark Neon Palette
private val CyberBackground = Color(0xFF090D16)
private val CyberCardBg = Color(0xFF0F172A)
private val CyberCardBorder = Color(0xFF1E293B)
private val NeonGreen = Color(0xFF00E676)
private val NeonCyan = Color(0xFF00E5FF)
private val NeonRed = Color(0xFFFF1744)
private val NeonPurple = Color(0xFFA855F7)
private val NeonAmber = Color(0xFFFFB300)
private val NeonPink = Color(0xFFF43F5E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioStudioDashboardScreen(
    currentLang: AppLanguage,
    onOpenStudio: (projectId: String, presetId: String?) -> Unit,
    onOpenLyricsLibrary: () -> Unit,
    onOpenAiScript: () -> Unit,
    onOpenMicTest: () -> Unit = {},
    onOpenMasterExport: (projectId: String) -> Unit = {},
    onOpenExportHistory: () -> Unit = {},
    onOpenRecycleBin: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }
    val projectRepo = remember { ProjectRepository(context, database.projectDao(), database.scriptDao()) }
    val hardwareRepository = remember { com.alaminitbd.onecreatorsoft.audio.hardware.AudioHardwareRepository.getInstance(context) }
    val deviceManager = hardwareRepository.deviceManager

    // Projects Flow from Room
    val recentProjects by database.projectDao().getRecentProjects(10).collectAsState(initial = emptyList())

    // Live hardware states from shared AudioHardwareRepository
    val availableInputDevices by deviceManager.availableInputDevices.collectAsState()
    val selectedInputDevice by deviceManager.selectedDevice.collectAsState()
    val isExternalMicConnected by deviceManager.isExternalMicConnected.collectAsState()
    val resolvedFormat by hardwareRepository.resolvedFormat.collectAsState()

    // Telemetry state
    var availableStorageGb by remember { mutableStateOf(0f) }
    var batteryPercentage by remember { mutableStateOf<Int?>(null) }
    var studioClockTime by remember { mutableStateOf("") }

    // Dialog states
    var showSettingsDialog by remember { mutableStateOf(false) }
    var isCreatingSession by remember { mutableStateOf(false) }

    // Live studio clock & hardware polling (lightweight local poll)
    LaunchedEffect(Unit) {
        deviceManager.refreshAvailableDevices()
        val availBytes = ProjectStorageManager.getAvailableStorageBytes(context)
        availableStorageGb = availBytes / (1024f * 1024f * 1024f)

        // Read battery state once safely
        try {
            val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level >= 0 && scale > 0) {
                batteryPercentage = (level * 100) / scale
            }
        } catch (ignored: Exception) {}

        // Clock ticker (every second)
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        while (true) {
            studioClockTime = timeFormat.format(Date())
            delay(1000L)
        }
    }

    fun launchWithPreset(preset: AudioRecordingPreset) {
        if (isCreatingSession) return
        isCreatingSession = true
        coroutineScope.launch {
            val defaultName = "${Strings.get(currentLang, preset.titleKey)} Session"
            val newProject = withContext(Dispatchers.IO) {
                projectRepo.createProject(defaultName, "Audio Studio Session with ${preset.badgeLabel}")
            }
            isCreatingSession = false
            onOpenStudio(newProject.id, preset.type.id)
        }
    }

    fun launchQuickRecording() {
        if (isCreatingSession) return
        isCreatingSession = true
        coroutineScope.launch {
            val defaultName = "New Audio Track"
            val newProject = withContext(Dispatchers.IO) {
                projectRepo.createProject(defaultName, "Audio Studio Session")
            }
            isCreatingSession = false
            onOpenStudio(newProject.id, null)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("audio_studio_dashboard_scaffold"),
        containerColor = CyberBackground,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppLogo(
                            size = 26.dp,
                            contentDescription = Strings.get(currentLang, "app_name")
                        )
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = Strings.get(currentLang, "audio_studio_dashboard_title"),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = NeonCyan.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(4.dp),
                                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "PRO DAW",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black,
                                        color = NeonCyan,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = Strings.get(currentLang, "audio_studio_dashboard_subtitle"),
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("btn_dashboard_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    if (studioClockTime.isNotBlank()) {
                        Surface(
                            color = Color(0xFF0F172A),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, Color(0xFF334155)),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(NeonGreen, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = studioClockTime,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { showSettingsDialog = true },
                        modifier = Modifier.testTag("btn_studio_settings")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = CyberBackground
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 1. STUDIO TELEMETRY & HARDWARE STATUS (Section 6)
            item {
                StudioTelemetryBar(
                    currentLang = currentLang,
                    storageGb = availableStorageGb,
                    batteryPct = batteryPercentage,
                    hasInputDevice = availableInputDevices.isNotEmpty(),
                    isExternalMicConnected = isExternalMicConnected,
                    activeMicName = selectedInputDevice?.name,
                    sampleRateHz = resolvedFormat.sampleRate,
                    onOpenMicTest = onOpenMicTest
                )
            }

            // 1.5 SOUNDCHECK & MICROPHONE HARDWARE BANNER
            item {
                Surface(
                    color = CyberCardBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenMicTest() }
                        .testTag("dashboard_mic_soundcheck_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(NeonCyan.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Mic, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = Strings.get(currentLang, "mic_test_title"),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = Strings.get(currentLang, "mic_test_subtitle"),
                                    color = Color(0xFF94A3B8),
                                    fontSize = 10.sp
                                )
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = NeonCyan)
                    }
                }
            }

            // 2. QUICK ACTIONS (Section 3D)
            item {
                QuickActionsSection(
                    currentLang = currentLang,
                    onNewRecording = { launchQuickRecording() },
                    onOpenEditor = {
                        val firstProject = recentProjects.firstOrNull()
                        if (firstProject != null) {
                            onOpenStudio(firstProject.id, null)
                        } else {
                            launchQuickRecording()
                        }
                    },
                    onOpenLyrics = onOpenLyricsLibrary,
                    onOpenAiScript = onOpenAiScript,
                    onOpenMasterExport = {
                        val firstProject = recentProjects.firstOrNull()
                        if (firstProject != null) {
                            onOpenMasterExport(firstProject.id)
                        } else {
                            coroutineScope.launch {
                                val created = withContext(Dispatchers.IO) {
                                    projectRepo.createProject("Mastering Session", "Audio Mastering & Export")
                                }
                                onOpenMasterExport(created.id)
                            }
                        }
                    },
                    onOpenExportHistory = onOpenExportHistory,
                    onOpenRecycleBin = onOpenRecycleBin
                )
            }

            // 3. RECORDING PRESET SELECTOR (Section 3B & Section 4)
            item {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(3.dp, 16.dp)
                                .background(NeonGreen, RoundedCornerShape(2.dp))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Strings.get(currentLang, "recording_presets_title"),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Text(
                        text = Strings.get(currentLang, "recording_presets_subtitle"),
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    val presets = remember { AudioRecordingPreset.getAllPresets() }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(presets) { preset ->
                            RecordingPresetCard(
                                currentLang = currentLang,
                                preset = preset,
                                onLaunch = { launchWithPreset(preset) }
                            )
                        }
                    }
                }
            }

            // 4. RECENT STUDIO PROJECTS (Section 3C)
            item {
                RecentProjectsSection(
                    currentLang = currentLang,
                    database = database,
                    projects = recentProjects,
                    onOpenProject = { pId -> onOpenStudio(pId, null) },
                    onStartFirstProject = { launchQuickRecording() }
                )
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Studio Settings Dialog
    if (showSettingsDialog) {
        StudioSettingsDialog(
            currentLang = currentLang,
            sampleRateHz = resolvedFormat.sampleRate,
            channelCount = resolvedFormat.channelCount,
            activeDeviceName = selectedInputDevice?.name ?: Strings.get(currentLang, "mic_builtin_available"),
            onDismiss = { showSettingsDialog = false }
        )
    }
}

// -------------------------------------------------------------
// COMPONENT: STUDIO TELEMETRY & DEVICE STATUS (Section 6)
// -------------------------------------------------------------
@Composable
private fun StudioTelemetryBar(
    currentLang: AppLanguage,
    storageGb: Float,
    batteryPct: Int?,
    hasInputDevice: Boolean,
    isExternalMicConnected: Boolean,
    activeMicName: String?,
    sampleRateHz: Int,
    onOpenMicTest: () -> Unit = {}
) {
    val rateLabel = if (sampleRateHz == 48000) "48kHz • 16-bit" else if (sampleRateHz == 44100) "44.1kHz • 16-bit" else "${sampleRateHz / 1000f}kHz • 16-bit"

    Surface(
        color = CyberCardBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CyberCardBorder),
        modifier = Modifier.fillMaxWidth().testTag("studio_telemetry_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Status Indicator
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(NeonGreen, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = Strings.get(currentLang, "status_ready"),
                        color = NeonGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(rateLabel, color = Color(0xFF64748B), fontSize = 9.sp)
                }
            }

            // Storage Indicator
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.SdCard,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = "%.1f GB".format(storageGb),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(Strings.get(currentLang, "storage_available"), color = Color(0xFF64748B), fontSize = 9.sp)
                }
            }

            // Battery Indicator
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (batteryPct != null && batteryPct < 20) Icons.Default.BatteryAlert else Icons.Default.BatteryFull,
                    contentDescription = null,
                    tint = if (batteryPct != null && batteryPct < 20) NeonRed else Color(0xFF94A3B8),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = if (batteryPct != null) "$batteryPct%" else "Ready",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(Strings.get(currentLang, "battery_level"), color = Color(0xFF64748B), fontSize = 9.sp)
                }
            }

            // Mic Status (Genuine AudioManager input enumeration)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clickable { onOpenMicTest() }
                    .testTag("telemetry_mic_status")
            ) {
                Icon(
                    imageVector = if (hasInputDevice) Icons.Default.Mic else Icons.Default.MicOff,
                    contentDescription = null,
                    tint = when {
                        !hasInputDevice -> NeonRed
                        isExternalMicConnected -> NeonCyan
                        else -> NeonGreen
                    },
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text(
                        text = when {
                            !hasInputDevice -> Strings.get(currentLang, "mic_unavailable")
                            isExternalMicConnected -> Strings.get(currentLang, "mic_external_detected")
                            else -> Strings.get(currentLang, "mic_builtin_available")
                        },
                        color = when {
                            !hasInputDevice -> NeonRed
                            isExternalMicConnected -> NeonCyan
                            else -> NeonGreen
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isExternalMicConnected && !activeMicName.isNullOrBlank()) {
                            activeMicName
                        } else {
                            Strings.get(currentLang, "mic_ext_unavailable")
                        },
                        color = Color(0xFF64748B),
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// COMPONENT: QUICK ACTIONS (Section 3D)
// -------------------------------------------------------------
@Composable
private fun QuickActionsSection(
    currentLang: AppLanguage,
    onNewRecording: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenAiScript: () -> Unit,
    onOpenMasterExport: () -> Unit,
    onOpenExportHistory: () -> Unit,
    onOpenRecycleBin: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = Strings.get(currentLang, "quick_actions"),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionButton(
                modifier = Modifier.weight(1f).testTag("quick_action_new_recording"),
                title = Strings.get(currentLang, "action_new_recording"),
                icon = Icons.Default.FiberManualRecord,
                accentColor = NeonRed,
                onClick = onNewRecording
            )
            QuickActionButton(
                modifier = Modifier.weight(1f).testTag("quick_action_audio_editor"),
                title = Strings.get(currentLang, "action_audio_editor"),
                icon = Icons.Default.GraphicEq,
                accentColor = NeonCyan,
                onClick = onOpenEditor
            )
            QuickActionButton(
                modifier = Modifier.weight(1f).testTag("quick_action_lyrics_library"),
                title = Strings.get(currentLang, "action_lyrics_library"),
                icon = Icons.Default.LibraryMusic,
                accentColor = NeonPurple,
                onClick = onOpenLyrics
            )
            QuickActionButton(
                modifier = Modifier.weight(1f).testTag("quick_action_ai_script"),
                title = Strings.get(currentLang, "action_ai_script"),
                icon = Icons.Default.AutoAwesome,
                accentColor = NeonGreen,
                onClick = onOpenAiScript
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionButton(
                modifier = Modifier.weight(1f).testTag("quick_action_master_export"),
                title = Strings.get(currentLang, "action_master_export"),
                icon = Icons.Default.Equalizer,
                accentColor = NeonGreen,
                onClick = onOpenMasterExport
            )
            QuickActionButton(
                modifier = Modifier.weight(1f).testTag("quick_action_export_history"),
                title = Strings.get(currentLang, "action_export_history"),
                icon = Icons.Default.History,
                accentColor = NeonCyan,
                onClick = onOpenExportHistory
            )
            QuickActionButton(
                modifier = Modifier.weight(1f).testTag("quick_action_recycle_bin"),
                title = Strings.get(currentLang, "action_recycle_bin"),
                icon = Icons.Default.DeleteSweep,
                accentColor = NeonAmber,
                onClick = onOpenRecycleBin
            )
        }
    }
}

@Composable
private fun QuickActionButton(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        color = CyberCardBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CyberCardBorder),
        modifier = modifier.clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(accentColor.copy(alpha = 0.15f), CircleShape)
                    .border(1.dp, accentColor.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// -------------------------------------------------------------
// COMPONENT: RECORDING PRESET CARD (Section 3B & Section 4)
// -------------------------------------------------------------
@Composable
private fun RecordingPresetCard(
    currentLang: AppLanguage,
    preset: AudioRecordingPreset,
    onLaunch: () -> Unit
) {
    val (accentColor, icon) = when (preset.type) {
        AudioPresetType.GOJOL -> Pair(NeonGreen, Icons.Default.RecordVoiceOver)
        AudioPresetType.MUSIC_KARAOKE -> Pair(NeonCyan, Icons.Default.MusicNote)
        AudioPresetType.PODCAST -> Pair(NeonAmber, Icons.Default.Podcasts)
        AudioPresetType.AUDIO_STORY -> Pair(NeonPurple, Icons.Default.AutoStories)
        AudioPresetType.POETRY_RECITATION -> Pair(NeonPink, Icons.Default.SpatialAudio)
    }

    Surface(
        color = CyberCardBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .width(220.dp)
            .clickable { onLaunch() }
            .testTag("preset_card_${preset.type.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            // Header Row: Badge & Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = accentColor.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = preset.badgeLabel,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(accentColor.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Preset Title
            Text(
                text = Strings.get(currentLang, preset.titleKey),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Preset Description
            Text(
                text = Strings.get(currentLang, preset.descriptionKey),
                fontSize = 11.sp,
                color = Color(0xFF94A3B8),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Technical Specs Tags
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (preset.reverbPreset != "none") {
                    SpecChip(label = "Reverb: ${preset.reverbPreset.replace("_", " ").uppercase()}", color = accentColor)
                }
                if (preset.compressorEnabled) {
                    SpecChip(label = "Compressor: 4:1", color = NeonAmber)
                }
                if (preset.hasBackingTrack) {
                    SpecChip(label = "Backing Track", color = NeonCyan)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Launch Button
            Button(
                onClick = onLaunch,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("btn_launch_preset_${preset.type.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = Strings.get(currentLang, "btn_launch_preset"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Black
                )
            }
        }
    }
}

@Composable
private fun SpecChip(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.1f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}

// -------------------------------------------------------------
// COMPONENT: RECENT PROJECTS SECTION (Section 3C)
// -------------------------------------------------------------
@Composable
private fun RecentProjectsSection(
    currentLang: AppLanguage,
    database: AppDatabase,
    projects: List<ProjectEntity>,
    onOpenProject: (projectId: String) -> Unit,
    onStartFirstProject: () -> Unit
) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(3.dp, 16.dp)
                    .background(NeonCyan, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = Strings.get(currentLang, "recent_studio_projects"),
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        if (projects.isEmpty()) {
            // Empty State
            Surface(
                color = CyberCardBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CyberCardBorder),
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .background(NeonCyan.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = Strings.get(currentLang, "recent_projects_empty"),
                        fontSize = 13.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.padding(horizontal = 16.dp),
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onStartFirstProject,
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = Strings.get(currentLang, "action_new_recording"),
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                projects.take(5).forEach { project ->
                    RecentProjectItemCard(
                        currentLang = currentLang,
                        database = database,
                        project = project,
                        onOpen = { onOpenProject(project.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentProjectItemCard(
    currentLang: AppLanguage,
    database: AppDatabase,
    project: ProjectEntity,
    onOpen: () -> Unit
) {
    val audioAssets by database.projectDao().getMediaAssetsByType(project.id, MediaType.AUDIO).collectAsState(initial = emptyList())
    val sampleWaveform = remember(project.id) {
        AudioWaveformExtractor.generateDefaultWaveform(40)
    }

    Surface(
        color = CyberCardBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CyberCardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .testTag("recent_project_${project.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon / Waveform mini canvas
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(Color(0xFF0A0F1D), RoundedCornerShape(8.dp))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                    val barWidth = size.width / sampleWaveform.size
                    sampleWaveform.forEachIndexed { i, amp ->
                        val h = size.height * amp
                        val y = (size.height - h) / 2
                        drawRect(
                            color = NeonCyan.copy(alpha = 0.7f),
                            topLeft = Offset(i * barWidth, y),
                            size = Size(barWidth * 0.7f, h)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Project info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = project.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (audioAssets.isNotEmpty()) "${audioAssets.size} Tracks" else "No Tracks",
                        fontSize = 11.sp,
                        color = if (audioAssets.isNotEmpty()) NeonGreen else Color(0xFF64748B)
                    )
                    Text(" • ", fontSize = 11.sp, color = Color(0xFF475569))
                    Text(
                        text = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(project.updatedAt)),
                        fontSize = 10.sp,
                        color = Color(0xFF64748B)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Action button
            IconButton(
                onClick = onOpen,
                modifier = Modifier.testTag("btn_open_project_${project.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Launch,
                    contentDescription = Strings.get(currentLang, "open_studio"),
                    tint = NeonCyan
                )
            }
        }
    }
}

// -------------------------------------------------------------
// COMPONENT: STUDIO SETTINGS DIALOG
// -------------------------------------------------------------
@Composable
private fun StudioSettingsDialog(
    currentLang: AppLanguage,
    sampleRateHz: Int,
    channelCount: Int,
    activeDeviceName: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Strings.get(currentLang, "studio_settings"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingRow(title = Strings.get(currentLang, "mic_selector_label"), value = activeDeviceName)
                SettingRow(title = Strings.get(currentLang, "sample_rate_label"), value = "$sampleRateHz ${Strings.get(currentLang, "pipeline_sample_rate_studio")}")
                SettingRow(title = Strings.get(currentLang, "encoding_label"), value = Strings.get(currentLang, "pipeline_pcm_encoding"))
                SettingRow(
                    title = Strings.get(currentLang, "channels_label"),
                    value = if (channelCount == 2) Strings.get(currentLang, "pipeline_stereo_16bit") else Strings.get(currentLang, "pipeline_mono_16bit")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                modifier = Modifier.testTag("btn_close_settings_dialog")
            ) {
                Text(
                    text = Strings.get(currentLang, "dialog_close"),
                    color = Color.Black,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        containerColor = Color(0xFF0F172A),
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
private fun SettingRow(title: String, value: String) {
    Column {
        Text(text = title, fontSize = 11.sp, color = Color(0xFF94A3B8))
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    }
}
