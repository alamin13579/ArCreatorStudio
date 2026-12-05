package com.alaminitbd.onecreatorsoft.ui.audio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
fun AudioMixerPanel(
    tracks: List<AudioTrack>,
    onTrackVolumeChange: (Int, Float) -> Unit,
    onTrackPanChange: (Int, Float) -> Unit,
    onToggleMute: (Int) -> Unit,
    onToggleSolo: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF131D31))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Audio Mixer Console",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                tracks.forEach { track ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0C1322),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier
                            .weight(1f)
                            .padding(2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = track.name,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8),
                                maxLines = 1
                            )

                            // Mute and Solo row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (track.isMuted) Color(0xFFEF4444) else Color(0xFF1E293B),
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clickable { onToggleMute(track.index) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("M", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (track.isSolo) Color(0xFFEAB308) else Color(0xFF1E293B),
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clickable { onToggleSolo(track.index) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("S", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (track.isSolo) Color.Black else Color.White)
                                    }
                                }
                            }

                            // Volume Fader
                            Text(
                                text = "Vol: ${(track.volume * 100).toInt()}%",
                                fontSize = 9.sp,
                                color = Color(0xFF94A3B8)
                            )
                            Slider(
                                value = track.volume,
                                onValueChange = { onTrackVolumeChange(track.index, it) },
                                valueRange = 0f..1.5f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF00E5FF),
                                    activeTrackColor = Color(0xFF00E5FF)
                                )
                            )

                            // Pan (Balance) Slider
                            Text(
                                text = "Pan: ${if (track.pan == 0f) "C" else if (track.pan < 0) "L ${(track.pan * -100).toInt()}%" else "R ${(track.pan * 100).toInt()}%"}",
                                fontSize = 9.sp,
                                color = Color(0xFF94A3B8)
                            )
                            Slider(
                                value = track.pan,
                                onValueChange = { onTrackPanChange(track.index, it) },
                                valueRange = -1f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFA855F7),
                                    activeTrackColor = Color(0xFFA855F7)
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
