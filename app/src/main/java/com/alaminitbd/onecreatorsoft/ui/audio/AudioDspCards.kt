package com.alaminitbd.onecreatorsoft.ui.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.dsp.*
import com.alaminitbd.onecreatorsoft.data.CustomDspPresetEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private val StudioCardBg = Color(0xFF0F172A)
private val StudioCardBorder = Color(0xFF1E293B)
private val StudioCyan = Color(0xFF00E5FF)
private val StudioGreen = Color(0xFF00E676)
private val StudioAmber = Color(0xFFFFAB00)
private val StudioMutedText = Color(0xFF94A3B8)

@Composable
internal fun DspSectionContainer(
    title: String,
    subtitle: String? = null,
    enabled: Boolean? = null,
    onEnabledChange: ((Boolean) -> Unit)? = null,
    switchTestTag: String? = null,
    expandedDefault: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(expandedDefault) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StudioCardBg)
            .border(1.dp, StudioCardBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = StudioMutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (enabled != null && onEnabledChange != null) {
                    Switch(
                        checked = enabled,
                        onCheckedChange = onEnabledChange,
                        modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = StudioCyan,
                            checkedTrackColor = Color(0xFF0C4A6E)
                        )
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = StudioMutedText
                )
            }
        }
        if (expanded) {
            HorizontalDivider(color = StudioCardBorder)
            content()
        }
    }
}

@Composable
internal fun DspLabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    accentColor: Color = StudioCyan,
    testTagName: String? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 11.sp, color = StudioMutedText)
            Text(valueText, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accentColor)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = if (testTagName != null) Modifier.testTag(testTagName) else Modifier,
            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
        )
    }
}

