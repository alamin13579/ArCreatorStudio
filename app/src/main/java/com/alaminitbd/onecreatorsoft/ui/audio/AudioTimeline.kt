package com.alaminitbd.onecreatorsoft.ui.audio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.model.AudioTrack

@Composable
fun AudioTimeline(
    tracks: List<AudioTrack>,
    selectedTrackIndex: Int,
    selectedClipId: String?,
    currentPositionMs: Long,
    totalDurationMs: Long,
    zoomLevel: Float,
    onSelectTrack: (Int) -> Unit,
    onSelectClip: (String) -> Unit,
    onToggleMute: (Int) -> Unit,
    onToggleSolo: (Int) -> Unit,
    onTrackVolumeChange: (Int, Float) -> Unit,
    onDeleteClip: (String) -> Unit,
    onAddAudioClick: () -> Unit,
    onRecordToTrackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0F172A))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Timeline Top Header & Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Multi-Track Timeline (${tracks.size} tracks)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Button(
                        onClick = onAddAudioClick,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("+ Audio", fontSize = 11.sp, color = Color(0xFF00E5FF))
                    }

                    Button(
                        onClick = onRecordToTrackClick,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("+ Record", fontSize = 11.sp, color = Color(0xFFFF5252))
                    }
                }

                Text(
                    text = "${currentPositionMs / 1000}s / ${totalDurationMs / 1000}s",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Time Ruler
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 115.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("0:00", fontSize = 10.sp, color = Color(0xFF64748B))
                Text("0:15", fontSize = 10.sp, color = Color(0xFF64748B))
                Text("0:30", fontSize = 10.sp, color = Color(0xFF64748B))
                Text("0:45", fontSize = 10.sp, color = Color(0xFF64748B))
                Text("1:00+", fontSize = 10.sp, color = Color(0xFF64748B))
            }

            // Tracks Column
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tracks.forEach { track ->
                    AudioTrackItem(
                        track = track,
                        isSelected = track.index == selectedTrackIndex,
                        selectedClipId = selectedClipId,
                        onSelectTrack = { onSelectTrack(track.index) },
                        onSelectClip = { onSelectClip(it) },
                        onToggleMute = { onToggleMute(track.index) },
                        onToggleSolo = { onToggleSolo(track.index) },
                        onVolumeChange = { onTrackVolumeChange(track.index, it) },
                        onDeleteClip = { onDeleteClip(it) }
                    )
                }
            }
        }
    }
}
