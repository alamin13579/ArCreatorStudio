package com.alaminitbd.onecreatorsoft.ui.audio

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.alaminitbd.onecreatorsoft.audio.hardware.AudioHardwareRepository
import com.alaminitbd.onecreatorsoft.audio.hardware.AudioRecordInitStatus
import com.alaminitbd.onecreatorsoft.audio.hardware.InputRouteStatus
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneDeviceType
import com.alaminitbd.onecreatorsoft.audio.hardware.MicrophoneTestController
import com.alaminitbd.onecreatorsoft.audio.hardware.SignalHealthStatus
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

private val CyberBg = Color(0xFF090D16)
private val CyberCard = Color(0xFF0F172A)
private val CyberBorder = Color(0xFF1E293B)
private val NeonCyan = Color(0xFF00E5FF)
private val NeonGreen = Color(0xFF00E676)
private val NeonRed = Color(0xFFFF1744)
private val NeonAmber = Color(0xFFFFB300)
private val NeonPurple = Color(0xFFA855F7)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MicrophoneTestScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val hardwareRepository = remember { AudioHardwareRepository.getInstance(context) }
    val deviceManager = hardwareRepository.deviceManager
    val testController = remember { MicrophoneTestController(context, hardwareRepository) }

    val availableDevices by deviceManager.availableInputDevices.collectAsState()
    val selectedDevice by deviceManager.selectedDevice.collectAsState()
    val isExternalMicConnected by deviceManager.isExternalMicConnected.collectAsState()
    val managerRouteStatus by deviceManager.routeStatus.collectAsState()
    val disconnectWarning by deviceManager.disconnectWarning.collectAsState()
    val resolvedFormat by hardwareRepository.resolvedFormat.collectAsState()
    val confirmedDeviceId by hardwareRepository.confirmedDeviceId.collectAsState()

    val telemetry by testController.telemetry.collectAsState()
    val isTesting by testController.isTesting.collectAsState()
    val isRecordingTest by testController.isRecordingTest.collectAsState()
    val testCountdown by testController.testRecordingDurationSeconds.collectAsState()
    val testFile by testController.testFile.collectAsState()
    val isPlayingTest by testController.isPlayingTest.collectAsState()
    val isTestConfirmed by testController.isTestConfirmed.collectAsState()

    var showBoyaGuide by remember { mutableStateOf(false) }
    var hasRecordPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasRecordPermission = granted
        if (!granted) {
            Toast.makeText(
                context,
                Strings.get(currentLang, "mic_permission_required_toast"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(Unit) {
        deviceManager.refreshAvailableDevices()
    }

    DisposableEffect(Unit) {
        onDispose {
            testController.release()
        }
    }

    val effectiveRouteStatus = if (isTesting || telemetry.initStatus != AudioRecordInitStatus.IDLE) {
        telemetry.routeStatus
    } else {
        managerRouteStatus
    }

    val routeBannerColor = when (effectiveRouteStatus) {
        InputRouteStatus.ROUTE_VERIFIED -> NeonGreen
        InputRouteStatus.PREFERRED_APPLIED_UNVERIFIED,
        InputRouteStatus.ROUTE_MISMATCH -> NeonAmber
        InputRouteStatus.INIT_FAILED,
        InputRouteStatus.DISCONNECTED,
        InputRouteStatus.NO_INPUT_DEVICE -> NeonRed
        InputRouteStatus.DEVICE_DETECTED,
        InputRouteStatus.DEVICE_SELECTED,
        InputRouteStatus.INITIALIZING -> NeonCyan
    }

    val isRtl = currentLang == AppLanguage.ARABIC || currentLang == AppLanguage.URDU
    val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Scaffold(
            containerColor = CyberBg,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = Strings.get(currentLang, "mic_test_title"),
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = Strings.get(currentLang, "mic_test_subtitle"),
                                color = NeonCyan,
                                fontSize = 11.sp
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("mic_test_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "dialog_close"), tint = Color.White)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = CyberBg)
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Physical Disconnect Warning Banner (if external mic detached)
                if (!disconnectWarning.isNullOrBlank()) {
                    Surface(
                        color = NeonRed.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, NeonRed),
                        modifier = Modifier.fillMaxWidth().testTag("mic_disconnect_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = NeonRed, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "${Strings.get(currentLang, "mic_disconnect_banner_title")}: $disconnectWarning",
                                        color = NeonRed,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = Strings.get(currentLang, "mic_disconnect_banner_desc"),
                                        color = Color(0xFFFCA5A5),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            TextButton(onClick = { deviceManager.dismissDisconnectWarning() }) {
                                Text(Strings.get(currentLang, "mic_disconnect_dismiss"), color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                }

                // Section 1: Hardware Device Selector Card
                Surface(
                    color = CyberCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CyberBorder),
                    modifier = Modifier.fillMaxWidth().testTag("mic_selector_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Mic, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Strings.get(currentLang, "mic_selector_label"),
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                color = when {
                                    availableDevices.isEmpty() -> NeonRed.copy(alpha = 0.2f)
                                    isExternalMicConnected -> NeonGreen.copy(alpha = 0.2f)
                                    else -> CyberBorder
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = when {
                                        availableDevices.isEmpty() -> Strings.get(currentLang, "mic_no_input_badge")
                                        isExternalMicConnected -> Strings.get(currentLang, "mic_external_detected")
                                        else -> Strings.get(currentLang, "mic_builtin_input_badge")
                                    },
                                    color = when {
                                        availableDevices.isEmpty() -> NeonRed
                                        isExternalMicConnected -> NeonGreen
                                        else -> Color(0xFF94A3B8)
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Device Chips Row
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableDevices.forEach { dev ->
                                val isSelected = selectedDevice?.id == dev.id
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        deviceManager.selectDevice(dev)
                                        if (isTesting) {
                                            testController.stopSoundcheck()
                                            testController.startSoundcheck(dev)
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = dev.name,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    leadingIcon = {
                                        val icon = when (dev.type) {
                                            MicrophoneDeviceType.BUILTIN_MIC -> Icons.Default.PhoneAndroid
                                            MicrophoneDeviceType.WIRED_HEADSET_35MM -> Icons.Default.Headphones
                                            MicrophoneDeviceType.USB_MICROPHONE -> Icons.Default.Usb
                                            MicrophoneDeviceType.USB_AUDIO_INTERFACE -> Icons.Default.Album
                                            MicrophoneDeviceType.BLUETOOTH_WIRELESS -> Icons.Default.BluetoothAudio
                                            else -> Icons.Default.Mic
                                        }
                                        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NeonCyan,
                                        selectedLabelColor = Color.Black,
                                        selectedLeadingIconColor = Color.Black,
                                        containerColor = Color(0xFF1E293B),
                                        labelColor = Color.White,
                                        iconColor = NeonCyan
                                    )
                                )
                            }
                        }

                        // Active Route Verification & Init Status Banner (Strict honest state)
                        Surface(
                            color = Color(0xFF0B192C),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, routeBannerColor.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth().testTag("mic_route_status_banner")
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selectedDevice?.name ?: Strings.get(currentLang, "route_status_no_device"),
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        val routeDetail = buildString {
                                            append(Strings.get(currentLang, effectiveRouteStatus.labelKey))
                                            if (!telemetry.routedDeviceName.isNullOrBlank() && effectiveRouteStatus == InputRouteStatus.ROUTE_MISMATCH) {
                                                append(" → ${telemetry.routedDeviceName}")
                                            }
                                        }
                                        Text(
                                            text = routeDetail,
                                            color = routeBannerColor,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(routeBannerColor)
                                    )
                                }

                                HorizontalDivider(color = CyberBorder)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${Strings.get(currentLang, "init_status_label")}: ${Strings.get(currentLang, telemetry.initStatus.labelKey)}",
                                        color = when (telemetry.initStatus) {
                                            AudioRecordInitStatus.INITIALIZED -> NeonGreen
                                            AudioRecordInitStatus.FAILED -> NeonRed
                                            AudioRecordInitStatus.IDLE -> Color(0xFF94A3B8)
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    if (isTestConfirmed || (selectedDevice != null && confirmedDeviceId == selectedDevice?.id)) {
                                        Surface(
                                            color = NeonGreen.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.5f))
                                        ) {
                                            Text(
                                                text = Strings.get(currentLang, "soundcheck_confirmed_badge"),
                                                color = NeonGreen,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Section 2: Live Signal Telemetry (Genuine PCM Meters)
                Surface(
                    color = CyberCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CyberBorder),
                    modifier = Modifier.fillMaxWidth().testTag("live_telemetry_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = Strings.get(currentLang, "live_meters_label"),
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val signalBadgeColor = when (telemetry.signalStatus) {
                                SignalHealthStatus.VALID_SIGNAL -> NeonGreen
                                SignalHealthStatus.NO_SIGNAL_SILENCE -> NeonAmber
                                SignalHealthStatus.CLIPPING,
                                SignalHealthStatus.DISCONNECTED -> NeonRed
                                SignalHealthStatus.IDLE -> Color(0xFF64748B)
                            }
                            Surface(
                                color = signalBadgeColor.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, signalBadgeColor)
                            ) {
                                Text(
                                    text = if (isTesting && telemetry.signalStatus == SignalHealthStatus.IDLE) {
                                        Strings.get(currentLang, "soundcheck_live_badge")
                                    } else {
                                        Strings.get(currentLang, telemetry.signalStatus.labelKey)
                                    },
                                    color = signalBadgeColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // RMS Loudness Meter
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(Strings.get(currentLang, "rms_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                                Text(
                                    text = String.format("%.1f dBFS", telemetry.rmsDb),
                                    color = if (telemetry.rmsDb > -12f) NeonAmber else NeonCyan,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            val rmsProgress = ((telemetry.rmsDb + 60f) / 60f).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFF090D16))
                                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(7.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction = rmsProgress)
                                        .fillMaxHeight()
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(NeonGreen, NeonCyan, NeonAmber, NeonRed)
                                            )
                                        )
                                )
                            }
                        }

                        // Peak Level Meter
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(Strings.get(currentLang, "peak_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                                Text(
                                    text = String.format("%.1f dBFS", telemetry.peakDb),
                                    color = if (telemetry.peakDb > -3f) NeonRed else Color.White,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            val peakProgress = ((telemetry.peakDb + 60f) / 60f).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xFF090D16))
                                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(5.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction = peakProgress)
                                        .fillMaxHeight()
                                        .background(if (telemetry.isClipping) NeonRed else NeonCyan)
                                )
                            }
                        }

                        // Dynamic Warning Badges
                        if (telemetry.isClipping) {
                            Surface(
                                color = NeonRed.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, NeonRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = NeonRed, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = Strings.get(currentLang, "clipping_alert"),
                                        color = NeonRed,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (isTesting && telemetry.isSilent) {
                            Surface(
                                color = NeonAmber.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, NeonAmber),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.VolumeOff, contentDescription = null, tint = NeonAmber, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = Strings.get(currentLang, "silence_warning"),
                                            color = NeonAmber,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = Strings.get(currentLang, "silence_check_cable_hint"),
                                        color = Color(0xFFFDE68A),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        // Live Soundcheck Start/Stop Button
                        Button(
                            onClick = {
                                if (!hasRecordPermission) {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    return@Button
                                }
                                if (isTesting) {
                                    testController.stopSoundcheck()
                                } else {
                                    testController.startSoundcheck(selectedDevice)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isTesting) NeonRed else NeonCyan
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("soundcheck_toggle_button")
                        ) {
                            Icon(
                                if (isTesting) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                tint = Color.Black
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isTesting) Strings.get(currentLang, "soundcheck_stop") else Strings.get(currentLang, "soundcheck_start"),
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                // Section 3: Pre-Session 5-Second Soundcheck Recording Test
                Surface(
                    color = CyberCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CyberBorder),
                    modifier = Modifier.fillMaxWidth().testTag("soundcheck_recorder_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = Strings.get(currentLang, "soundcheck_take_title"),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = Strings.get(currentLang, "soundcheck_take_desc"),
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )

                        if (isRecordingTest) {
                            Surface(
                                color = NeonRed.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, NeonRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        CircularProgressIndicator(color = NeonRed, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(Strings.get(currentLang, "soundcheck_recording"), color = Color.White, fontSize = 13.sp)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "${testCountdown}s",
                                            color = NeonRed,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        OutlinedButton(
                                            onClick = { testController.cancelTestRecording() },
                                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFCA5A5)),
                                            modifier = Modifier.height(36.dp).testTag("soundcheck_cancel_recording_btn")
                                        ) {
                                            Text(Strings.get(currentLang, "soundcheck_cancel_test"), fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        } else if (testFile != null && testFile!!.exists()) {
                            Surface(
                                color = Color(0xFF064E3B),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, NeonGreen),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(Strings.get(currentLang, "soundcheck_ready"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Text("${testFile!!.length() / 1024} KB WAV", color = Color(0xFFA7F3D0), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    }

                                    // Playback + Confirm / Cancel Actions
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                if (isPlayingTest) testController.stopTestPlayback() else testController.playTestRecording()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.weight(1f).height(44.dp).testTag("soundcheck_play_btn")
                                        ) {
                                            Icon(if (isPlayingTest) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (isPlayingTest) Strings.get(currentLang, "soundcheck_stop_test") else Strings.get(currentLang, "soundcheck_play_test"),
                                                color = Color.Black,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            )
                                        }

                                        Button(
                                            onClick = { testController.confirmTestRecording() },
                                            colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.weight(1f).height(44.dp).testTag("soundcheck_confirm_btn")
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = Strings.get(currentLang, "soundcheck_confirm_test"),
                                                color = Color.Black,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = { testController.cancelTestRecording() },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFCA5A5)),
                                            border = BorderStroke(1.dp, Color(0xFFEF4444)),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.height(44.dp).testTag("soundcheck_cancel_btn")
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(Strings.get(currentLang, "soundcheck_cancel_test"), fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (!hasRecordPermission) {
                                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        return@Button
                                    }
                                    testController.startPreSessionTestRecording(selectedDevice, durationSeconds = 5) { file ->
                                        if (file != null) {
                                            Toast.makeText(
                                                context,
                                                Strings.get(currentLang, "soundcheck_take_ready_toast"),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonPurple),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("soundcheck_record_test_btn")
                            ) {
                                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(Strings.get(currentLang, "soundcheck_test_record"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }

                // Section 4: Active Audio Pipeline Specifications (Genuine resolved values)
                val activeSampleRate = if (isTesting || telemetry.initStatus == AudioRecordInitStatus.INITIALIZED) {
                    telemetry.sampleRate
                } else {
                    resolvedFormat.sampleRate
                }
                val activeChannels = if (isTesting || telemetry.initStatus == AudioRecordInitStatus.INITIALIZED) {
                    telemetry.channelCount
                } else {
                    resolvedFormat.channelCount
                }

                Surface(
                    color = CyberCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CyberBorder),
                    modifier = Modifier.fillMaxWidth().testTag("hardware_specs_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = Strings.get(currentLang, "hardware_specs_label"),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(Strings.get(currentLang, "sample_rate_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                            Text(
                                text = "$activeSampleRate ${Strings.get(currentLang, "pipeline_sample_rate_studio")}",
                                color = NeonCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(Strings.get(currentLang, "channels_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                            Text(
                                text = if (activeChannels == 2) {
                                    Strings.get(currentLang, "pipeline_stereo_16bit")
                                } else {
                                    Strings.get(currentLang, "pipeline_mono_16bit")
                                },
                                color = Color.White,
                                fontSize = 12.sp
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(Strings.get(currentLang, "encoding_label"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                            Text(Strings.get(currentLang, "pipeline_pcm_encoding"), color = NeonGreen, fontSize = 12.sp)
                        }
                    }
                }

                // Section 5: BOYA BY-M1 Compatibility Guide Card
                Surface(
                    color = CyberCard,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, if (showBoyaGuide) NeonCyan else CyberBorder),
                    modifier = Modifier.fillMaxWidth().clickable { showBoyaGuide = !showBoyaGuide }
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Headphones, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = Strings.get(currentLang, "boya_guide_title"),
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Icon(
                                if (showBoyaGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = NeonCyan
                            )
                        }

                        AnimatedVisibility(visible = showBoyaGuide) {
                            Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(Strings.get(currentLang, "boya_step1"), color = Color(0xFFE2E8F0), fontSize = 12.sp)
                                Text(Strings.get(currentLang, "boya_step2"), color = Color(0xFFE2E8F0), fontSize = 12.sp)
                                Text(Strings.get(currentLang, "boya_step3"), color = NeonAmber, fontSize = 12.sp)
                                Text(Strings.get(currentLang, "boya_step4"), color = Color(0xFFE2E8F0), fontSize = 12.sp)
                                Text(Strings.get(currentLang, "boya_step5"), color = Color(0xFFE2E8F0), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