@Composable
fun DspPresetSelectorCard(
    currentLang: AppLanguage,
    activePresetId: String,
    customPresets: List<CustomDspPresetEntity>,
    onSelectBuiltIn: (VoiceEnhancementPreset) -> Unit,
    onSelectCustom: (CustomDspPresetEntity) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit
) {
    val builtInPresets = remember { VoiceEnhancementPreset.getBuiltInPresets() }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StudioCardBg)
            .border(1.dp, StudioCardBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Strings.get(currentLang, "dsp_presets_title"),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            TextButton(
                onClick = { showSaveDialog = true },
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("save_custom_dsp_preset_button")
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(Strings.get(currentLang, "dsp_save_custom_preset"), fontSize = 11.sp, color = StudioCyan)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(builtInPresets, key = { it.id }) { preset ->
                val isSelected = activePresetId == preset.id
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) StudioCyan else Color(0xFF1E293B),
                    border = BorderStroke(1.dp, if (isSelected) StudioCyan else Color(0xFF334155)),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("dsp_preset_${preset.id}")
                        .clickable { onSelectBuiltIn(preset) }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = Strings.get(currentLang, preset.titleKey),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) Color.Black else Color.White
                        )
                        Text(
                            text = Strings.get(currentLang, preset.descriptionKey),
                            fontSize = 9.sp,
                            color = if (isSelected) Color(0xFF0F172A) else StudioMutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (customPresets.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(customPresets, key = { it.id }) { custom ->
                    val isSelected = activePresetId == custom.name
                    InputChip(
                        selected = isSelected,
                        onClick = { onSelectCustom(custom) },
                        label = { Text(custom.name, fontSize = 11.sp) },
                        trailingIcon = {
                            IconButton(
                                onClick = { onDeleteCustomPreset(custom.id) },
                                modifier = Modifier.size(20.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Delete Preset", tint = StudioMutedText, modifier = Modifier.size(14.dp))
                            }
                        }
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = Color(0xFF131D31),
            title = { Text(Strings.get(currentLang, "dsp_save_custom_preset"), color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { presetNameInput = it },
                    placeholder = { Text(Strings.get(currentLang, "dsp_preset_name_hint")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_preset_name_input")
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
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCyan)
                ) {
                    Text(Strings.get(currentLang, "save"), color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text(Strings.get(currentLang, "cancel"), color = StudioMutedText)
                }
            }
        )
    }
}

@Composable
fun DspNoiseReductionCard(
    currentLang: AppLanguage,
    config: NoiseReductionConfig,
    hasTargetAsset: Boolean,
    avgAttenuationDb: Float,
    onChange: (NoiseReductionConfig) -> Unit,
    onCaptureNoiseProfile: () -> Unit
) {
    DspSectionContainer(
        title = Strings.get(currentLang, "dsp_noise_reduction"),
        subtitle = buildString {
            append(if (config.noiseProfileMagnitude.isNotEmpty()) Strings.get(currentLang, "dsp_profile_captured") else "Conservative Adaptive")
            if (avgAttenuationDb > 0.05f) append(" • Avg -${avgAttenuationDb.roundToInt()} dB")
        },
        enabled = config.enabled,
        onEnabledChange = { onChange(config.copy(enabled = it)) },
        switchTestTag = "dsp_nr_switch"
    ) {
        // Mode chips: Conservative Adaptive vs Captured Noise Profile
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = config.mode == NoiseReductionMode.CONSERVATIVE_ADAPTIVE,
                onClick = { onChange(config.copy(mode = NoiseReductionMode.CONSERVATIVE_ADAPTIVE)) },
                label = { Text("Adaptive", fontSize = 11.sp) }
            )
            FilterChip(
                selected = config.mode == NoiseReductionMode.NOISE_PROFILE,
                onClick = { onChange(config.copy(mode = NoiseReductionMode.NOISE_PROFILE)) },
                label = { Text("Profile (${config.noiseProfileMagnitude.size} bins)", fontSize = 11.sp) }
            )
        }

        // Intensity preset pills
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                Triple("conservative", "Conservative", 0.30f),
                Triple("balanced", "Balanced", 0.55f),
                Triple("stronger", "Stronger", 0.80f)
            ).forEach { (id, label, amt) ->
                FilterChip(
                    selected = config.profilePreset == id,
                    onClick = { onChange(config.copy(profilePreset = id, amount = amt, enabled = true)) },
                    label = { Text(label, fontSize = 11.sp) }
                )
            }
        }

        DspLabeledSlider(
            label = "Reduction Strength",
            valueText = "${(config.amount * 100).roundToInt()}%",
            value = config.amount,
            valueRange = 0f..1f,
            onValueChange = { onChange(config.copy(amount = it)) },
            testTagName = "dsp_nr_amount_slider"
        )

        OutlinedButton(
            onClick = onCaptureNoiseProfile,
            enabled = hasTargetAsset,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("capture_noise_profile_button"),
            border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.5f))
        ) {
            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(Strings.get(currentLang, "dsp_capture_noise_profile"), fontSize = 11.sp, color = StudioCyan)
        }

        if (config.noiseProfileMagnitude.isNotEmpty()) {
            Text(
                text = "Profile floor: ${"%.1f".format(config.profileRmsDb)} dBFS • ${config.profileDurationMs} ms @ ${config.profileSampleRate} Hz",
                fontSize = 10.sp,
                color = StudioGreen
            )
        }
        Text(
            text = Strings.get(currentLang, "dsp_adaptive_caveat"),
            fontSize = 10.sp,
            color = StudioMutedText
        )
    }
}

@Composable
fun DspNoiseGateCard(
    currentLang: AppLanguage,
    config: NoiseGateConfig,
    gateClosedPercent: Float,
    onChange: (NoiseGateConfig) -> Unit
) {
    DspSectionContainer(
        title = Strings.get(currentLang, "dsp_noise_gate"),
        subtitle = "Threshold ${config.thresholdDb.roundToInt()} dB • Closed ${gateClosedPercent.roundToInt()}%",
        enabled = config.enabled,
        onEnabledChange = { onChange(config.copy(enabled = it)) },
        switchTestTag = "dsp_gate_switch"
    ) {
        DspLabeledSlider(
            label = "Gate Threshold",
            valueText = "${config.thresholdDb.roundToInt()} dBFS",
            value = config.thresholdDb,
            valueRange = -70f..-20f,
            onValueChange = { onChange(config.copy(thresholdDb = it)) }
        )
        DspLabeledSlider(
            label = "Attenuation Range",
            valueText = "${config.rangeDb.roundToInt()} dB",
            value = config.rangeDb,
            valueRange = -60f..-10f,
            onValueChange = { onChange(config.copy(rangeDb = it)) }
        )
        DspLabeledSlider(
            label = "Hold Time",
            valueText = "${config.holdMs.roundToInt()} ms",
            value = config.holdMs,
            valueRange = 20f..300f,
            onValueChange = { onChange(config.copy(holdMs = it)) }
        )
        DspLabeledSlider(
            label = "Release Time",
            valueText = "${config.releaseMs.roundToInt()} ms",
            value = config.releaseMs,
            valueRange = 40f..500f,
            onValueChange = { onChange(config.copy(releaseMs = it)) }
        )
    }
}

