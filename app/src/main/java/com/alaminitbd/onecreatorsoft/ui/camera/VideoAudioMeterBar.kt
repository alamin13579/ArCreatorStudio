package com.alaminitbd.onecreatorsoft.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.camera.VideoAudioCaptureState
import com.alaminitbd.onecreatorsoft.camera.VideoAudioMeterState
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

/**
 * Compact, low-overhead VU audio meter & mic state strip for active Camera Studio recording.
 * Draws segmented bars directly on Canvas to avoid layout thrash during UHD capture.
 */
@Composable
fun VideoAudioMeterBar(
    currentLang: AppLanguage,
    meterState: VideoAudioMeterState,
    canToggleMuteDuringRecording: Boolean,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (statusKey, statusColor, statusIcon) = remember(meterState.audioState) {
        when (meterState.audioState) {
            VideoAudioCaptureState.ACTIVE -> Triple(
                "video_mic_active",
                Color(0xFF00E676),
                Icons.Default.Mic
            )
            VideoAudioCaptureState.MUTED -> Triple(
                "video_mic_muted",
                Color(0xFFFFB703),
                Icons.Default.MicOff
            )
            VideoAudioCaptureState.SOURCE_SILENCED -> Triple(
                "video_audio_silenced",
                Color(0xFFFF7043),
                Icons.Default.VolumeOff
            )
            VideoAudioCaptureState.DISABLED -> Triple(
                "video_mic_muted",
                Color(0xFF94A3B8),
                Icons.Default.MicOff
            )
            VideoAudioCaptureState.UNAVAILABLE -> Triple(
                "video_audio_unavailable",
                Color(0xFFFF5252),
                Icons.Default.MicOff
            )
            VideoAudioCaptureState.UNKNOWN -> Triple(
                "video_audio_meter",
                Color(0xFF38BDF8),
                Icons.Default.GraphicEq
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.72f),
        border = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .testTag("video_audio_meter_bar")
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = Strings.get(currentLang, statusKey),
                tint = statusColor,
                modifier = Modifier.size(16.dp)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Strings.get(currentLang, statusKey),
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (meterState.audioState == VideoAudioCaptureState.ACTIVE) {
                        val pct = (meterState.visualLevel * 100).toInt().coerceIn(0, 100)
                        Text(
                            text = "$pct%",
                            color = Color(0xFFCBD5E1),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Segmented Canvas VU Meter (14 segments, zero per-bar Compose node allocations)
                val visualLevel = meterState.visualLevel.coerceIn(0f, 1f)
                val isMeterLive = meterState.audioState == VideoAudioCaptureState.ACTIVE
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                ) {
                    val segmentCount = 14
                    val gap = 3.dp.toPx()
                    val segWidth = ((size.width - gap * (segmentCount - 1)) / segmentCount).coerceAtLeast(2f)
                    val activeSegments = if (isMeterLive) {
                        (visualLevel * segmentCount).toInt().coerceIn(0, segmentCount)
                    } else 0

                    for (i in 0 until segmentCount) {
                        val x = i * (segWidth + gap)
                        val color = when {
                            i >= activeSegments -> Color(0xFF1E293B)
                            i >= 11 -> Color(0xFFFF5252)
                            i >= 8 -> Color(0xFFFFB703)
                            else -> Color(0xFF00E676)
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, 0f),
                            size = Size(segWidth, size.height),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    }
                }
            }

            if (canToggleMuteDuringRecording) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { onToggleMute() }
                        .testTag("video_recording_mute_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isMuted) Color(0xFF450A0A) else Color(0xFF1E293B))
                            .border(
                                1.dp,
                                if (isMuted) Color(0xFFFF5252) else Color(0xFF334155),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = Strings.get(
                                currentLang,
                                if (isMuted) "video_mic_muted" else "video_mic_active"
                            ),
                            tint = if (isMuted) Color(0xFFFF5252) else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
