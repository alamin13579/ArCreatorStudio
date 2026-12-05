package com.alaminitbd.onecreatorsoft.ui.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.mastering.*
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import kotlin.math.roundToInt

private val MasterBgCard = Color(0xFF0F172A)
private val MasterBorder = Color(0xFF1E293B)
private val AccentCyan = Color(0xFF00E5FF)
private val AccentGreen = Color(0xFF00E676)
private val AccentAmber = Color(0xFFFFB300)
private val AccentPurple = Color(0xFFA855F7)

@Composable
fun SourceVersionSelectorCard(
    currentLang: AppLanguage,
    sources: List<MasteringAudioSource>,
    selectedSource: MasteringAudioSource?,
    onSelectSource: (MasteringAudioSource) -> Unit
) {
    Surface(
        color = MasterBgCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MasterBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Layers, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                Text(
                    text = Strings.get(currentLang, "master_source_selector"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            if (sources.isEmpty()) {
                Text(
                    text = Strings.get(currentLang, "master_no_source"),
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sources, key = { it.asset.id }) { src ->
                        val isSel = selectedSource?.asset?.id == src.asset.id
                        val (lvlColor, lvlLabel) = when (src.versionLevel) {
                            AudioVersionLevel.ORIGINAL -> AccentGreen to Strings.get(currentLang, "version_level_original")
                            AudioVersionLevel.PROCESSED -> AccentCyan to Strings.get(currentLang, "version_level_processed")
                            AudioVersionLevel.MASTER -> AccentPurple to Strings.get(currentLang, "version_level_master")
                        }
                        Surface(
                            color = if (isSel) lvlColor.copy(alpha = 0.16f) else Color(0xFF131D31),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (isSel) lvlColor else MasterBorder),
                            modifier = Modifier
                                .widthIn(min = 170.dp, max = 240.dp)
                                .clickable { onSelectSource(src) }
                                .testTag("source_item_${src.asset.id}")
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(lvlLabel, color = lvlColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = src.asset.displayName,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${src.sampleRate / 1000f}kHz • ${src.bitDepth}b • ${if (src.channels == 1) "Mono" else "Stereo"}",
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

@Composable
fun MasteringPresetsAndChainCard(
    currentLang: AppLanguage,
    builtInPresets: List<MasteringPreset>,
    customPresets: List<MasteringPreset>,
    config: MasteringConfiguration,
    onApplyPreset: (MasteringPreset) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onUpdateConfig: ((MasteringConfiguration) -> MasteringConfiguration) -> Unit,
    onReset: () -> Unit
) {
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    Surface(
        color = MasterBgCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MasterBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
                    Text(
                        text = Strings.get(currentLang, "master_presets_title"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = config.bypassMastering,
                        onClick = { onUpdateConfig { it.copy(bypassMastering = !it.bypassMastering) } },
                        label = { Text(Strings.get(currentLang, "master_bypass"), fontSize = 11.sp) },
                        modifier = Modifier.testTag("btn_master_bypass")
                    )
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("btn_master_reset")
                    ) {
                        Text(Strings.get(currentLang, "master_reset"), color = AccentCyan, fontSize = 11.sp)
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(builtInPresets, key = { it.id }) { preset ->
                    val isSelected = config.presetId == preset.id
                    Surface(
                        color = if (isSelected) AccentCyan.copy(alpha = 0.16f) else Color(0xFF131D31),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isSelected) AccentCyan else MasterBorder),
                        modifier = Modifier
                            .widthIn(min = 145.dp, max = 200.dp)
                            .clickable { onApplyPreset(preset) }
                            .testTag("master_preset_${preset.id}")
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = Strings.get(currentLang, preset.titleKey),
                                color = if (isSelected) AccentCyan else Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = Strings.get(currentLang, preset.descriptionKey),
                                color = Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                items(customPresets, key = { it.id }) { custom ->
                    val isSelected = config.presetId == (custom.customName ?: custom.id)
                    Surface(
                        color = if (isSelected) AccentPurple.copy(alpha = 0.16f) else Color(0xFF131D31),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isSelected) AccentPurple else MasterBorder),
                        modifier = Modifier
                            .clickable { onApplyPreset(custom) }
                            .testTag("custom_master_preset_${custom.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = custom.customName ?: "Custom",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                            IconButton(
                                onClick = { onDeleteCustomPreset(custom.id) },
                                modifier = Modifier.size(20.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Delete preset", tint = Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showSaveDialog = true },
                border = BorderStroke(1.dp, AccentPurple.copy(alpha = 0.6f)),
                modifier = Modifier.testTag("btn_save_custom_master_preset")
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(Strings.get(currentLang, "master_save_preset"), color = Color.White, fontSize = 12.sp)
            }

            HorizontalDivider(color = MasterBorder)

            // Sliders
            LabeledSlider(
                label = "${Strings.get(currentLang, "master_gain_label")}: ${formatSignedDb(config.masterGainDb)}",
                value = config.masterGainDb,
                range = -12f..12f,
                enabled = !config.bypassMastering,
                onValueChange = { v -> onUpdateConfig { it.copy(masterGainDb = v) } }
            )
            LabeledSlider(
                label = "${Strings.get(currentLang, "master_warmth_label")}: ${formatSignedDb(config.warmthEqDb)}",
                value = config.warmthEqDb,
                range = -6f..6f,
                enabled = !config.bypassMastering,
                onValueChange = { v -> onUpdateConfig { it.copy(warmthEqDb = v) } }
            )
            LabeledSlider(
                label = "${Strings.get(currentLang, "master_clarity_label")}: ${formatSignedDb(config.clarityEqDb)}",
                value = config.clarityEqDb,
                range = -6f..6f,
                enabled = !config.bypassMastering,
                onValueChange = { v -> onUpdateConfig { it.copy(clarityEqDb = v) } }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Strings.get(currentLang, "master_glue_comp_label"), color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = config.gentleGlueCompressorEnabled && !config.bypassMastering,
                    onCheckedChange = { checked -> onUpdateConfig { it.copy(gentleGlueCompressorEnabled = checked) } },
                    enabled = !config.bypassMastering
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Strings.get(currentLang, "master_norm_label"), color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = config.normalizeEnabled && !config.bypassMastering,
                    onCheckedChange = { checked -> onUpdateConfig { it.copy(normalizeEnabled = checked) } },
                    enabled = !config.bypassMastering
                )
            }
            if (config.normalizeEnabled && !config.bypassMastering) {
                LabeledSlider(
                    label = "${Strings.get(currentLang, "master_target_rms_label")}: ${formatSignedDb(config.targetRmsDb)}",
                    value = config.targetRmsDb,
                    range = -24f..-12f,
                    enabled = true,
                    onValueChange = { v -> onUpdateConfig { it.copy(targetRmsDb = v) } }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Strings.get(currentLang, "master_limiter_label"), color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = config.limiterEnabled && !config.bypassMastering,
                    onCheckedChange = { checked -> onUpdateConfig { it.copy(limiterEnabled = checked) } },
                    enabled = !config.bypassMastering
                )
            }
            if (config.limiterEnabled && !config.bypassMastering) {
                LabeledSlider(
                    label = "${Strings.get(currentLang, "master_ceiling_label")}: ${formatSignedDb(config.limiterCeilingDb)}",
                    value = config.limiterCeilingDb,
                    range = -6.0f..-0.2f,
                    enabled = true,
                    onValueChange = { v -> onUpdateConfig { it.copy(limiterCeilingDb = v) } }
                )
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = MasterBgCard,
            title = { Text(Strings.get(currentLang, "master_save_preset"), color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { presetNameInput = it },
                    placeholder = { Text(Strings.get(currentLang, "master_preset_name_hint")) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = AccentCyan
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (presetNameInput.isNotBlank()) {
                            onSaveCustomPreset(presetNameInput.trim())
                            presetNameInput = ""
                            showSaveDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                ) {
                    Text("Save", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@Composable
fun MasteringAuditionAndMeterCard(
    currentLang: AppLanguage,
    uiState: MasteringUiState,
    onRenderPreview: () -> Unit,
    onSelectMode: (PlaybackPreviewMode) -> Unit,
    onTogglePlay: () -> Unit
) {
    Surface(
        color = MasterBgCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MasterBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Strings.get(currentLang, "master_ab_audition"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Button(
                    onClick = onRenderPreview,
                    enabled = !uiState.isRenderingPreview && uiState.selectedSource != null,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan.copy(alpha = 0.2f)),
                    border = BorderStroke(1.dp, AccentCyan),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("btn_render_master_preview")
                ) {
                    if (uiState.isRenderingPreview) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AccentCyan)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(Strings.get(currentLang, "master_rendering_preview"), color = AccentCyan, fontSize = 11.sp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(Strings.get(currentLang, "master_render_preview"), color = AccentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaybackPreviewMode.entries.forEach { mode ->
                    val label = when (mode) {
                        PlaybackPreviewMode.ORIGINAL -> Strings.get(currentLang, "master_ab_original")
                        PlaybackPreviewMode.PROCESSED -> Strings.get(currentLang, "master_ab_processed")
                        PlaybackPreviewMode.MASTER -> Strings.get(currentLang, "master_ab_master")
                    }
                    FilterChip(
                        selected = uiState.previewMode == mode,
                        onClick = { onSelectMode(mode) },
                        label = { Text(label, fontSize = 11.sp) },
                        modifier = Modifier.weight(1f).testTag("ab_mode_${mode.name.lowercase()}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onTogglePlay,
                    enabled = uiState.selectedSource != null,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                    modifier = Modifier.testTag("btn_ab_play_toggle")
                ) {
                    Icon(
                        imageVector = if (uiState.isPlayingPreview) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.Black
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (uiState.isPlayingPreview) Strings.get(currentLang, "export_history_stop") else Strings.get(currentLang, "export_history_play"),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }

                val posSec = uiState.previewPositionMs / 1000f
                val durSec = uiState.previewDurationMs / 1000f
                Text(
                    text = String.format("%.1fs / %.1fs", posSec, durSec),
                    color = Color(0xFFCBD5E1),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }

            val summary = uiState.previewSummary
            val srcAnal = summary?.sourceAnalysis ?: uiState.sourceAnalysis
            val mstAnal = summary?.masteredAnalysis

            if (srcAnal != null || mstAnal != null) {
                Surface(
                    color = Color(0xFF0A0F1D),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MasterBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(Strings.get(currentLang, "master_analysis_title"), color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        if (srcAnal != null) {
                            Text(
                                text = "${Strings.get(currentLang, "master_analysis_source")}: RMS ${String.format("%.1f", srcAnal.rmsDb)} dBFS | Peak ${String.format("%.1f", srcAnal.samplePeakDb)} dBFS | Clips: ${srcAnal.clippingSampleCount}",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (mstAnal != null) {
                            Text(
                                text = "${Strings.get(currentLang, "master_analysis_mastered")}: RMS ${String.format("%.1f", mstAnal.rmsDb)} dBFS | Peak ${String.format("%.1f", mstAnal.samplePeakDb)} dBFS | GR: ${String.format("%.1f", summary?.limiterMaxReductionDb ?: 0f)} dB",
                                color = AccentGreen,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Text(
                            text = Strings.get(currentLang, "master_analysis_note"),
                            color = Color(0xFF64748B),
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(label, color = if (enabled) Color.White else Color(0xFF64748B), fontSize = 12.sp)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = AccentCyan,
                activeTrackColor = AccentCyan
            )
        )
    }
}

private fun formatSignedDb(db: Float): String {
    val r = (db * 10f).roundToInt() / 10f
    return if (r > 0f) "+$r dB" else "$r dB"
}
