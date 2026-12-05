package com.alaminitbd.onecreatorsoft.ui.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.data.MediaType
import kotlin.math.roundToInt

@Composable
fun EditorPropertiesPanel(
    state: VideoEditorState,
    viewModel: VideoEditorViewModel,
    projectMediaAssets: List<MediaAssetEntity> = emptyList()
) {
    val selectedClip = state.clips.find { it.id == state.selectedClipId }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importImageOverlay(uri)
    }

    val bgmPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importBgmUri(uri)
    }

    var textInput by remember { mutableStateOf("") }
    var textPosPreset by remember { mutableStateOf("Bottom") }
    var subtitleInput by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 135.dp, max = 260.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF131D31))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        val timelineOnlyTool = state.selectedTool in setOf("text", "overlay", "subtitles", "bgm")
        if (selectedClip == null && !timelineOnlyTool) {
            Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Select a clip on the timeline to edit properties",
                    color = Color(0xFF64748B),
                    fontSize = 13.sp
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedClip != null && !timelineOnlyTool) {
                    Text(
                        "Editing: ${selectedClip.displayName}",
                        color = Color(0xFF38BDF8),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                when (state.selectedTool) {
                    "trim" -> selectedClip?.let { clip ->
                        Text(
                            "In: ${clip.startTimeMs}ms • Out: ${clip.endTimeMs}ms • Timeline: ${clip.durationMs}ms",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(onClick = {
                                viewModel.trimClip(clip.id, (clip.startTimeMs - 500L).coerceAtLeast(0L), clip.endTimeMs)
                            }) { Text("-0.5s In", fontSize = 11.sp) }
                            OutlinedButton(onClick = {
                                viewModel.trimClip(clip.id, clip.startTimeMs + 500L, clip.endTimeMs)
                            }) { Text("+0.5s In", fontSize = 11.sp) }
                            OutlinedButton(onClick = {
                                viewModel.trimClip(clip.id, clip.startTimeMs, clip.endTimeMs - 500L)
                            }) { Text("-0.5s Out", fontSize = 11.sp) }
                            OutlinedButton(onClick = {
                                viewModel.trimClip(clip.id, clip.startTimeMs, clip.endTimeMs + 500L)
                            }) { Text("+0.5s Out", fontSize = 11.sp) }
                        }
                    }

                    "split" -> selectedClip?.let { clip ->
                        Text(
                            "Split clip at playhead (${state.currentPositionMs}ms) or clip midpoint",
                            color = Color(0xFFCBD5E1),
                            fontSize = 12.sp
                        )
                        Button(
                            onClick = { viewModel.splitClip(clip.id, state.currentPositionMs) },
                            modifier = Modifier.testTag("btn_split_clip")
                        ) {
                            Text("Split Clip")
                        }
                    }

                    "crop" -> selectedClip?.let { clip ->
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Original", "16:9", "9:16", "1:1", "4:5").forEach { ratio ->
                                FilterChip(
                                    selected = clip.cropRatio == ratio,
                                    onClick = { viewModel.updateClipCrop(clip.id, ratio) },
                                    label = { Text(ratio) }
                                )
                            }
                        }
                    }

                    "rotate" -> selectedClip?.let { clip ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 90, 180, 270).forEach { deg ->
                                FilterChip(
                                    selected = clip.rotation == deg,
                                    onClick = { viewModel.updateClipRotation(clip.id, deg) },
                                    label = { Text("$deg°") }
                                )
                            }
                        }
                    }

                    "speed" -> selectedClip?.let { clip ->
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                FilterChip(
                                    selected = clip.speed == spd,
                                    onClick = { viewModel.updateClipSpeed(clip.id, spd) },
                                    label = { Text("${spd}x") }
                                )
                            }
                        }
                    }

                    "effects" -> selectedClip?.let { clip ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Color Filter Preset", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = {
                                viewModel.updateClipEffects(clip.id, 0f, 0f, 0f, "None")
                            }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reset", modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reset", fontSize = 11.sp)
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VideoFilterPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = clip.colorFilter.equals(preset.id, true),
                                    onClick = {
                                        viewModel.updateClipEffects(
                                            clip.id,
                                            clip.brightness,
                                            clip.contrast,
                                            clip.saturation,
                                            preset.id
                                        )
                                    },
                                    label = { Text(preset.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        EffectSliderRow(
                            label = "Brightness",
                            valueText = "${(clip.brightness * 100).roundToInt()}%",
                            value = clip.brightness,
                            range = -0.45f..0.45f,
                            onChange = { v ->
                                viewModel.updateClipEffects(clip.id, v, clip.contrast, clip.saturation, clip.colorFilter)
                            }
                        )
                        EffectSliderRow(
                            label = "Contrast",
                            valueText = "${(clip.contrast * 100).roundToInt()}%",
                            value = clip.contrast,
                            range = -0.45f..0.45f,
                            onChange = { v ->
                                viewModel.updateClipEffects(clip.id, clip.brightness, v, clip.saturation, clip.colorFilter)
                            }
                        )
                        EffectSliderRow(
                            label = "Saturation",
                            valueText = "${clip.saturation.roundToInt()}",
                            value = clip.saturation,
                            range = -80f..80f,
                            onChange = { v ->
                                viewModel.updateClipEffects(clip.id, clip.brightness, clip.contrast, v, clip.colorFilter)
                            }
                        )
                    }

                    "transitions" -> selectedClip?.let { clip ->
                        val activeType = ClipTransitionType.fromValue(clip.transition)
                        Text("Clip Transition (Media3 Luminance Fade)", color = Color.White, fontSize = 12.sp)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ClipTransitionType.entries.forEach { tr ->
                                FilterChip(
                                    selected = activeType == tr,
                                    onClick = { viewModel.updateClipTransition(clip.id, tr.label, clip.transitionDurationMs) },
                                    label = { Text(tr.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        if (activeType != ClipTransitionType.CUT) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(300L, 500L, 1000L).forEach { dur ->
                                    FilterChip(
                                        selected = clip.transitionDurationMs == dur,
                                        onClick = { viewModel.updateClipTransition(clip.id, activeType.label, dur) },
                                        label = { Text("${dur}ms", fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }

                    "audio" -> selectedClip?.let { clip ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Muted:", color = Color.White, fontSize = 12.sp)
                            Switch(
                                checked = clip.isMuted,
                                onCheckedChange = { viewModel.updateClipAudio(clip.id, clip.volume, it) }
                            )
                            Text("Vol: ${(clip.volume * 100).roundToInt()}%", color = Color(0xFF38BDF8), fontSize = 12.sp)
                        }
                        Slider(
                            value = clip.volume,
                            onValueChange = { viewModel.updateClipAudio(clip.id, it, clip.isMuted) },
                            valueRange = 0f..1.5f,
                            enabled = !clip.isMuted
                        )
                    }

                    "bgm" -> {
                        Text("Background Music Track (Mixed via Media3)", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { bgmPickerLauncher.launch(arrayOf("audio/*")) },
                                modifier = Modifier.testTag("btn_pick_bgm_audio")
                            ) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Pick Audio File", fontSize = 12.sp)
                            }
                            val audioAssets = projectMediaAssets.filter { it.mediaType == MediaType.AUDIO && !it.isDeleted }
                            audioAssets.take(3).forEach { asset ->
                                OutlinedButton(onClick = { viewModel.addProjectAudioAsBgm(asset) }) {
                                    Text("+ ${asset.displayName.take(12)}", fontSize = 11.sp)
                                }
                            }
                        }
                        state.audioTracks.forEach { track ->
                            Surface(color = Color(0xFF1E293B), shape = RoundedCornerShape(10.dp)) {
                                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(track.displayName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("${(track.volume * 100).roundToInt()}%", color = Color(0xFF38BDF8), fontSize = 11.sp)
                                            IconButton(onClick = { viewModel.removeBgmTrack(track.id) }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Default.Delete, contentDescription = "Remove BGM", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    Slider(
                                        value = track.volume,
                                        onValueChange = { viewModel.updateBgmTrack(track.copy(volume = it)) },
                                        valueRange = 0f..1.25f
                                    )
                                }
                            }
                        }
                    }

                    "text" -> {
                        Text("Text Overlay (Exported via Media3 OverlayEffect)", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = textInput,
                                onValueChange = { textInput = it },
                                placeholder = { Text("Enter overlay text...", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("input_text_overlay")
                            )
                            Button(
                                onClick = {
                                    val y = when (textPosPreset) {
                                        "Top" -> 0.18f
                                        "Center" -> 0.50f
                                        else -> 0.80f
                                    }
                                    val start = state.currentPositionMs
                                    val end = (start + 3500L).coerceAtMost(state.totalDurationMs.coerceAtLeast(start + 3500L))
                                    viewModel.addTextOverlay(textInput, start, end, 0.5f, y)
                                    textInput = ""
                                },
                                modifier = Modifier.testTag("btn_add_text_overlay")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add Text")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Top", "Center", "Bottom").forEach { pos ->
                                FilterChip(selected = textPosPreset == pos, onClick = { textPosPreset = pos }, label = { Text(pos, fontSize = 11.sp) })
                            }
                        }
                        state.textOverlays.forEach { t ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF1E293B)).padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("\"${t.text}\" (${t.startMs / 1000}s-${t.endMs / 1000}s)", color = Color.White, fontSize = 11.sp)
                                IconButton(onClick = { viewModel.removeTextOverlay(t.id) }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Text", tint = Color(0xFFEF4444), modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }

                    "overlay" -> {
                        Text("Image / Watermark Overlay", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        val graphicAssets = projectMediaAssets.filter {
                            !it.isDeleted && (it.mediaType == MediaType.LOGO || it.mediaType == MediaType.IMAGE || it.mediaType == MediaType.THUMBNAIL)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier.testTag("btn_pick_image_overlay")
                            ) {
                                Text("Pick Image / Logo", fontSize = 12.sp)
                            }
                            graphicAssets.take(4).forEach { asset ->
                                OutlinedButton(
                                    onClick = { viewModel.addProjectAssetAsImageOverlay(asset) },
                                    modifier = Modifier.testTag("btn_project_logo_overlay_${asset.id}")
                                ) {
                                    Text("+ ${asset.displayName.take(14)}", fontSize = 11.sp)
                                }
                            }
                        }
                        state.imageOverlays.forEach { img ->
                            Surface(color = Color(0xFF1E293B), shape = RoundedCornerShape(10.dp)) {
                                Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text(img.displayName, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { viewModel.removeImageOverlay(img.id) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete Overlay", tint = Color(0xFFEF4444), modifier = Modifier.size(15.dp))
                                        }
                                    }
                                    EffectSliderRow(
                                        label = "Scale",
                                        valueText = "${(img.scale * 100).roundToInt()}%",
                                        value = img.scale,
                                        range = 0.1f..0.7f,
                                        onChange = { viewModel.updateImageOverlay(img.copy(scale = it)) }
                                    )
                                    EffectSliderRow(
                                        label = "Opacity",
                                        valueText = "${(img.alpha * 100).roundToInt()}%",
                                        value = img.alpha,
                                        range = 0.2f..1.0f,
                                        onChange = { viewModel.updateImageOverlay(img.copy(alpha = it)) }
                                    )
                                }
                            }
                        }
                    }

                    "subtitles" -> {
                        Text("Burned-In Subtitles", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = subtitleInput,
                                onValueChange = { subtitleInput = it },
                                placeholder = { Text("Enter caption line...", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = {
                                val start = state.currentPositionMs
                                val end = (start + 3000L).coerceAtLeast(start + 3000L)
                                viewModel.addSubtitle(subtitleInput, start, end)
                                subtitleInput = ""
                            }) {
                                Icon(Icons.Default.Add, contentDescription = "Add Subtitle")
                            }
                        }
                        state.subtitles.forEach { s ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF1E293B)).padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${s.text} (${s.startMs / 1000}s-${s.endMs / 1000}s)", color = Color(0xFFFFEB3B), fontSize = 11.sp)
                                IconButton(onClick = { viewModel.removeSubtitle(s.id) }, modifier = Modifier.size(24.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Subtitle", tint = Color(0xFFEF4444), modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }

                    else -> {
                        Text("Tool options for ${state.selectedTool}", color = Color(0xFF94A3B8), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun EffectSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xFFCBD5E1), fontSize = 11.sp)
            Text(valueText, color = Color(0xFF38BDF8), fontSize = 11.sp)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