@Composable
fun DspParametricEqCard(
    currentLang: AppLanguage,
    config: ParametricEqConfig,
    sampleRate: Int,
    onChange: (ParametricEqConfig) -> Unit
) {
    var selectedBandIndex by remember { mutableIntStateOf(0) }
    val safeIndex = selectedBandIndex.coerceIn(0, (config.bands.size - 1).coerceAtLeast(0))
    val activeBand = config.bands.getOrNull(safeIndex)

    DspSectionContainer(
        title = Strings.get(currentLang, "dsp_parametric_eq"),
        subtitle = "${config.bands.count { it.enabled }} active bands @ ${sampleRate / 1000} kHz",
        enabled = config.enabled,
        onEnabledChange = { onChange(config.copy(enabled = it)) },
        switchTestTag = "dsp_eq_switch",
        expandedDefault = true
    ) {
        // Analytical Biquad Magnitude Curve Canvas (20 Hz -> 18 kHz, -18 dB -> +18 dB)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF070D19))
                .border(1.dp, StudioCardBorder, RoundedCornerShape(10.dp))
                .padding(8.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val zeroY = h * 0.5f

                // Grid lines: 0dB, +9dB, -9dB, and log decade markers
                drawLine(Color(0xFF334155), Offset(0f, zeroY), Offset(w, zeroY), strokeWidth = 1.5f)
                drawLine(Color(0xFF1E293B), Offset(0f, h * 0.25f), Offset(w, h * 0.25f), strokeWidth = 1f)
                drawLine(Color(0xFF1E293B), Offset(0f, h * 0.75f), Offset(w, h * 0.75f), strokeWidth = 1f)

                val minLog = ln(20f)
                val maxLog = ln(18000f)
                listOf(100f, 500f, 1000f, 5000f, 10000f).forEach { markHz ->
                    val normX = (ln(markHz) - minLog) / (maxLog - minLog)
                    val x = normX * w
                    drawLine(Color(0xFF1E293B), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                }

                // Combined magnitude response curve
                val steps = 72
                val path = Path()
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val freq = kotlin.math.exp(minLog + t * (maxLog - minLog))
                    val db = if (config.enabled) {
                        ParametricEqualizerProcessor.computeCombinedResponseDb(config.bands, freq, sampleRate)
                    } else 0f
                    val y = (zeroY - (db / 18f) * (h * 0.45f)).coerceIn(2f, h - 2f)
                    val x = t * w
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(listOf(StudioCyan, StudioGreen)),
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                )

                // Band center markers
                config.bands.forEachIndexed { idx, band ->
                    val bx = (((ln(band.frequencyHz.coerceIn(20f, 18000f)) - minLog) / (maxLog - minLog)) * w).coerceIn(4f, w - 4f)
                    val bDb = if (band.type == BiquadFilterType.HIGH_PASS) -3f else band.gainDb
                    val by = (zeroY - (bDb / 18f) * (h * 0.45f)).coerceIn(6f, h - 6f)
                    drawCircle(
                        color = if (idx == safeIndex) StudioAmber else StudioCyan,
                        radius = if (idx == safeIndex) 6.5f else 4f,
                        center = Offset(bx, by)
                    )
                }
            }
        }

        // Band selector row
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(config.bands.size) { index ->
                val band = config.bands[index]
                val isSel = index == safeIndex
                FilterChip(
                    selected = isSel,
                    onClick = { selectedBandIndex = index },
                    label = {
                        Text("${band.label} (${band.frequencyHz.roundToInt()}Hz)", fontSize = 10.sp)
                    }
                )
            }
        }

        if (activeBand != null) {
            DspLabeledSlider(
                label = "${activeBand.label} Frequency",
                valueText = "${activeBand.frequencyHz.roundToInt()} Hz",
                value = activeBand.frequencyHz,
                valueRange = when (activeBand.type) {
                    BiquadFilterType.HIGH_PASS -> 40f..200f
                    BiquadFilterType.LOW_SHELF -> 60f..300f
                    BiquadFilterType.HIGH_SHELF -> 4000f..14000f
                    else -> 120f..8000f
                },
                onValueChange = { newFreq ->
                    val updated = config.bands.mapIndexed { idx, b ->
                        if (idx == safeIndex) b.copy(frequencyHz = newFreq) else b
                    }
                    onChange(config.copy(bands = updated, enabled = true))
                }
            )

            if (activeBand.type != BiquadFilterType.HIGH_PASS && activeBand.type != BiquadFilterType.LOW_PASS) {
                DspLabeledSlider(
                    label = "${activeBand.label} Gain",
                    valueText = "${if (activeBand.gainDb >= 0) "+" else ""}${"%.1f".format(activeBand.gainDb)} dB",
                    value = activeBand.gainDb,
                    valueRange = -12f..12f,
                    onValueChange = { newGain ->
                        val updated = config.bands.mapIndexed { idx, b ->
                            if (idx == safeIndex) b.copy(gainDb = newGain) else b
                        }
                        onChange(config.copy(bands = updated, enabled = true))
                    },
                    testTagName = "dsp_eq_gain_slider"
                )
            }
        }
    }
}

