package com.alaminitbd.onecreatorsoft.ui.camera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

/**
 * Dropdown menu sections for Camera Studio Photo Mode.
 * Displays real Camera2-probed JPEG resolutions, supported aspect ratios,
 * capture quality, save destination, framing guide, grid, and honest format capability.
 */
@Composable
fun ColumnScope.PhotoSettingsDropdownContent(
    currentLang: AppLanguage,
    supportedResolutions: List<PhotoResolutionOption>,
    selectedResolution: PhotoResolutionOption?,
    supportedAspectRatios: List<PhotoAspectRatio>,
    selectedAspectRatio: PhotoAspectRatio,
    captureQuality: PhotoCaptureQuality,
    saveDestination: PhotoSaveDestination,
    framingGuide: FramingGuide,
    showGrid: Boolean,
    onSelectResolution: (PhotoResolutionOption) -> Unit,
    onSelectAspectRatio: (PhotoAspectRatio) -> Unit,
    onSelectCaptureQuality: (PhotoCaptureQuality) -> Unit,
    onSelectSaveDestination: (PhotoSaveDestination) -> Unit,
    onSelectFramingGuide: (FramingGuide) -> Unit,
    onSetShowGrid: (Boolean) -> Unit
) {
    // 1. Probed Photo Resolutions
    Text(
        text = Strings.get(currentLang, "photo_resolution_label"),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF38BDF8),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
    )
    val displayResolutions = supportedResolutions.take(8)
    if (displayResolutions.isEmpty()) {
        Text(
            text = "JPEG Auto",
            color = Color(0xFF94A3B8),
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    } else {
        displayResolutions.forEach { opt ->
            val isSel = selectedResolution?.key == opt.key
            DropdownMenuItem(
                text = {
                    Text(
                        text = opt.displayLabel,
                        color = if (isSel) Color(0xFF38BDF8) else Color.White,
                        fontSize = 12.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                    )
                },
                onClick = { onSelectResolution(opt) }
            )
        }
    }

    HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

    // 2. Aspect Ratio
    Text(
        text = Strings.get(currentLang, "photo_aspect_label"),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF38BDF8),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
    )
    PhotoAspectRatio.entries.forEach { ar ->
        val isSupported = supportedAspectRatios.contains(ar)
        val isSel = selectedAspectRatio == ar
        DropdownMenuItem(
            text = {
                Text(
                    text = ar.label + if (!isSupported) " (${Strings.get(currentLang, "unsupported")})" else "",
                    color = if (!isSupported) Color(0xFF64748B) else if (isSel) Color(0xFF38BDF8) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                )
            },
            onClick = { onSelectAspectRatio(ar) },
            enabled = isSupported
        )
    }

    HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

    // 3. Capture Quality Mode
    Text(
        text = Strings.get(currentLang, "photo_quality_label"),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF38BDF8),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
    )
    PhotoCaptureQuality.entries.forEach { q ->
        val isSel = captureQuality == q
        DropdownMenuItem(
            text = {
                Text(
                    text = Strings.get(currentLang, q.labelKey),
                    color = if (isSel) Color(0xFF38BDF8) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                )
            },
            onClick = { onSelectCaptureQuality(q) }
        )
    }

    HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

    // 4. Save Destination
    Text(
        text = Strings.get(currentLang, "photo_dest_label"),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF38BDF8),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
    )
    PhotoSaveDestination.entries.forEach { dest ->
        val isSel = saveDestination == dest
        DropdownMenuItem(
            text = {
                Text(
                    text = Strings.get(currentLang, dest.labelKey),
                    color = if (isSel) Color(0xFF38BDF8) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                )
            },
            onClick = { onSelectSaveDestination(dest) }
        )
    }

    HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

    // 5. Framing Guide
    Text(
        text = Strings.get(currentLang, "aspect_guide"),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF38BDF8),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
    )
    FramingGuide.entries.forEach { g ->
        val isSel = framingGuide == g
        DropdownMenuItem(
            text = {
                Text(
                    text = g.label,
                    color = if (isSel) Color(0xFF38BDF8) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                )
            },
            onClick = { onSelectFramingGuide(g) }
        )
    }

    HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

    // 6. Rule of Thirds Grid
    DropdownMenuItem(
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Strings.get(currentLang, "grid"), color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = showGrid,
                    onCheckedChange = onSetShowGrid,
                    modifier = Modifier.scale(0.75f)
                )
            }
        },
        onClick = { onSetShowGrid(!showGrid) }
    )

    HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 4.dp))

    // 7. Honest format availability indicator (JPEG active, RAW/HEIC not fabricated)
    Text(
        text = "JPEG • ${Strings.get(currentLang, "photo_raw_heic_unsupported")}",
        color = Color(0xFF94A3B8),
        fontSize = 10.sp,
        modifier = Modifier
            .widthIn(max = 220.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

/**
 * Bottom capture bar for Photo Mode:
 * Left: Last captured photo thumbnail button (opens project library if available).
 * Center: Dedicated Photo Shutter button (or countdown cancel / capturing progress).
 * Right: Grid toggle + Aspect ratio quick cycle badge.
 */
@Composable
fun PhotoBottomBarControls(
    currentLang: AppLanguage,
    captureState: PhotoCaptureState,
    isCountingDown: Boolean,
    countdownValue: Int,
    lastThumbnailUri: String?,
    showGrid: Boolean,
    selectedAspectRatio: PhotoAspectRatio,
    onThumbnailClick: () -> Unit,
    onShutterClick: () -> Unit,
    onToggleGrid: () -> Unit,
    onCycleAspectRatio: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        // Left: Last Captured Photo Thumbnail (48dp touch target)
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.65f))
                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .clickable(enabled = lastThumbnailUri != null) { onThumbnailClick() }
                .testTag("photo_last_thumbnail_button"),
            contentAlignment = Alignment.Center
        ) {
            if (!lastThumbnailUri.isNullOrBlank()) {
                AsyncImage(
                    model = lastThumbnailUri,
                    contentDescription = Strings.get(currentLang, "photo_review_title"),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = Strings.get(currentLang, "media_library"),
                    tint = Color(0xFF64748B),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Center: Big Photo Shutter Button (76dp)
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
                .border(2.dp, Color.White, CircleShape)
                .padding(5.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                captureState == PhotoCaptureState.CAPTURING -> {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("photo_shutter_button"),
                        color = Color(0xFF38BDF8),
                        strokeWidth = 3.dp
                    )
                }
                isCountingDown -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color(0xFFFFB703))
                            .clickable { onShutterClick() }
                            .testTag("photo_shutter_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$countdownValue",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.Black
                        )
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { onShutterClick() }
                            .testTag("photo_shutter_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoCamera,
                            contentDescription = Strings.get(currentLang, "photo_capture_shutter"),
                            tint = Color(0xFF0F172A),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        // Right: Rule of Thirds Grid + Quick Aspect Ratio badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onToggleGrid,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (showGrid) Color(0xFF38BDF8) else Color.Black.copy(alpha = 0.6f))
                    .testTag("photo_grid_toggle_button")
            ) {
                Icon(
                    imageVector = Icons.Default.GridOn,
                    contentDescription = Strings.get(currentLang, "grid"),
                    tint = if (showGrid) Color(0xFF0F172A) else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = captureState == PhotoCaptureState.IDLE && !isCountingDown) {
                        onCycleAspectRatio()
                    }
                    .testTag("photo_aspect_badge")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp)
                ) {
                    Text(
                        text = selectedAspectRatio.label,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
