package com.alaminitbd.onecreatorsoft.ui.audio

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.AudioStudioState
import com.alaminitbd.onecreatorsoft.audio.dsp.AudioDspSettings
import com.alaminitbd.onecreatorsoft.audio.dsp.VoiceEnhancementPreset
import com.alaminitbd.onecreatorsoft.data.AudioProcessingRecordEntity
import com.alaminitbd.onecreatorsoft.data.CustomDspPresetEntity
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AudioEffectsPanel(
    currentLang: AppLanguage,
    state: AudioStudioState,
    audioAssets: List<MediaAssetEntity>,
    dspHistory: List<AudioProcessingRecordEntity>,
    customPresets: List<CustomDspPresetEntity>,
    onUpdateDspSettings: (AudioDspSettings) -> Unit,
    onApplyBuiltInPreset: (VoiceEnhancementPreset) -> Unit,
    onApplyCustomPreset: (CustomDspPresetEntity) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onToggleBypassAll: (Boolean) -> Unit,
    onResetDsp: () -> Unit,
    onSelectTargetAsset: (MediaAssetEntity) -> Unit,
    onAnalyzeTarget: () -> Unit,
    onCaptureNoiseProfile: () -> Unit,
    onProcessCopy: () -> Unit,
    onCancelProcessing: () -> Unit,
    onSetAbMode: (String) -> Unit,
    onToggleAbPlay: () -> Unit,
    onApplyProcessedToClip: () -> Unit,
    onLoadHistoryRecord: (AudioProcessingRecordEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings = state.dspSettings
    val selectableSources = audioAssets.filter { !it.metadata.contains("processedFromAssetId") }.ifEmpty { audioAssets }
    val activeTargetId = state.dspTargetAssetId ?: state.dspOriginalAssetId ?: selectableSources.firstOrNull()?.id

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF131D31))
            .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Bypass All / Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = Strings.get(currentLang, "dsp_suite_title"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = Strings.get(currentLang, "dsp_suite_subtitle"),
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = settings.globalBypass,
                    onClick = { onToggleBypassAll(!settings.globalBypass) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("dsp_bypass_all_button"),
                    label = { Text(Strings.get(currentLang, "dsp_bypass_all"), fontSize = 10.sp) }
                )
                OutlinedButton(
                    onClick = onResetDsp,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("dsp_reset_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Text(Strings.get(currentLang, "dsp_reset"), fontSize = 10.sp, color = Color(0xFF00E5FF))
                }
            }
        }

        // Target Audio Source Selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(Strings.get(currentLang, "dsp_target_clip"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF94A3B8))
            if (selectableSources.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF0F172A),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = Strings.get(currentLang, "dsp_no_audio_target"),
                        fontSize = 11.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(selectableSources, key = { it.id }) { asset ->
                        val isTarget = asset.id == activeTargetId
                        FilterChip(
                            selected = isTarget,
                            onClick = { onSelectTargetAsset(asset) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            leadingIcon = { Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = {
                                Text(
                                    text = "${asset.displayName} (${asset.duration / 1000}s)",
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }

        // Built-in & Custom Voice Enhancement Presets
        DspPresetSelectorCard(
            currentLang = currentLang,
            activePresetId = settings.presetId,
            customPresets = customPresets,
            onSelectBuiltIn = onApplyBuiltInPreset,
            onSelectCustom = onApplyCustomPreset,
            onSaveCustomPreset = onSaveCustomPreset,
            onDeleteCustomPreset = onDeleteCustomPreset
        )

        // Core Signal Chain Controls
        DspNoiseReductionCard(
            currentLang = currentLang,
            config = settings.noiseReduction,
            hasTargetAsset = selectableSources.isNotEmpty(),
            avgAttenuationDb = state.dspMetrics?.noiseReductionAvgAttenuationDb ?: 0f,
            onChange = { onUpdateDspSettings(settings.copy(presetId = "custom", noiseReduction = it)) },
            onCaptureNoiseProfile = onCaptureNoiseProfile
        )

        DspNoiseGateCard(
            currentLang = currentLang,
            config = settings.noiseGate,
            gateClosedPercent = state.dspMetrics?.gateClosedPercent ?: 0f,
            onChange = { onUpdateDspSettings(settings.copy(presetId = "custom", noiseGate = it)) }
        )

        DspParametricEqCard(
            currentLang = currentLang,
            config = settings.parametricEq,
            sampleRate = state.dspBeforeAnalysis?.sampleRate ?: state.activeSampleRate,
            onChange = { onUpdateDspSettings(settings.copy(presetId = "custom", parametricEq = it)) }
        )

        DspDynamicsAndDeEsserCard(
            currentLang = currentLang,
            compressor = settings.compressor,
            deEsser = settings.deEsser,
            limiter = settings.limiter,
            metrics = state.dspMetrics,
            onCompressorChange = { onUpdateDspSettings(settings.copy(presetId = "custom", compressor = it)) },
            onDeEsserChange = { onUpdateDspSettings(settings.copy(presetId = "custom", deEsser = it)) },
            onLimiterChange = { onUpdateDspSettings(settings.copy(presetId = "custom", limiter = it)) }
        )

        DspSpaceAndLoudnessCard(
            currentLang = currentLang,
            reverb = settings.reverb,
            echo = settings.echo,
            normalization = settings.normalization,
            beforeAnalysis = state.dspBeforeAnalysis,
            hasTargetAsset = selectableSources.isNotEmpty(),
            onReverbChange = { onUpdateDspSettings(settings.copy(presetId = "custom", reverb = it)) },
            onEchoChange = { onUpdateDspSettings(settings.copy(presetId = "custom", echo = it)) },
            onNormalizationChange = { onUpdateDspSettings(settings.copy(presetId = "custom", normalization = it)) },
            onAnalyzeClick = onAnalyzeTarget
        )

        // Non-Destructive Copy-on-Process Execution Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0A1120))
                .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.isDspProcessing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.dspStatusMessage.ifBlank { Strings.get(currentLang, "dsp_processing") },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E5FF),
                        modifier = Modifier.weight(1f)
                    )
                    Text("${(state.dspProgress * 100).roundToInt()}%", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(
                    progress = { state.dspProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                    color = Color(0xFF00E5FF),
                    trackColor = Color(0xFF1E293B)
                )
                OutlinedButton(
                    onClick = onCancelProcessing,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("dsp_cancel_button")
                ) {
                    Text(Strings.get(currentLang, "dsp_cancel"), color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onProcessCopy,
                    enabled = selectableSources.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("dsp_process_copy_button")
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = Color.Black)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "dsp_process_copy"), color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }

            if (state.dspStatusMessage.isNotBlank() && !state.isDspProcessing) {
                Text(state.dspStatusMessage, fontSize = 11.sp, color = Color(0xFF00E676))
            }
            if (state.dspErrorMessage.isNotBlank()) {
                Text(state.dspErrorMessage, fontSize = 11.sp, color = Color(0xFFFF5252))
            }
        }

        // Before / After Metrics + A / B Playback Comparison + Apply to Clip
        if (state.dspProcessedFileUri != null || state.dspBeforeAnalysis != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0F172A))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(Strings.get(currentLang, "dsp_ab_compare"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.abCompareMode == "original",
                        onClick = { onSetAbMode("original") },
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("ab_original_chip"),
                        label = { Text(Strings.get(currentLang, "dsp_ab_original"), fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = state.abCompareMode == "processed",
                        enabled = state.dspProcessedFileUri != null,
                        onClick = { onSetAbMode("processed") },
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("ab_processed_chip"),
                        label = { Text(Strings.get(currentLang, "dsp_ab_processed"), fontSize = 11.sp) }
                    )
                    IconButton(
                        onClick = onToggleAbPlay,
                        enabled = state.dspOriginalFileUri != null || state.dspProcessedFileUri != null,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF00E5FF))
                            .testTag("ab_play_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (state.isAbPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = "Play A/B Comparison",
                            tint = Color.Black
                        )
                    }
                }

                val before = state.dspBeforeAnalysis
                val after = state.dspAfterAnalysis
                val metrics = state.dspMetrics
                if (before != null && after != null) {
                    Text(
                        text = "Before -> RMS ${"%.1f".format(before.rmsDb)} dBFS | Peak ${"%.1f".format(before.samplePeakDb)} dBFS\n" +
                            "After  -> RMS ${"%.1f".format(after.rmsDb)} dBFS | Peak ${"%.1f".format(after.samplePeakDb)} dBFS | Clipping Clamped: ${metrics?.outputClippedSamplesClamped ?: 0}",
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8)
                    )
                }

                if (state.dspProcessedAssetId != null) {
                    Button(
                        onClick = {
                            onApplyProcessedToClip()
                            Toast.makeText(context, Strings.get(currentLang, "dsp_applied_to_clip_toast"), Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("apply_processed_clip_button")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.Black)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(Strings.get(currentLang, "dsp_apply_to_clip"), color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Processing Version History
        if (dspHistory.isNotEmpty()) {
            val timeFmt = SimpleDateFormat("MMM d HH:mm", Locale.getDefault())
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0F172A))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(Strings.get(currentLang, "dsp_processing_history"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                dspHistory.take(5).forEach { record ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E293B).copy(alpha = 0.6f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Preset: ${record.presetId}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = timeFmt.format(Date(record.createdAt)),
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        TextButton(onClick = { onLoadHistoryRecord(record) }) {
                            Text(Strings.get(currentLang, "dsp_load_version"), fontSize = 11.sp, color = Color(0xFF00E5FF))
                        }
                    }
                }
            }
        }
    }
}