@Composable
fun DspDynamicsAndDeEsserCard(
    currentLang: AppLanguage,
    compressor: CompressorConfig,
    deEsser: DeEsserConfig,
    limiter: LimiterConfig,
    metrics: DspProcessingMetrics?,
    onCompressorChange: (CompressorConfig) -> Unit,
    onDeEsserChange: (DeEsserConfig) -> Unit,
    onLimiterChange: (LimiterConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Compressor
        DspSectionContainer(
            title = Strings.get(currentLang, "dsp_compressor"),
            subtitle = buildString {
                append("Thresh ${compressor.thresholdDb.roundToInt()} dB • Ratio ${"%.1f".format(compressor.ratio)}:1")
                if (metrics != null && metrics.compressorMaxGainReductionDb > 0.05f) {
                    append(" • Max GR -${"%.1f".format(metrics.compressorMaxGainReductionDb)} dB")
                }
            },
            enabled = compressor.enabled,
            onEnabledChange = { onCompressorChange(compressor.copy(enabled = it)) },
            switchTestTag = "dsp_comp_switch"
        ) {
            DspLabeledSlider(
                label = "Threshold",
                valueText = "${compressor.thresholdDb.roundToInt()} dBFS",
                value = compressor.thresholdDb,
                valueRange = -40f..-2f,
                onValueChange = { onCompressorChange(compressor.copy(thresholdDb = it)) }
            )
            DspLabeledSlider(
                label = "Ratio",
                valueText = "${"%.1f".format(compressor.ratio)} : 1",
                value = compressor.ratio,
                valueRange = 1.2f..10.0f,
                onValueChange = { onCompressorChange(compressor.copy(ratio = it)) }
            )
            DspLabeledSlider(
                label = "Makeup Gain",
                valueText = "+${"%.1f".format(compressor.makeupGainDb)} dB",
                value = compressor.makeupGainDb,
                valueRange = 0f..12f,
                onValueChange = { onCompressorChange(compressor.copy(makeupGainDb = it)) }
            )
        }

        // De-Esser
        DspSectionContainer(
            title = Strings.get(currentLang, "dsp_de_esser"),
            subtitle = buildString {
                append("${deEsser.frequencyHz.roundToInt()} Hz • Max -${"%.1f".format(deEsser.reductionDb)} dB")
                if (metrics != null && metrics.deEsserMaxReductionDb > 0.05f) {
                    append(" • Peak cut -${"%.1f".format(metrics.deEsserMaxReductionDb)} dB")
                }
            },
            enabled = deEsser.enabled,
            onEnabledChange = { onDeEsserChange(deEsser.copy(enabled = it)) },
            switchTestTag = "dsp_deesser_switch"
        ) {
            DspLabeledSlider(
                label = "Sibilance Center Frequency",
                valueText = "${deEsser.frequencyHz.roundToInt()} Hz",
                value = deEsser.frequencyHz,
                valueRange = 4000f..9000f,
                onValueChange = { onDeEsserChange(deEsser.copy(frequencyHz = it)) }
            )
            DspLabeledSlider(
                label = "Sidechain Threshold",
                valueText = "${deEsser.thresholdDb.roundToInt()} dBFS",
                value = deEsser.thresholdDb,
                valueRange = -40f..-8f,
                onValueChange = { onDeEsserChange(deEsser.copy(thresholdDb = it)) }
            )
            DspLabeledSlider(
                label = "Max Sibilance Reduction",
                valueText = "-${"%.1f".format(deEsser.reductionDb)} dB",
                value = deEsser.reductionDb,
                valueRange = 1f..12f,
                onValueChange = { onDeEsserChange(deEsser.copy(reductionDb = it)) }
            )
        }

        // Limiter
        DspSectionContainer(
            title = Strings.get(currentLang, "dsp_limiter"),
            subtitle = "Ceiling ${"%.1f".format(limiter.ceilingDb)} dBFS (Sample-Peak Guard)",
            enabled = limiter.enabled,
            onEnabledChange = { onLimiterChange(limiter.copy(enabled = it)) },
            switchTestTag = "dsp_limiter_switch"
        ) {
            DspLabeledSlider(
                label = "Sample-Peak Output Ceiling",
                valueText = "${"%.1f".format(limiter.ceilingDb)} dBFS",
                value = limiter.ceilingDb,
                valueRange = -6.0f..-0.1f,
                onValueChange = { onLimiterChange(limiter.copy(ceilingDb = it)) }
            )
            Text(
                text = "Enforces strict digital sample-peak ceiling (${"%.1f".format(limiter.ceilingDb)} dBFS); not an oversampled ITU true-peak meter.",
                fontSize = 10.sp,
                color = StudioMutedText
            )
        }
    }
}

