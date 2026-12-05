package com.alaminitbd.onecreatorsoft.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class EditorTool(val id: String, val label: String, val icon: ImageVector)

@Composable
fun EditorToolbar(
    selectedTool: String,
    onToolSelected: (String) -> Unit
) {
    val tools = listOf(
        EditorTool("trim", "Trim", Icons.Default.ContentCut),
        EditorTool("split", "Split", Icons.Default.CallSplit),
        EditorTool("crop", "Crop", Icons.Default.Crop),
        EditorTool("rotate", "Rotate", Icons.Default.RotateRight),
        EditorTool("speed", "Speed", Icons.Default.Speed),
        EditorTool("effects", "Effects", Icons.Default.AutoFixHigh),
        EditorTool("transitions", "Fade", Icons.Default.Gradient),
        EditorTool("audio", "Audio", Icons.Default.VolumeUp),
        EditorTool("bgm", "BGM", Icons.Default.MusicNote),
        EditorTool("text", "Text", Icons.Default.TextFields),
        EditorTool("overlay", "Image", Icons.Default.AddPhotoAlternate),
        EditorTool("subtitles", "Subtitles", Icons.Default.Subtitles)
    )

    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tools, key = { it.id }) { tool ->
            val isSelected = tool.id == selectedTool
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSelected) Color(0xFF1E293B) else Color(0xFF131D31))
                    .clickable { onToolSelected(tool.id) }
                    .padding(horizontal = 13.dp, vertical = 8.dp)
                    .testTag("editor_tool_${tool.id}")
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = tool.label,
                    tint = if (isSelected) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                    modifier = Modifier.size(21.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = tool.label,
                    fontSize = 11.sp,
                    color = if (isSelected) Color.White else Color(0xFF94A3B8)
                )
            }
        }
    }
}
