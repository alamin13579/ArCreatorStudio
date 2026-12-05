package com.alaminitbd.onecreatorsoft.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.toolbox.BarcodeEngine
import com.alaminitbd.onecreatorsoft.ui.toolbox.StudioBarcodeFormat
import kotlin.math.roundToInt

private val STUDIO_COLOR_PALETTE: List<Long> = listOf(
    0xFFFFFFFF, 0xFF0F172A, 0xFF000000, 0xFFEF4444,
    0xFFF59E0B, 0xFFFACC15, 0xFF10B981, 0xFF00E5FF,
    0xFF38BDF8, 0xFF2563EB, 0xFFA855F7, 0xFFEC4899,
    0x00000000
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesignLayerInspectorSheet(
    currentLang: AppLanguage,
    viewModel: DesignStudioViewModel,
    onDismiss: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val doc = uiState.document
    val activeTab = uiState.activeInspectorTab ?: ActiveInspectorTab.INSPECTOR
    val selectedLayer = doc.layers.firstOrNull { it.id == uiState.selectedLayerId }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D31),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActiveInspectorTab.entries.forEach { tab ->
                    val labelKey = when (tab) {
                        ActiveInspectorTab.INSPECTOR -> "design_edit_layer"
                        ActiveInspectorTab.LAYERS -> "design_tool_layers"
                        ActiveInspectorTab.BACKGROUND -> "design_tool_bg"
                        ActiveInspectorTab.GUIDES -> "design_tool_guides"
                    }
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { viewModel.setInspectorTab(tab) },
                        label = { Text(Strings.get(currentLang, labelKey)) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeTab) {
                    ActiveInspectorTab.LAYERS -> {
                        if (doc.layers.isEmpty()) {
                            Text(
                                text = Strings.get(currentLang, "design_no_layers_empty"),
                                color = Color(0xFF94A3B8),
                                fontSize = 13.sp
                            )
                        } else {
                            doc.layers.asReversed().forEach { layer ->
                                val isSel = layer.id == uiState.selectedLayerId
                                Surface(
                                    color = if (isSel) Color(0xFF1E293B) else Color(0xFF0F172A),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (isSel) Color(0xFF38BDF8) else Color(0xFF23304B)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.selectLayer(layer.id) }
                                        .testTag("design_layer_row_${layer.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(layer.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text(
                                                when (layer) {
                                                    is DesignLayer.TextLayer -> "Text: ${layer.text.take(24)}"
                                                    is DesignLayer.ShapeLayer -> "Shape: ${layer.shape.name}"
                                                    is DesignLayer.ImageLayer -> if (layer.isVideoFrame) "Video Frame" else "Image"
                                                    is DesignLayer.BarcodeLayer -> "${layer.formatName}: ${layer.payload.take(18)}"
                                                },
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                        }
                                        IconButton(onClick = { viewModel.moveLayerUp(layer.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", tint = Color(0xFFCBD5E1))
                                        }
                                        IconButton(onClick = { viewModel.moveLayerDown(layer.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", tint = Color(0xFFCBD5E1))
                                        }
                                        IconButton(onClick = { viewModel.toggleLayerVisibility(layer.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(
                                                if (layer.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                                contentDescription = "Visibility",
                                                tint = if (layer.isVisible) Color(0xFF38BDF8) else Color(0xFF64748B)
                                            )
                                        }
                                        IconButton(onClick = { viewModel.toggleLayerLock(layer.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(
                                                if (layer.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                                contentDescription = "Lock",
                                                tint = if (layer.isLocked) Color(0xFFF59E0B) else Color(0xFF64748B)
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteLayer(layer.id) },
                                            enabled = !layer.isLocked,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = Strings.get(currentLang, "delete"), tint = if (layer.isLocked) Color(0xFF475569) else Color(0xFFEF4444))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ActiveInspectorTab.INSPECTOR -> {
                        if (selectedLayer == null) {
                            Text(Strings.get(currentLang, "design_select_layer_prompt"), color = Color(0xFF94A3B8), fontSize = 13.sp)
                        } else if (selectedLayer.isLocked) {
                            Surface(
                                color = Color(0x33F59E0B),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(Strings.get(currentLang, "design_layer_locked_note"), color = Color(0xFFFCD34D), fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { viewModel.toggleLayerLock(selectedLayer.id) }) {
                                        Text(Strings.get(currentLang, "design_unlock_action"), color = Color.White)
                                    }
                                }
                            }
                        } else {
                            when (selectedLayer) {
                                is DesignLayer.TextLayer -> TextInspectorSection(currentLang, selectedLayer, viewModel)
                                is DesignLayer.ShapeLayer -> ShapeInspectorSection(currentLang, selectedLayer, viewModel)
                                is DesignLayer.ImageLayer -> ImageInspectorSection(currentLang, selectedLayer, viewModel)
                                is DesignLayer.BarcodeLayer -> BarcodeInspectorSection(currentLang, selectedLayer, viewModel)
                            }

                            HorizontalDivider(color = Color(0xFF1E293B))
                            LabeledSlider(
                                label = Strings.get(currentLang, "design_width_label"),
                                valueText = "${(selectedLayer.widthNorm * 100).roundToInt()}%",
                                value = selectedLayer.widthNorm,
                                range = 0.08f..1.35f,
                                onChange = { viewModel.setSelectedLayerGeometry(widthNorm = it) }
                            )
                            LabeledSlider(
                                label = Strings.get(currentLang, "design_height_label"),
                                valueText = "${(selectedLayer.heightNorm * 100).roundToInt()}%",
                                value = selectedLayer.heightNorm,
                                range = 0.06f..1.35f,
                                onChange = { viewModel.setSelectedLayerGeometry(heightNorm = it) }
                            )
                            LabeledSlider(
                                label = Strings.get(currentLang, "design_rotation_label"),
                                valueText = "${selectedLayer.rotationDeg.roundToInt()}°",
                                value = selectedLayer.rotationDeg,
                                range = -180f..180f,
                                onChange = { viewModel.setSelectedLayerGeometry(rotationDeg = it) }
                            )
                            LabeledSlider(
                                label = Strings.get(currentLang, "design_opacity_label"),
                                valueText = "${(selectedLayer.opacity * 100).roundToInt()}%",
                                value = selectedLayer.opacity,
                                range = 0.05f..1f,
                                onChange = { viewModel.setSelectedLayerGeometry(opacity = it) }
                            )
                        }
                    }

                    ActiveInspectorTab.BACKGROUND -> {
                        val bg = doc.background
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DesignBackgroundType.entries.forEach { bgType ->
                                FilterChip(
                                    selected = bg.type == bgType,
                                    onClick = { viewModel.updateBackground(bg.copy(type = bgType)) },
                                    label = { Text(bgType.name.replace('_', ' ')) }
                                )
                            }
                        }
                        if (bg.type != DesignBackgroundType.TRANSPARENT) {
                            ColorSwatchRow(
                                label = Strings.get(currentLang, "design_primary_color"),
                                selectedColor = bg.primaryColorArgb,
                                allowTransparent = false,
                                onSelect = { viewModel.updateBackground(bg.copy(primaryColorArgb = it)) }
                            )
                            if (bg.type != DesignBackgroundType.SOLID) {
                                ColorSwatchRow(
                                    label = Strings.get(currentLang, "design_secondary_color"),
                                    selectedColor = bg.secondaryColorArgb,
                                    allowTransparent = false,
                                    onSelect = { viewModel.updateBackground(bg.copy(secondaryColorArgb = it)) }
                                )
                            }
                            if (bg.type == DesignBackgroundType.LINEAR_GRADIENT) {
                                LabeledSlider(
                                    label = Strings.get(currentLang, "design_gradient_angle"),
                                    valueText = "${bg.gradientAngleDeg.roundToInt()}°",
                                    value = bg.gradientAngleDeg,
                                    range = 0f..360f,
                                    onChange = { viewModel.updateBackground(bg.copy(gradientAngleDeg = it)) }
                                )
                            }
                        } else {
                            Text(
                                text = Strings.get(currentLang, "design_transparent_bg_hint"),
                                color = Color(0xFF00E5FF),
                                fontSize = 12.sp
                            )
                        }
                    }

                    ActiveInspectorTab.GUIDES -> {
                        val guides = uiState.guides
                        GuideSwitchRow(
                            label = Strings.get(currentLang, "design_guide_thirds"),
                            checked = guides.showRuleOfThirds,
                            onCheckedChange = { v -> viewModel.updateGuideOptions { it.copy(showRuleOfThirds = v) } }
                        )
                        GuideSwitchRow(
                            label = Strings.get(currentLang, "design_guide_safe_area"),
                            checked = guides.showSafeArea,
                            onCheckedChange = { v -> viewModel.updateGuideOptions { it.copy(showSafeArea = v) } }
                        )
                        GuideSwitchRow(
                            label = Strings.get(currentLang, "design_guide_center"),
                            checked = guides.showCenterGuides,
                            onCheckedChange = { v -> viewModel.updateGuideOptions { it.copy(showCenterGuides = v) } }
                        )
                        GuideSwitchRow(
                            label = Strings.get(currentLang, "design_guide_snap"),
                            checked = guides.snapToCenter,
                            onCheckedChange = { v -> viewModel.updateGuideOptions { it.copy(snapToCenter = v) } }
                        )
                        if (doc.mode == DesignStudioMode.PRINT) {
                            GuideSwitchRow(
                                label = Strings.get(currentLang, "design_guide_print_bleed"),
                                checked = guides.showPrintGuides,
                                onCheckedChange = { v -> viewModel.updateGuideOptions { it.copy(showPrintGuides = v) } }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TextInspectorSection(
    currentLang: AppLanguage,
    layer: DesignLayer.TextLayer,
    viewModel: DesignStudioViewModel
) {
    OutlinedTextField(
        value = layer.text,
        onValueChange = { next -> viewModel.updateSelectedTextLayer { it.copy(text = next) } },
        label = { Text(Strings.get(currentLang, "design_text_content_label")) },
        minLines = 2,
        maxLines = 4,
        modifier = Modifier.fillMaxWidth().testTag("design_text_editor_field")
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = layer.isBold,
            onClick = { viewModel.updateSelectedTextLayer { it.copy(isBold = !it.isBold) } },
            label = { Text("B", fontWeight = FontWeight.Bold) }
        )
        FilterChip(
            selected = layer.isItalic,
            onClick = { viewModel.updateSelectedTextLayer { it.copy(isItalic = !it.isItalic) } },
            label = { Text("I") }
        )
        DesignTextAlignment.entries.forEach { align ->
            FilterChip(
                selected = layer.alignment == align,
                onClick = { viewModel.updateSelectedTextLayer { it.copy(alignment = align) } },
                label = { Text(align.name.take(1)) }
            )
        }
    }
    LabeledSlider(
        label = Strings.get(currentLang, "design_font_size"),
        valueText = "${(layer.fontSizeNormalized * 100).roundToInt()}",
        value = layer.fontSizeNormalized,
        range = 0.025f..0.28f,
        onChange = { v -> viewModel.updateSelectedTextLayer { it.copy(fontSizeNormalized = v) } }
    )
    LabeledSlider(
        label = Strings.get(currentLang, "design_letter_spacing"),
        valueText = "${"%.2f".format(layer.letterSpacingEm)}",
        value = layer.letterSpacingEm,
        range = -0.02f..0.25f,
        onChange = { v -> viewModel.updateSelectedTextLayer { it.copy(letterSpacingEm = v) } }
    )
    ColorSwatchRow(
        label = Strings.get(currentLang, "design_text_color"),
        selectedColor = layer.textColorArgb,
        allowTransparent = false,
        onSelect = { c -> viewModel.updateSelectedTextLayer { it.copy(textColorArgb = c) } }
    )
    ColorSwatchRow(
        label = Strings.get(currentLang, "design_highlight_color"),
        selectedColor = layer.bgHighlightArgb,
        allowTransparent = true,
        onSelect = { c -> viewModel.updateSelectedTextLayer { it.copy(bgHighlightArgb = c) } }
    )
    ColorSwatchRow(
        label = Strings.get(currentLang, "design_stroke_color"),
        selectedColor = layer.strokeColorArgb,
        allowTransparent = true,
        onSelect = { c -> viewModel.updateSelectedTextLayer { it.copy(strokeColorArgb = c) } }
    )
}

@Composable
private fun ShapeInspectorSection(
    currentLang: AppLanguage,
    layer: DesignLayer.ShapeLayer,
    viewModel: DesignStudioViewModel
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DesignVectorShape.entries.forEach { s ->
            FilterChip(
                selected = layer.shape == s,
                onClick = { viewModel.updateSelectedShapeLayer { it.copy(shape = s) } },
                label = { Text(s.name.replace('_', ' ')) }
            )
        }
    }
    ColorSwatchRow(
        label = Strings.get(currentLang, "design_fill_color"),
        selectedColor = layer.fillColorArgb,
        allowTransparent = true,
        onSelect = { c -> viewModel.updateSelectedShapeLayer { it.copy(fillColorArgb = c) } }
    )
    ColorSwatchRow(
        label = Strings.get(currentLang, "design_stroke_color"),
        selectedColor = layer.strokeColorArgb,
        allowTransparent = true,
        onSelect = { c -> viewModel.updateSelectedShapeLayer { it.copy(strokeColorArgb = c) } }
    )
    if (layer.shape == DesignVectorShape.ROUNDED_RECT) {
        LabeledSlider(
            label = Strings.get(currentLang, "design_corner_radius"),
            valueText = "${(layer.cornerRadiusRatio * 100).roundToInt()}%",
            value = layer.cornerRadiusRatio,
            range = 0f..0.48f,
            onChange = { r -> viewModel.updateSelectedShapeLayer { it.copy(cornerRadiusRatio = r) } }
        )
    }
}

@Composable
private fun ImageInspectorSection(
    currentLang: AppLanguage,
    layer: DesignLayer.ImageLayer,
    viewModel: DesignStudioViewModel
) {
    val adj = layer.adjustments
    LabeledSlider(
        label = Strings.get(currentLang, "design_brightness"),
        valueText = "${(adj.brightness * 100).roundToInt()}%",
        value = adj.brightness,
        range = -0.45f..0.45f,
        onChange = { v -> viewModel.updateSelectedImageAdjustments { it.copy(brightness = v) } }
    )
    LabeledSlider(
        label = Strings.get(currentLang, "design_contrast"),
        valueText = "${(adj.contrast * 100).roundToInt()}%",
        value = adj.contrast,
        range = 0.5f..1.9f,
        onChange = { v -> viewModel.updateSelectedImageAdjustments { it.copy(contrast = v) } }
    )
    LabeledSlider(
        label = Strings.get(currentLang, "design_saturation"),
        valueText = "${(adj.saturation * 100).roundToInt()}%",
        value = adj.saturation,
        range = 0f..2f,
        onChange = { v -> viewModel.updateSelectedImageAdjustments { it.copy(saturation = v) } }
    )
    LabeledSlider(
        label = Strings.get(currentLang, "design_vignette"),
        valueText = "${(adj.vignette * 100).roundToInt()}%",
        value = adj.vignette,
        range = 0f..1f,
        onChange = { v -> viewModel.updateSelectedImageAdjustments { it.copy(vignette = v) } }
    )
    LabeledSlider(
        label = Strings.get(currentLang, "design_blur_backdrop"),
        valueText = "${adj.blurRadius.roundToInt()} px",
        value = adj.blurRadius,
        range = 0f..24f,
        onChange = { v -> viewModel.updateSelectedImageAdjustments { it.copy(blurRadius = v) } }
    )
    ColorSwatchRow(
        label = Strings.get(currentLang, "design_tint_color"),
        selectedColor = adj.tintColorArgb,
        allowTransparent = false,
        onSelect = { c -> viewModel.updateSelectedImageAdjustments { it.copy(tintColorArgb = c) } }
    )
    LabeledSlider(
        label = Strings.get(currentLang, "design_tint_strength"),
        valueText = "${(adj.tintAlpha * 100).roundToInt()}%",
        value = adj.tintAlpha,
        range = 0f..0.6f,
        onChange = { v -> viewModel.updateSelectedImageAdjustments { it.copy(tintAlpha = v) } }
    )
}

@Composable
private fun BarcodeInspectorSection(
    currentLang: AppLanguage,
    layer: DesignLayer.BarcodeLayer,
    viewModel: DesignStudioViewModel
) {
    val format = runCatching { StudioBarcodeFormat.valueOf(layer.formatName) }.getOrDefault(StudioBarcodeFormat.QR_CODE)
    var draftPayload by remember(layer.id, layer.payload) { mutableStateOf(layer.payload) }
    val validation = remember(format, draftPayload) { BarcodeEngine.validateInput(format, draftPayload) }

    OutlinedTextField(
        value = draftPayload,
        onValueChange = { next ->
            draftPayload = next
            val v = BarcodeEngine.validateInput(format, next)
            if (v.isValid) {
                viewModel.updateSelectedBarcodeLayer { it.copy(payload = next.trim()) }
            }
        },
        label = { Text("${format.displayName} Payload") },
        isError = !validation.isValid,
        supportingText = {
            if (!validation.isValid) {
                Text(validation.message ?: "Invalid code")
            }
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (layer.widthNorm < 0.16f || layer.heightNorm < 0.12f) {
        Text(
            text = Strings.get(currentLang, "design_barcode_small_warning"),
            color = Color(0xFFFCD34D),
            fontSize = 11.sp
        )
    }
    ColorSwatchRow(
        label = Strings.get(currentLang, "foreground_color"),
        selectedColor = layer.foregroundArgb,
        allowTransparent = false,
        onSelect = { c -> viewModel.updateSelectedBarcodeLayer { it.copy(foregroundArgb = c) } }
    )
    ColorSwatchRow(
        label = Strings.get(currentLang, "background_color"),
        selectedColor = layer.backgroundArgb,
        allowTransparent = false,
        onSelect = { c -> viewModel.updateSelectedBarcodeLayer { it.copy(backgroundArgb = c) } }
    )
}

@Composable
private fun ColorSwatchRow(
    label: String,
    selectedColor: Long,
    allowTransparent: Boolean,
    onSelect: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Color(0xFFCBD5E1), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            STUDIO_COLOR_PALETTE.filter { allowTransparent || it != 0x00000000L }.forEach { argb ->
                val isSelected = selectedColor == argb
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (argb == 0x00000000L) Color(0xFF1E293B) else Color(argb))
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) Color(0xFF00E5FF) else Color(0xFF475569),
                            shape = CircleShape
                        )
                        .clickable { onSelect(argb) },
                    contentAlignment = Alignment.Center
                ) {
                    if (argb == 0x00000000L) {
                        Icon(Icons.Default.Block, contentDescription = "None", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xFFCBD5E1), fontSize = 12.sp)
            Text(valueText, color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun GuideSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