@Composable
fun DspSpaceAndLoudnessCard(
    currentLang: AppLanguage,
    reverb: ReverbConfig,
    echo: EchoConfig,
    normalization: NormalizationConfig,
    beforeAnalysis: LoudnessAnalysisResult?,
    hasTargetAsset: Boolean,
    onReverbChange: (ReverbConfig) -> Unit,
    onEchoChange: (EchoConfig) -> Unit,
    onNormalizationChange: (NormalizationConfig) -> Unit,
    onAnalyzeClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Studio Reverb
        DspSectionContainer(
            title = Strings.get(currentLang, "dsp_reverb"),
            subtitle = "Schroeder-Moorer • Mix ${(reverb.wetMix * 100).roundToInt()}%",
            enabled = reverb.enabled,
            onEnabledChange = { onReverbChange(reverb.copy(enabled = it)) },
            switchTestTag = "dsp_reverb_switch"
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("small_room" to "Room", "studio" to "Studio", "large_room" to "Hall").forEach { (id, label) ->
                    FilterChip(
                        selected = reverb.enabled && reverb.presetId == id,
                        onClick = {
                            val updated = when (id) {
                                "small_room" -> reverb.copy(enabled = true, presetId = id, roomSize = 0.28f, decay = 0.28f, wetMix = 0.16f)
                                "large_room" -> reverb.copy(enabled = true, presetId = id, roomSize = 0.72f, decay = 0.52f, wetMix = 0.28f)
                                else -> reverb.copy(enabled = true, presetId = "studio", roomSize = 0.44f, decay = 0.36f, wetMix = 0.22f)
                            }
                            onReverbChange(updated)
                        },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
            DspLabeledSlider(
                label = "Wet Mix",
                valueText = "${(reverb.wetMix * 100).roundToInt()}%",
                value = reverb.wetMix,
                valueRange = 0.05f..0.55f,
                onValueChange = { onReverbChange(reverb.copy(wetMix = it, enabled = true)) }
            )
            DspLabeledSlider(
                label = "Room Decay",
                valueText = "${(reverb.decay * 100).roundToInt()}%",
                value = reverb.decay,
                valueRange = 0.1f..0.8f,
                onValueChange = { onReverbChange(reverb.copy(decay = it, enabled = true)) }
            )
        }

        // Echo / Delay
        DspSectionContainer(
            title = Strings.get(currentLang, "dsp_echo"),
            subtitle = "${echo.delayMs.roundToInt()} ms • Feedback ${(echo.feedback * 100).roundToInt()}%",
            enabled = echo.enabled,
            onEnabledChange = { onEchoChange(echo.copy(enabled = it)) },
            switchTestTag = "dsp_echo_switch"
        ) {
            DspLabeledSlider(
                label = "Delay Time",
                valueText = "${echo.delayMs.roundToInt()} ms",
                value = echo.delayMs,
                valueRange = 60f..600f,
                onValueChange = { onEchoChange(echo.copy(delayMs = it, enabled = true)) }
            )
            DspLabeledSlider(
                label = "Feedback (Stable <= 75%)",
                valueText = "${(echo.feedback * 100).roundToInt()}%",
                value = echo.feedback,
                valueRange = 0.05f..0.70f,
                onValueChange = { onEchoChange(echo.copy(feedback = it, enabled = true)) }
            )
            DspLabeledSlider(
                label = "Wet Mix",
                valueText = "${(echo.wetMix * 100).roundToInt()}%",
                value = echo.wetMix,
                valueRange = 0.05f..0.50f,
                onValueChange = { onEchoChange(echo.copy(wetMix = it, enabled = true)) }
            )
        }

        // Loudness & Peak-Safe RMS Normalization
        DspSectionContainer(
            title = Strings.get(currentLang, "dsp_loudness_normalize"),
            subtitle = "Target ${normalization.targetRmsDb.roundToInt()} dBFS RMS • Ceiling ${"%.1f".format(normalization.peakCeilingDb)} dBFS",
            enabled = normalization.enabled,
            onEnabledChange = { onNormalizationChange(normalization.copy(enabled = it)) },
            switchTestTag = "dsp_norm_switch"
        ) {
            OutlinedButton(
                onClick = onAnalyzeClick,
                enabled = hasTargetAsset,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("analyze_audio_level_button"),
                border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.5f))
            ) {
                Icon(Icons.Default.Analytics, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(Strings.get(currentLang, "dsp_analyze_level"), fontSize = 11.sp, color = StudioCyan)
            }

            if (beforeAnalysis != null && beforeAnalysis.totalFrames > 0L) {
                Text(
                    text = "Source RMS: ${"%.1f".format(beforeAnalysis.rmsDb)} dBFS | Peak: ${"%.1f".format(beforeAnalysis.samplePeakDb)} dBFS | Crest: ${"%.1f".format(beforeAnalysis.crestFactorDb)} dB | Clipped: ${beforeAnalysis.clippingSampleCount} | Silence segments: ${beforeAnalysis.silenceRegionsCount}",
                    fontSize = 10.sp,
                    color = StudioGreen
                )
            }

            DspLabeledSlider(
                label = "Target RMS Loudness",
                valueText = "${"%.1f".format(normalization.targetRmsDb)} dBFS",
                value = normalization.targetRmsDb,
                valueRange = -24f..-12f,
                onValueChange = { onNormalizationChange(normalization.copy(targetRmsDb = it, enabled = true)) }
            )
            DspLabeledSlider(
                label = "Peak-Safe Normalization Ceiling",
                valueText = "${"%.1f".format(normalization.peakCeilingDb)} dBFS",
                value = normalization.peakCeilingDb,
                valueRange = -3.0f..-0.5f,
                onValueChange = { onNormalizationChange(normalization.copy(peakCeilingDb = it, enabled = true)) }
            )
            Text(
                text = "RMS-based peak-safe normalization (measured from 16-bit PCM RMS & Sample Peak, not ITU-R BS.1770 LUFS).",
                fontSize = 10.sp,
                color = StudioMutedText
            )
        }
    }
}
