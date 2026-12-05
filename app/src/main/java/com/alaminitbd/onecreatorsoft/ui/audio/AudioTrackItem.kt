package com.alaminitbd.onecreatorsoft.ui.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.model.AudioClip
import com.alaminitbd.onecreatorsoft.audio.model.AudioTrack

@Composable
fun AudioTrackItem(
    track: AudioTrack,
    isSelected: Boolean,
    selectedClipId: String?,
    onSelectTrack: () -> Unit,
    onSelectClip: (String) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onDeleteClip: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackAccentColor = when (track.trackType) {
        "vocal" -> Color(0xFF00E5FF) // Neon Cyan
        "bgm" -> Color(0xFFA855F7) // Neon Purple
        "sfx" -> Color(0xFF10B981) // Neon Emerald
        else -> Color(0xFF38BDF8)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(82.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isSelected) Color(0xFF131D31) else Color(0xFF0C1322))
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) trackAccentColor else Color(0xFF1E293B),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable { onSelectTrack() }
            .padding(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Track Control Header (Left Column)
            Column(
                modifier = Modifier
                    .width(110.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (track.trackType == "vocal") Icons.Default.Mic else Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = trackAccentColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = track.name,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Mute and Solo Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Mute (M) Button
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (track.isMuted) Color(0xFFEF4444) else Color(0xFF1E293B),
                        modifier = Modifier
                            .weight(1f)
                            .height(22.dp)
                            .clickable { onToggleMute() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("M", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }

                    // Solo (S) Button
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (track.isSolo) Color(0xFFEAB308) else Color(0xFF1E293B),
                        modifier = Modifier
                            .weight(1f)
                            .height(22.dp)
                            .clickable { onToggleSolo() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("S", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (track.isSolo) Color.Black else Color.White)
                        }
                    }
                }

                // Volume slider
                Slider(
                    value = track.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1.5f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = trackAccentColor,
                        activeTrackColor = trackAccentColor,
                        inactiveTrackColor = Color(0xFF1E293B)
                    )
                )
            }

            // Clips Sequence Container (Right Area)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (track.clips.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "Empty track • Tap + to record or import audio",
                            fontSize = 11.sp,
                            color = Color(0xFF475569)
                        )
                    }
                } else {
                    track.clips.forEach { clip ->
                        val isClipSelected = clip.id == selectedClipId
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isClipSelected) Color(0xFF1E293B) else Color(0xFF0F172A),
                            border = BorderStroke(
                                width = if (isClipSelected) 1.5.dp else 1.dp,
                                color = if (isClipSelected) trackAccentColor else Color(0xFF334155)
                            ),
                            modifier = Modifier
                                .width(130.dp)
                                .fillMaxHeight()
                                .clickable { onSelectClip(clip.id) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = clip.displayName,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onDeleteClip(clip.id) },
                                        modifier = Modifier.size(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Delete Clip",
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }

                                // Waveform
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(28.dp)
                                ) {
                                    AudioWaveform(
                                        amplitudes = clip.waveformAmplitudes,
                                        waveColor = if (track.isMuted) Color(0xFF64748B) else trackAccentColor
                                    )
                                }

                                // Timing and Speed Badge
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${clip.durationMs / 1000}s",
                                        fontSize = 9.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                    Text(
                                        text = "${clip.speed}x • ${(clip.volume * 100).toInt()}%",
                                        fontSize = 9.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
