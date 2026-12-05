package com.alaminitbd.onecreatorsoft.ui.lyrics

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.data.ChordPlacementCodec
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentAggregate
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import kotlinx.coroutines.launch

object TeleprompterMath {
    fun computeFrameDeltaPx(speedPxPerSec: Float, deltaNanos: Long): Float {
        if (deltaNanos <= 0L || speedPxPerSec <= 0f) return 0f
        val deltaSec = (deltaNanos / 1_000_000_000.0).coerceAtMost(0.1)
        return (speedPxPerSec * deltaSec).toFloat()
    }

    fun computeProgressFraction(scrollValue: Int, maxScrollValue: Int): Float {
        if (maxScrollValue <= 0) return 0f
        return (scrollValue.toFloat() / maxScrollValue.toFloat()).coerceIn(0f, 1f)
    }

    fun computeScrollValueFromFraction(fraction: Float, maxScrollValue: Int): Int {
        if (maxScrollValue <= 0) return 0
        return (fraction.coerceIn(0f, 1f) * maxScrollValue).toInt()
    }
}

@Composable
fun LyricsTeleprompterTab(
    currentLang: AppLanguage,
    aggregate: LyricsDocumentAggregate?,
    settings: TeleprompterSettings,
    onUpdateSettings: ((TeleprompterSettings) -> TeleprompterSettings) -> Unit,
    onPersistPosition: (progressFraction: Float, sectionId: String?) -> Unit
) {
    if (aggregate == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(Strings.get(currentLang, "lyrics_empty_list"))
        }
        return
    }

    val context = LocalContext.current
    val activity = context as? Activity
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val doc = aggregate.document
    val isRtl = LyricsExportEngine.isRtlLanguage(doc.language)

    val sectionOffsets = remember { mutableStateMapOf<String, Int>() }
    val lineOffsets = remember { mutableStateMapOf<String, Int>() }
    var hasRestoredSavedPosition by remember(doc.id) { mutableStateOf(false) }

    // Exit fullscreen cleanly on system back
    if (settings.isFullScreen) {
        BackHandler {
            onUpdateSettings { it.copy(isFullScreen = false) }
        }
    }

    // Lifecycle-safe FLAG_KEEP_SCREEN_ON only while actively scrolling and not paused
    val keepScreenOn = settings.isPlaying && !settings.isPaused
    DisposableEffect(activity, keepScreenOn) {
        val window = activity?.window
        if (keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val fraction = TeleprompterMath.computeProgressFraction(scrollState.value, scrollState.maxValue)
            onPersistPosition(fraction, settings.activeSectionId)
        }
    }

    // Restore persisted scroll position when layout dimensions become available
    LaunchedEffect(doc.id, scrollState.maxValue) {
        if (!hasRestoredSavedPosition && scrollState.maxValue > 0 && doc.lastScrollPosition > 0f) {
            val targetPx = TeleprompterMath.computeScrollValueFromFraction(doc.lastScrollPosition, scrollState.maxValue)
            scrollState.scrollTo(targetPx)
            hasRestoredSavedPosition = true
        }
    }

    // Smooth auto-scroll animation loop synchronized to display frame cadence
    LaunchedEffect(settings.isPlaying, settings.isPaused, settings.scrollSpeedPxPerSec) {
        if (!settings.isPlaying || settings.isPaused) return@LaunchedEffect
        var lastFrameNanos = withFrameNanos { it }
        while (settings.isPlaying && !settings.isPaused) {
            val currentNanos = withFrameNanos { it }
            val deltaPx = TeleprompterMath.computeFrameDeltaPx(settings.scrollSpeedPxPerSec, currentNanos - lastFrameNanos)
            lastFrameNanos = currentNanos
            if (deltaPx > 0f && scrollState.maxValue > 0) {
                val next = (scrollState.value + deltaPx.toInt().coerceAtLeast(1)).coerceAtMost(scrollState.maxValue)
                scrollState.scrollTo(next)
                if (next >= scrollState.maxValue) {
                    onUpdateSettings { it.copy(isPlaying = false, isPaused = false) }
                    onPersistPosition(1f, settings.activeSectionId)
                    break
                }
            }
        }
    }

    val activeLineId by remember(scrollState.value, lineOffsets.size) {
        derivedStateOf {
            val focusY = scrollState.value + 140
            lineOffsets.entries
                .filter { it.value <= focusY }
                .maxByOrNull { it.value }
                ?.key
                ?: lineOffsets.entries.minByOrNull { it.value }?.key
        }
    }

    val bgColor = when {
        settings.highContrast && settings.darkBackground -> Color.Black
        settings.highContrast && !settings.darkBackground -> Color.White
        settings.darkBackground -> Color(0xFF0A0F1E)
        else -> Color(0xFFF8FAFC)
    }
    val fgColor = when {
        settings.highContrast && settings.darkBackground -> Color(0xFFFFF59D)
        settings.highContrast && !settings.darkBackground -> Color.Black
        settings.darkBackground -> Color(0xFFF1F5F9)
        else -> Color(0xFF0F172A)
    }
    val chordTint = if (settings.darkBackground) Color(0xFF38BDF8) else Color(0xFF0369A1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        // Section Quick-Jump Chips
        if (aggregate.sections.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Strings.get(currentLang, "lyrics_prompter_section_jump"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                aggregate.sections.forEach { swl ->
                    val isCurrent = settings.activeSectionId == swl.section.id
                    FilterChip(
                        selected = isCurrent,
                        onClick = {
                            onUpdateSettings { it.copy(activeSectionId = swl.section.id) }
                            val y = sectionOffsets[swl.section.id] ?: 0
                            coroutineScope.launch {
                                scrollState.animateScrollTo(y)
                                val frac = TeleprompterMath.computeProgressFraction(y, scrollState.maxValue)
                                onPersistPosition(frac, swl.section.id)
                            }
                        },
                        label = { Text(swl.section.title) }
                    )
                }
            }
        }

        // Scrollable Lyrics Surface
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            CompositionLocalProvider(
                LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(
                            horizontal = 20.dp,
                            vertical = settings.topBottomMarginDp.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    aggregate.sections.forEach { swl ->
                        val sec = swl.section
                        Text(
                            text = "[${sec.title}]",
                            color = chordTint,
                            fontWeight = FontWeight.Bold,
                            fontSize = (settings.fontSizeSp * 0.72f).sp,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                sectionOffsets[sec.id] = coords.positionInParent().y.toInt()
                            }
                        )

                        swl.lines.forEach { line ->
                            val isActiveLine = activeLineId == line.id
                            val chords = ChordPlacementCodec.decode(line.chordsJson)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        color = if (isActiveLine) chordTint.copy(alpha = 0.16f) else Color.Transparent,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        val y = lineOffsets[line.id] ?: 0
                                        coroutineScope.launch { scrollState.animateScrollTo(y) }
                                    }
                                    .onGloballyPositioned { coords ->
                                        lineOffsets[line.id] = coords.positionInParent().y.toInt()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                if (chords.isNotEmpty()) {
                                    Text(
                                        text = ChordMusicEngine.formatChordOverlayLine(line.text, chords),
                                        color = chordTint,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (settings.fontSizeSp * 0.65f).sp
                                    )
                                }
                                Text(
                                    text = line.text,
                                    color = fgColor,
                                    fontSize = settings.fontSizeSp.sp,
                                    lineHeight = (settings.fontSizeSp * settings.lineSpacingMultiplier).sp,
                                    fontWeight = if (isActiveLine) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(160.dp))
                }
            }
        }

        // Bottom Controls & Settings Drawer
        Surface(
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Playback Transport Controls
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!settings.isPlaying) {
                        Button(
                            onClick = {
                                onUpdateSettings { it.copy(isPlaying = true, isPaused = false) }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("prompter_start_btn")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(Strings.get(currentLang, "lyrics_prompter_start"))
                        }
                    } else if (!settings.isPaused) {
                        Button(
                            onClick = {
                                onUpdateSettings { it.copy(isPaused = true) }
                                val frac = TeleprompterMath.computeProgressFraction(scrollState.value, scrollState.maxValue)
                                onPersistPosition(frac, settings.activeSectionId)
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("prompter_pause_btn")
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(Strings.get(currentLang, "lyrics_prompter_pause"))
                        }
                    } else {
                        Button(
                            onClick = { onUpdateSettings { it.copy(isPaused = false) } },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("prompter_resume_btn")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(Strings.get(currentLang, "lyrics_prompter_resume"))
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onUpdateSettings { it.copy(isPlaying = false, isPaused = false) }
                            val frac = TeleprompterMath.computeProgressFraction(scrollState.value, scrollState.maxValue)
                            onPersistPosition(frac, settings.activeSectionId)
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("prompter_stop_btn")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(Strings.get(currentLang, "lyrics_prompter_stop"))
                    }

                    OutlinedButton(
                        onClick = {
                            onUpdateSettings { it.copy(isPlaying = true, isPaused = false) }
                            coroutineScope.launch { scrollState.scrollTo(0) }
                            onPersistPosition(0f, aggregate.sections.firstOrNull()?.section?.id)
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("prompter_restart_btn")
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(Strings.get(currentLang, "lyrics_prompter_restart"))
                    }

                    OutlinedButton(
                        onClick = { onUpdateSettings { it.copy(isFullScreen = !it.isFullScreen) } },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("prompter_fullscreen_btn")
                    ) {
                        Icon(
                            imageVector = if (settings.isFullScreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            Strings.get(
                                currentLang,
                                if (settings.isFullScreen) "lyrics_prompter_exit_fullscreen" else "lyrics_prompter_fullscreen"
                            )
                        )
                    }
                }

                // Compact settings sliders when not in fullscreen
                if (!settings.isFullScreen) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${Strings.get(currentLang, "lyrics_prompter_font_size")}: ${settings.fontSizeSp.toInt()}sp", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = settings.fontSizeSp,
                                onValueChange = { v -> onUpdateSettings { it.copy(fontSizeSp = v) } },
                                valueRange = 16f..48f
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${Strings.get(currentLang, "lyrics_prompter_speed")}: ${settings.scrollSpeedPxPerSec.toInt()}px/s", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = settings.scrollSpeedPxPerSec,
                                onValueChange = { v -> onUpdateSettings { it.copy(scrollSpeedPxPerSec = v) } },
                                valueRange = 12f..120f
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = settings.darkBackground,
                            onClick = { onUpdateSettings { it.copy(darkBackground = !it.darkBackground) } },
                            label = { Text(Strings.get(currentLang, "dark_theme")) }
                        )
                        FilterChip(
                            selected = settings.highContrast,
                            onClick = { onUpdateSettings { it.copy(highContrast = !it.highContrast) } },
                            label = { Text(Strings.get(currentLang, "lyrics_prompter_high_contrast")) }
                        )
                        Text("${Strings.get(currentLang, "lyrics_prompter_line_spacing")}: ${"%.2f".format(settings.lineSpacingMultiplier)}x", style = MaterialTheme.typography.labelSmall)
                        IconButton(onClick = {
                            onUpdateSettings { it.copy(lineSpacingMultiplier = (it.lineSpacingMultiplier - 0.1f).coerceAtLeast(1.1f)) }
                        }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Remove, contentDescription = "Decrease line spacing")
                        }
                        IconButton(onClick = {
                            onUpdateSettings { it.copy(lineSpacingMultiplier = (it.lineSpacingMultiplier + 0.1f).coerceAtMost(2.2f)) }
                        }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Add, contentDescription = "Increase line spacing")
                        }
                    }
                }
            }
        }
    }
}
