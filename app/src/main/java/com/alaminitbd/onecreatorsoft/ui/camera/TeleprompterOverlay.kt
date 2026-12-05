package com.alaminitbd.onecreatorsoft.ui.camera

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun TeleprompterOverlay(
    currentLang: AppLanguage,
    scriptTitle: String,
    scriptContent: String,
    config: TeleprompterConfig,
    onConfigChange: (TeleprompterConfig) -> Unit,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onResetScroll: () -> Unit,
    onOpenScriptSelector: () -> Unit,
    onEditScript: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (!config.isVisible) return

    val scrollState = rememberScrollState()
    var showSettingsSheet by remember { mutableStateOf(false) }

    // Smooth scrolling coroutine loop
    LaunchedEffect(isPlaying, config.scrollSpeed) {
        if (isPlaying) {
            while (isActive && isPlaying) {
                // Base speed: 1.5 pixels per tick at 1.0x (approx 90 px/sec at 60fps)
                val delta = (1.5f * config.scrollSpeed)
                scrollState.scrollBy(delta)
                delay(16L) // ~60 FPS smooth stepping
            }
        }
    }

    // Reset scroll trigger
    LaunchedEffect(scriptContent) {
        scrollState.scrollTo(0)
    }

    val progressPercent = if (scrollState.maxValue > 0) {
        ((scrollState.value.toFloat() / scrollState.maxValue) * 100).toInt().coerceIn(0, 100)
    } else 0

    val alignModifier = when (config.dockPosition) {
        "top" -> Alignment.TopCenter
        "bottom" -> Alignment.BottomCenter
        "full" -> Alignment.Center
        else -> Alignment.Center
    }

    val heightMod = when (config.dockPosition) {
        "full" -> Modifier.fillMaxHeight(0.85f)
        else -> Modifier.fillMaxHeight(config.heightFraction)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = alignModifier
    ) {
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color.Black.copy(alpha = config.backgroundOpacity)
            ),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .then(heightMod)
                .padding(vertical = 8.dp)
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(20.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                // Prompter Header Toolbar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Script Title & Selector
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.15f))
                            .clickable { onOpenScriptSelector() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (scriptTitle.isNotBlank()) scriptTitle else Strings.get(currentLang, "select_script"),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (scriptTitle.isNotBlank() && onEditScript != null) {
                        IconButton(
                            onClick = onEditScript,
                            modifier = Modifier.size(28.dp).padding(start = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = Strings.get(currentLang, "edit_script"),
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Reading progress & controls
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF0F172A).copy(alpha = 0.7f),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(
                                text = "$progressPercent%",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // Play/Pause
                        IconButton(
                            onClick = onTogglePlay,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.PauseCircle else Icons.Default.PlayCircle,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = if (isPlaying) Color(0xFFFFD166) else Color(0xFF00E676),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // Reset
                        IconButton(
                            onClick = {
                                onResetScroll()
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Replay,
                                contentDescription = "Reset Scroll",
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Settings Toggle
                        IconButton(
                            onClick = { showSettingsSheet = !showSettingsSheet },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Prompter Settings",
                                tint = if (showSettingsSheet) Color(0xFF38BDF8) else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Progress Bar
                LinearProgressIndicator(
                    progress = { if (scrollState.maxValue > 0) scrollState.value.toFloat() / scrollState.maxValue else 0f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .padding(vertical = 4.dp),
                    color = Color(0xFF38BDF8),
                    trackColor = Color.White.copy(alpha = 0.1f)
                )

                // Inline quick prompter settings bar if toggled
                AnimatedVisibility(visible = showSettingsSheet) {
                    PrompterSettingsBar(
                        config = config,
                        onConfigChange = onConfigChange,
                        currentLang = currentLang
                    )
                }

                // Main Scrolling Script Text Box
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .weight(1f)
                        .padding(top = 4.dp)
                ) {
                    // Center Reading Guide Line
                    if (config.showGuideLine) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .align(Alignment.Center)
                                .background(Color(0xFF38BDF8).copy(alpha = 0.12f))
                                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                        )
                    }

                    // Script Text Area with Mirror Support
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (config.isMirrored) {
                                    scaleX = -1f // Horizontal mirror for prompter glass
                                }
                            }
                            .verticalScroll(scrollState)
                            .padding(horizontal = 8.dp, vertical = 40.dp)
                    ) {
                        val textAlign = when (config.textAlign) {
                            "start" -> TextAlign.Start
                            "end" -> TextAlign.End
                            else -> TextAlign.Center
                        }

                        Text(
                            text = if (scriptContent.isNotBlank()) scriptContent else Strings.get(currentLang, "no_script_selected_hint"),
                            fontSize = config.fontSizeSp.sp,
                            lineHeight = (config.fontSizeSp * config.lineSpacingMultiplier).sp,
                            fontWeight = FontWeight.Medium,
                            color = config.textColor,
                            textAlign = textAlign,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(180.dp)) // generous trailing scroll buffer
                    }
                }
            }
        }
    }
}

@Composable
fun PrompterSettingsBar(
    config: TeleprompterConfig,
    onConfigChange: (TeleprompterConfig) -> Unit,
    currentLang: AppLanguage
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0F172A).copy(alpha = 0.95f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Row 1: Speed and Font Size
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Speed control
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Speed: ${"%.1f".format(config.scrollSpeed)}x", color = Color.White, fontSize = 11.sp)
                    IconButton(
                        onClick = {
                            val newSpeed = (config.scrollSpeed - 0.25f).coerceAtLeast(0.5f)
                            onConfigChange(config.copy(scrollSpeed = newSpeed))
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Slower", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                    IconButton(
                        onClick = {
                            val newSpeed = (config.scrollSpeed + 0.25f).coerceAtMost(5.0f)
                            onConfigChange(config.copy(scrollSpeed = newSpeed))
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Faster", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }

                // Font size control
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Size: ${config.fontSizeSp}sp", color = Color.White, fontSize = 11.sp)
                    IconButton(
                        onClick = {
                            val newSize = (config.fontSizeSp - 2).coerceAtLeast(16)
                            onConfigChange(config.copy(fontSizeSp = newSize))
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Smaller", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                    IconButton(
                        onClick = {
                            val newSize = (config.fontSizeSp + 2).coerceAtMost(42)
                            onConfigChange(config.copy(fontSizeSp = newSize))
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Larger", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }
            }

            // Row 2: Mirror toggle, Dock position, Colors
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Mirror Toggle
                FilterChip(
                    selected = config.isMirrored,
                    onClick = { onConfigChange(config.copy(isMirrored = !config.isMirrored)) },
                    label = { Text("Mirror", fontSize = 10.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Color(0xFF38BDF8),
                        selectedLabelColor = Color(0xFF0F172A)
                    ),
                    modifier = Modifier.height(26.dp)
                )

                // Dock Position (top, center, bottom, full)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val positions = listOf("top" to "Top", "center" to "Mid", "bottom" to "Bot", "full" to "Full")
                    positions.forEach { (pos, label) ->
                        val isSel = config.dockPosition == pos
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.15f))
                                .clickable { onConfigChange(config.copy(dockPosition = pos)) }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        ) {
                            Text(label, fontSize = 9.sp, color = if (isSel) Color(0xFF0F172A) else Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Text Color circles
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val colors = listOf(Color.White, Color(0xFFFFD166), Color(0xFF38BDF8), Color(0xFF00E676))
                    colors.forEach { c ->
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (config.textColor == c) 2.dp else 0.dp,
                                    color = if (config.textColor == c) Color.White else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { onConfigChange(config.copy(textColor = c)) }
                        )
                    }
                }
            }
        }
    }
}
