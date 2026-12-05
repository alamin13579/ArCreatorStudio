package com.alaminitbd.onecreatorsoft.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark

@Composable
fun AudioStudioPreviewScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit
) {
    var isRecording by remember { mutableStateOf(false) }
    var gainValue by remember { mutableStateOf(0.7f) }
    var reverbValue by remember { mutableStateOf(0.35f) }
    var studioMessage by remember { mutableStateOf("") }

    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Text(
                    text = "Audio Studio Pro",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                IconButton(onClick = { studioMessage = "Audio exported successfully" }) {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = "Export",
                        tint = Color(0xFF00E5FF)
                    )
                }
            }

            // Lyrics and Script Card (matching Images 8 & 9)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF131D31))
                    .border(1.dp, Color(0xFF23304B), RoundedCornerShape(20.dp))
                    .padding(20.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "‘তোর আকাশ নীল শান্ত ছায়া,\nএই মনে কেন এত মায়া?\nদূর সীমানায় হাত বাড়িয়ে,\nতোকে নিয়ে গান গাই আজ।’",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFF1F5F9),
                        textAlign = TextAlign.Center,
                        lineHeight = 28.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Vocal Lead • Studio Mic Active",
                        fontSize = 12.sp,
                        color = Color(0xFF00E5FF)
                    )
                }
            }

            // Multitrack DAW Timeline Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF101726))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(20.dp))
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Time Ruler
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("0:45", fontSize = 11.sp, color = Color(0xFF64748B))
                        Text("1:15", fontSize = 11.sp, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                        Text("2:30", fontSize = 11.sp, color = Color(0xFF64748B))
                    }

                    // Track 1: Vocal Track (Cyan glowing waveform)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0C1929))
                            .border(1.5.dp, Color(0xFF00E5FF), RoundedCornerShape(12.dp))
                            .padding(8.dp)
                    ) {
                        Column {
                            Text(
                                text = "কণ্ঠ ট্র্যাক ১ (Vocal Track)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00E5FF)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val bars = 50
                                val step = w / bars
                                for (i in 0 until bars) {
                                    val barH = (Math.sin(i * 0.35) * 0.45 + 0.5).toFloat() * h
                                    val x = i * step + step / 2
                                    drawLine(
                                        color = Color(0xFF00E5FF),
                                        start = Offset(x, (h - barH) / 2),
                                        end = Offset(x, (h + barH) / 2),
                                        strokeWidth = 2.5f
                                    )
                                }
                            }
                        }
                    }

                    // Track 2: Background Music (Gray waveform)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF161F33))
                            .border(1.dp, Color(0xFF334155), RoundedCornerShape(12.dp))
                            .padding(8.dp)
                    ) {
                        Column {
                            Text(
                                text = "ব্যাকগ্রাউন্ড মিউজিক (Backing Track)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF94A3B8)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val bars = 50
                                val step = w / bars
                                for (i in 0 until bars) {
                                    val barH = (Math.cos(i * 0.4) * 0.35 + 0.4).toFloat() * h
                                    val x = i * step + step / 2
                                    drawLine(
                                        color = Color(0xFF64748B),
                                        start = Offset(x, (h - barH) / 2),
                                        end = Offset(x, (h + barH) / 2),
                                        strokeWidth = 2.5f
                                    )
                                }
                            }
                        }
                    }

                    // Quick Track Controls (Cutter, BG Sound, Delete)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Cutter
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E293B))
                                .clickable { studioMessage = "Cutter tool active" },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ContentCut, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cutter", fontSize = 12.sp, color = Color.White)
                            }
                        }

                        // BG Sound
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E293B))
                                .clickable { studioMessage = "BG Sound leveled" },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("BG Sound", fontSize = 12.sp, color = Color.White)
                            }
                        }

                        // Delete
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E293B))
                                .clickable { studioMessage = "Selected slice deleted" },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF5252), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Delete", fontSize = 12.sp, color = Color(0xFFFF5252))
                            }
                        }
                    }
                }
            }

            // Bottom Sliders & Center Record Button (Images 8 & 9)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF131D31))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Gain Booster Slider
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "গেইন বুস্টার (Gain)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE2E8F0)
                        )
                        Slider(
                            value = gainValue,
                            onValueChange = { gainValue = it },
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF00E5FF),
                                activeTrackColor = Color(0xFF00E5FF)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Glowing Record Mic Button
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(12.dp, CircleShape, ambientColor = Color(0xFFFF5252), spotColor = Color(0xFFFF1744))
                            .clip(CircleShape)
                            .background(
                                if (isRecording) Brush.linearGradient(listOf(Color(0xFFEF4444), Color(0xFFB91C1C)))
                                else Brush.linearGradient(listOf(Color(0xFFFF5252), Color(0xFFD50000)))
                            )
                            .clickable { isRecording = !isRecording },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = "Record",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Reverb Slider
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "রিভার্ব (Reverb)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFFE2E8F0)
                        )
                        Slider(
                            value = reverbValue,
                            onValueChange = { reverbValue = it },
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF00E5FF),
                                activeTrackColor = Color(0xFF00E5FF)
                            )
                        )
                    }
                }
            }

            if (studioMessage.isNotBlank()) {
                Text(
                    text = studioMessage,
                    fontSize = 13.sp,
                    color = Color(0xFF00E5FF),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
