package com.alaminitbd.onecreatorsoft.ui.design

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark

@Composable
fun ThumbnailStudioScreen(
    currentLang: AppLanguage,
    initialHeadline: String? = null,
    onBack: () -> Unit,
    onOpenImageTools: (String) -> Unit,
    studioViewModel: DesignStudioViewModel = viewModel()
) {
    DesignStudioEntryHost(
        mode = DesignStudioMode.THUMBNAIL,
        currentLang = currentLang,
        initialHeadline = initialHeadline,
        initialQuote = null,
        onBack = onBack,
        onOpenImageTools = onOpenImageTools,
        studioViewModel = studioViewModel
    )
}

@Composable
fun GraphicsStudioScreen(
    currentLang: AppLanguage,
    initialQuote: String? = null,
    onBack: () -> Unit,
    onOpenImageTools: (String) -> Unit,
    studioViewModel: DesignStudioViewModel = viewModel()
) {
    DesignStudioEntryHost(
        mode = DesignStudioMode.GRAPHICS,
        currentLang = currentLang,
        initialHeadline = null,
        initialQuote = initialQuote,
        onBack = onBack,
        onOpenImageTools = onOpenImageTools,
        studioViewModel = studioViewModel
    )
}

@Composable
fun PrintStudioScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit,
    onOpenImageTools: (String) -> Unit,
    studioViewModel: DesignStudioViewModel = viewModel()
) {
    DesignStudioEntryHost(
        mode = DesignStudioMode.PRINT,
        currentLang = currentLang,
        initialHeadline = null,
        initialQuote = null,
        onBack = onBack,
        onOpenImageTools = onOpenImageTools,
        studioViewModel = studioViewModel
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DesignStudioEntryHost(
    mode: DesignStudioMode,
    currentLang: AppLanguage,
    initialHeadline: String?,
    initialQuote: String?,
    onBack: () -> Unit,
    onOpenImageTools: (String) -> Unit,
    studioViewModel: DesignStudioViewModel
) {
    LaunchedEffect(mode, initialHeadline, initialQuote) {
        studioViewModel.initialize(mode, initialHeadline, initialQuote)
    }

    val uiState by studioViewModel.uiState.collectAsState()
    var showCustomPrintDialog by remember { mutableStateOf(false) }

    if (!uiState.showTemplateHub) {
        BackHandler {
            studioViewModel.backToTemplateHub()
        }
        DesignStudioCanvasScreen(
            currentLang = currentLang,
            viewModel = studioViewModel,
            onNavigateOut = { studioViewModel.backToTemplateHub() },
            onOpenImageTools = onOpenImageTools
        )
        return
    }

    val titleKey = when (mode) {
        DesignStudioMode.THUMBNAIL -> "design_thumbnail_studio_title"
        DesignStudioMode.GRAPHICS -> "design_graphics_studio_title"
        DesignStudioMode.PRINT -> "design_print_studio_title"
    }
    val subtitleKey = when (mode) {
        DesignStudioMode.THUMBNAIL -> "design_thumbnail_studio_subtitle"
        DesignStudioMode.GRAPHICS -> "design_graphics_studio_subtitle"
        DesignStudioMode.PRINT -> "design_print_studio_subtitle"
    }
    val accentColor = when (mode) {
        DesignStudioMode.THUMBNAIL -> Color(0xFFEF4444)
        DesignStudioMode.GRAPHICS -> Color(0xFFFF9100)
        DesignStudioMode.PRINT -> Color(0xFF38BDF8)
    }

    val templates = remember(mode) { DesignTemplatesCatalog.templatesFor(mode) }
    val presets = remember(mode) { DesignTemplatesCatalog.presetsFor(mode) }

    Scaffold(
        containerColor = BackgroundDark,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppLogo(
                            size = 26.dp,
                            contentDescription = Strings.get(currentLang, "app_name")
                        )
                        Column {
                            Text(
                                text = Strings.get(currentLang, titleKey),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = Strings.get(currentLang, subtitleKey),
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("design_hub_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = Strings.get(currentLang, "back"),
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BackgroundDark)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF131D31), accentColor.copy(alpha = 0.25f))
                            )
                        )
                        .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (mode) {
                                        DesignStudioMode.THUMBNAIL -> Icons.Default.Image
                                        DesignStudioMode.GRAPHICS -> Icons.Default.Brush
                                        DesignStudioMode.PRINT -> Icons.Default.Print
                                    },
                                    contentDescription = null,
                                    tint = accentColor
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = Strings.get(currentLang, "design_offline_engine_badge"),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = Strings.get(currentLang, subtitleKey),
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { studioViewModel.openBlankPreset(presets.first()) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("design_start_blank_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF0F172A))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = Strings.get(currentLang, "design_blank_canvas"),
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (mode == DesignStudioMode.PRINT) {
                                OutlinedButton(
                                    onClick = { showCustomPrintDialog = true },
                                    border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("design_custom_print_size_btn")
                                ) {
                                    Icon(Icons.Default.Straighten, contentDescription = null, tint = Color(0xFF38BDF8))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = Strings.get(currentLang, "design_custom_size"),
                                        color = Color(0xFF38BDF8),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = Strings.get(currentLang, "design_templates_heading"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }

            items(templates, key = { it.id }) { tpl ->
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { studioViewModel.openTemplate(tpl) }
                        .testTag("design_template_${tpl.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(tpl.accentColorArgb).copy(alpha = 0.2f))
                                .border(1.dp, Color(tpl.accentColorArgb), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoFixHigh,
                                contentDescription = tpl.title,
                                tint = Color(tpl.accentColorArgb)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tpl.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(tpl.subtitle, color = Color(0xFF94A3B8), fontSize = 12.sp)
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = Strings.get(currentLang, "design_open_template"),
                            tint = Color(0xFF38BDF8)
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = Strings.get(currentLang, "design_canvas_presets_heading"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }

            items(presets, key = { it.id }) { preset ->
                Surface(
                    color = Color(0xFF131D31),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { studioViewModel.openBlankPreset(preset) }
                        .testTag("design_preset_${preset.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.fallbackTitle, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(preset.subtitle, color = Color(0xFF94A3B8), fontSize = 12.sp)
                        }
                        if (preset.defaultTransparent) {
                            Surface(
                                color = Color(0x2200E5FF),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = Strings.get(currentLang, "design_transparent_badge"),
                                    color = Color(0xFF00E5FF),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomPrintDialog) {
        CustomPrintSizeDialog(
            currentLang = currentLang,
            onDismiss = { showCustomPrintDialog = false },
            onCreate = { title, w, h, unit, dpi ->
                showCustomPrintDialog = false
                studioViewModel.openCustomPrintDocument(title, w, h, unit, dpi)
            }
        )
    }
}
