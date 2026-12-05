package com.alaminitbd.onecreatorsoft.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TimelineEditor(
    clips: List<TimelineClip>,
    currentPositionMs: Long,
    selectedClipId: String?,
    onSelectClip: (String?) -> Unit,
    onSeek: (Long) -> Unit,
    onRemoveClip: (String) -> Unit,
    onAddClipClick: () -> Unit = {},
    onMoveClipLeft: (Int) -> Unit = {},
    onMoveClipRight: (Int) -> Unit = {}
) {
    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF131D31))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        val totalDur = clips.sumOf { it.durationMs }.coerceAtLeast(1L)
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Video Timeline (${clips.size} clips)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    IconButton(
                        onClick = onAddClipClick,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.AddCircle, contentDescription = "Add Media to Timeline", tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                    }
                }
                Text("${currentPositionMs / 1000}s / ${clips.sumOf { it.durationMs } / 1000}s", color = Color(0xFF94A3B8), fontSize = 11.sp)
            }

            if (clips.isNotEmpty()) {
                Slider(
                    value = currentPositionMs.toFloat().coerceIn(0f, totalDur.toFloat()),
                    onValueChange = { onSeek(it.toLong()) },
                    valueRange = 0f..totalDur.toFloat(),
                    modifier = Modifier.fillMaxWidth().height(20.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .horizontalScroll(scrollState),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (clips.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { onAddClipClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+ Tap here to import media assets into timeline", color = Color(0xFF38BDF8), fontSize = 13.sp)
                    }
                } else {
                    clips.forEachIndexed { index, clip ->
                        val isSelected = clip.id == selectedClipId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) Color(0xFF2563EB) else Color(0xFF1E293B),
                            border = if (isSelected) BorderStroke(1.dp, Color(0xFF38BDF8)) else null,
                            modifier = Modifier
                                .width(135.dp)
                                .fillMaxHeight()
                                .clickable { onSelectClip(clip.id) }
                        ) {
                            Column(
                                modifier = Modifier.padding(6.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Videocam, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
                                    Row {
                                        if (index > 0) {
                                            IconButton(onClick = { onMoveClipLeft(index) }, modifier = Modifier.size(18.dp)) {
                                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move Left", tint = Color(0xFF94A3B8), modifier = Modifier.size(12.dp))
                                            }
                                        }
                                        if (index < clips.size - 1) {
                                            IconButton(onClick = { onMoveClipRight(index) }, modifier = Modifier.size(18.dp)) {
                                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move Right", tint = Color(0xFF94A3B8), modifier = Modifier.size(12.dp))
                                            }
                                        }
                                        IconButton(
                                            onClick = { onRemoveClip(clip.id) },
                                            modifier = Modifier.size(18.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(13.dp))
                                        }
                                    }
                                }
                                Text(
                                    text = clip.displayName,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${clip.durationMs / 1000}s • ${clip.speed}x • ${clip.cropRatio}",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
