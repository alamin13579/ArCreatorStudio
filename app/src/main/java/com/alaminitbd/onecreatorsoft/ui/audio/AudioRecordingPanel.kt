package com.alaminitbd.onecreatorsoft.ui.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.hardware.InputRouteStatus
import com.alaminitbd.onecreatorsoft.audio.model.RecordingState
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

@Composable
fun AudioRecordingPanel(
    recordingState: RecordingState,
    recordingDurationMs: Long,
    peakAmplitude: Float,
    liveWaveform: List<Float>,
    onStartRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    modifier: Modifier = Modifier,
    currentLang: AppLanguage = AppLanguage.ENGLISH,
    activeDeviceName: String = "Built-in Phone Microphone",
    routeStatus: InputRouteStatus = InputRouteStatus.DEVICE_DETECTED,
    sampleRate: Int = 48000,
    channelCount: Int = 1,
    rmsDb: Float = -96f,
    isClipping: Boolean = false,
    isSilent: Boolean = false,
    disconnectWarning: String? = null,
    onDismissDisconnectWarning: () -> Unit = {},
    onOpenMicTest: () -> Unit = {}
) {
    val isRecordingOrPaused = recordingState == RecordingState.RECORDING || recordingState == RecordingState.PAUSED
    val minutes = (recordingDurationMs / 1000) / 60
    val seconds = (recordingDurationMs / 1000) % 60
    val millis = (recordingDurationMs % 1000) / 100
    val sampleRateKhz = if (sampleRate == 48000) "48 kHz" else if (sampleRate == 44100) "44.1 kHz" else "${sampleRate / 1000f} kHz"
    val chLabel = if (channelCount == 2) "Stereo" else "Mono"

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF131D31))
            .border(1.dp, if (isRecordingOrPaused) Color(0xFFFF5252) else Color(0xFF23304B), RoundedCornerShape(16.dp))
            .padding(16.dp)
            .testTag("audio_recording_panel")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!disconnectWarning.isNullOrBlank()) {
                Surface(
                    color = Color(0xFFFF1744).copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFFFF1744)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${Strings.get(currentLang, "mic_disconnect_banner_title")}: $disconnectWarning",
                                color = Color(0xFFFCA5A5),
                                fontSize = 11.sp
                            )
                        }
                        TextButton(onClick = onDismissDisconnectWarning) {
                            Text(Strings.get(currentLang, "mic_disconnect_dismiss"), color = Color.White, fontSize = 10.sp)
                        }
                    }
                }
            }

            // Header: Status and Timer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                when (recordingState) {
                                    RecordingState.RECORDING -> Color(0xFFFF1744)
                                    RecordingState.PAUSED -> Color(0xFFEAB308)
                                    else -> Color(0xFF00E676)
                                }
                            )
                    )
                    Text(
                        text = when (recordingState) {
                            RecordingState.RECORDING -> "LIVE RECORDING • $sampleRateKhz"
                            RecordingState.PAUSED -> "RECORDING PAUSED"
                            RecordingState.FINALIZING -> "FINALIZING WAV..."
                            else -> "MIC READY • $sampleRateKhz • $chLabel • 16-bit"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (recordingState) {
                            RecordingState.RECORDING -> Color(0xFFFF5252)
                            RecordingState.PAUSED -> Color(0xFFEAB308)
                            else -> Color(0xFF94A3B8)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = String.format("%02d:%02d.%d", minutes, seconds, millis),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            // Active Input Device & Route Pill (Tappable to open Microphone Hardware & Soundcheck)
            Surface(
                color = Color(0xFF0C1322),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenMicTest() }
                    .testTag("recording_panel_mic_selector")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Default.SettingsInputComponent,
                            contentDescription = null,
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = activeDeviceName,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = Strings.get(currentLang, routeStatus.labelKey),
                                color = when (routeStatus) {
                                    InputRouteStatus.ROUTE_VERIFIED -> Color(0xFF00E676)
                                    InputRouteStatus.PREFERRED_APPLIED_UNVERIFIED,
                                    InputRouteStatus.ROUTE_MISMATCH -> Color(0xFFFFB300)
                                    InputRouteStatus.DISCONNECTED,
                                    InputRouteStatus.INIT_FAILED,
                                    InputRouteStatus.NO_INPUT_DEVICE -> Color(0xFFFF5252)
                                    else -> Color(0xFF00E5FF)
                                },
                                fontSize = 9.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (isClipping) {
                        Text("CLIP!", color = Color(0xFFFF1744), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    } else if (isRecordingOrPaused && isSilent) {
                        Text("SILENT", color = Color(0xFFFFB300), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Live Input VU Meter Bar
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isRecordingOrPaused) String.format("RMS %.1f dBFS", rmsDb) else "Input Level",
                        fontSize = 10.sp,
                        color = Color(0xFF64748B)
                    )
                    Text(
                        text = "${(peakAmplitude * 100).toInt()}%",
                        fontSize = 10.sp,
                        color = if (isClipping || peakAmplitude > 0.85f) Color(0xFFFF5252) else Color(0xFF00E5FF)
                    )
                }
                LinearProgressIndicator(
                    progress = { peakAmplitude.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = if (isClipping || peakAmplitude > 0.85f) Color(0xFFFF1744) else Color(0xFF00E5FF),
                    trackColor = Color(0xFF1E293B)
                )
            }

            // Live Scrolling Waveform
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0C1322))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                if (liveWaveform.isEmpty()) {
                    Text(
                        text = Strings.get(currentLang, "mic_test_subtitle"),
                        fontSize = 11.sp,
                        color = Color(0xFF475569),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    AudioWaveform(
                        amplitudes = liveWaveform,
                        waveColor = if (recordingState == RecordingState.PAUSED) Color(0xFFEAB308) else Color(0xFFFF5252)
                    )
                }
            }

            // Main Record / Pause / Stop Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRecordingOrPaused) {
                    IconButton(
                        onClick = {
                            if (recordingState == RecordingState.RECORDING) onPauseRecording()
                            else onResumeRecording()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF1E293B), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (recordingState == RecordingState.RECORDING) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Pause/Resume",
                            tint = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.width(20.dp))

                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .shadow(12.dp, CircleShape, ambientColor = Color(0xFFFF1744), spotColor = Color(0xFFFF1744))
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFFFF1744), Color(0xFFD50000))))
                            .clickable { onStopRecording() }
                            .testTag("stop_recording_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop & Save",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(20.dp))

                    IconButton(
                        onClick = onCancelRecording,
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0xFF1E293B), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Discard Recording",
                            tint = Color(0xFFFF5252)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .shadow(12.dp, CircleShape, ambientColor = Color(0xFFFF5252), spotColor = Color(0xFFFF1744))
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFFFF5252), Color(0xFFD50000))))
                            .clickable { onStartRecording() }
                            .testTag("start_recording_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Start Recording",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }
    }
}
