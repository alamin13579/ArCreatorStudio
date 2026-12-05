package com.alaminitbd.onecreatorsoft.ui.screens

import androidx.compose.animation.core.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark
import kotlinx.coroutines.delay

@Composable
fun TeleprompterPreviewScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit
) {
    var isRecording by remember { mutableStateOf(false) }
    var selectedAspect by remember { mutableStateOf("9:16") }
    var scrollSpeed by remember { mutableStateOf(2f) }
    var fontSizeSp by remember { mutableStateOf(20f) }
    var elapsedSeconds by remember { mutableStateOf(0) }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            while (true) {
                delay(1000L)
                elapsedSeconds++
            }
        }
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(isRecording, scrollSpeed) {
        if (isRecording) {
            while (isRecording) {
                delay(40L)
                val nextPos = (scrollState.value + (scrollSpeed * 2).toInt()).coerceAtMost(scrollState.maxValue)
                scrollState.scrollTo(nextPos)
            }
        }
    }

    val formatTimer = { sec: Int ->
        val m = sec / 60
        val s = sec % 60
        String.format("%02d:%02d", m, s)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Camera simulation preview
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFF020617))
                    )
                )
        )

        // Top bar with Aspect Ratio chips and Back button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0x66000000))
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White
                )
            }

            // Aspect ratio chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0x66000000))
                    .padding(4.dp)
            ) {
                listOf("9:16", "16:9", "1:1").forEach { ratio ->
                    val isSelected = selectedAspect == ratio
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) Color(0xFF38BDF8) else Color.Transparent)
                            .clickable { selectedAspect = ratio }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = ratio,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color(0xFF0F172A) else Color.White
                        )
                    }
                }
            }

            // Timer display
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isRecording) Color(0x99EF4444) else Color(0x66000000)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isRecording) Color.Red else Color.Gray)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = formatTimer(elapsedSeconds),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // Floating glass teleprompter script window
        Box(
            modifier = Modifier
                .fillMaxWidth(if (selectedAspect == "16:9") 0.92f else 0.88f)
                .height(340.dp)
                .align(Alignment.Center)
                .shadow(16.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xCC090D16))
                .border(1.dp, Color(0x3338BDF8), RoundedCornerShape(24.dp))
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
            ) {
                Text(
                    text = "AR Creator Studio Teleprompter Pro\n\n" +
                            "Welcome creator! Read smoothly and confidently into the camera lens.\n\n" +
                            "Create short videos, Reels, TikTok, YouTube videos, and podcasts with zero memorization. Your eye contact stays naturally focused right on your audience while the text scrolls at your custom speed.\n\n" +
                            "Adjust the scrolling pace and font size anytime using the sliders below. Tap the red button to start recording!",
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * 1.45f).sp,
                    color = Color(0xFFF8FAFC),
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Center eye-contact guideline marker
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color(0x4400E5FF))
                    .align(Alignment.Center)
            )
        }

        // Bottom Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xE60A0F1D), Color(0xFF0A0F1D))
                    )
                )
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Sliders for Speed and Font Size
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Speed: ${scrollSpeed.toInt()}x",
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8)
                    )
                    Slider(
                        value = scrollSpeed,
                        onValueChange = { scrollSpeed = it },
                        valueRange = 1f..6f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF38BDF8),
                            activeTrackColor = Color(0xFF38BDF8)
                        )
                    )
                }
                Spacer(modifier = Modifier.width(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Font: ${fontSizeSp.toInt()}sp",
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8)
                    )
                    Slider(
                        value = fontSizeSp,
                        onValueChange = { fontSizeSp = it },
                        valueRange = 16f..32f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFFA855F7),
                            activeTrackColor = Color(0xFFA855F7)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Large glowing Record button
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = CircleShape,
                        ambientColor = Color(0xFFFF5252),
                        spotColor = Color(0xFFFF1744)
                    )
                    .clip(CircleShape)
                    .background(
                        if (isRecording) Brush.linearGradient(listOf(Color(0xFFEF4444), Color(0xFF991B1B)))
                        else Brush.linearGradient(listOf(Color(0xFFFF5252), Color(0xFFD50000)))
                    )
                    .border(4.dp, Color.White, CircleShape)
                    .clickable {
                        isRecording = !isRecording
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isRecording) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }
        }
    }
}
