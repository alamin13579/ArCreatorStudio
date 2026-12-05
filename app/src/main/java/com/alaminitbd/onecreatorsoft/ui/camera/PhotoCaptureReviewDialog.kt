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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

/**
 * Clear PHOTO / VIDEO mode switcher pill for Camera Studio.
 */
@Composable
fun CameraModeSelectorPill(
    currentLang: AppLanguage,
    activeMode: CameraStudioMode,
    enabled: Boolean,
    onSelectMode: (CameraStudioMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0F172A).copy(alpha = 0.85f),
        border = BorderStroke(1.dp, Color(0xFF334155)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(CameraStudioMode.PHOTO, CameraStudioMode.VIDEO).forEach { mode ->
                val isSelected = activeMode == mode
                val labelKey = if (mode == CameraStudioMode.PHOTO) "camera_mode_photo" else "camera_mode_video"
                val tag = if (mode == CameraStudioMode.PHOTO) "camera_mode_photo" else "camera_mode_video"
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) Color(0xFF38BDF8) else Color.Transparent,
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(enabled = enabled) { onSelectMode(mode) }
                        .testTag(tag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (mode == CameraStudioMode.PHOTO) Icons.Default.PhotoCamera else Icons.Default.Videocam,
                            contentDescription = null,
                            tint = if (isSelected) Color(0xFF0F172A) else Color(0xFFCBD5E1),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = Strings.get(currentLang, labelKey),
                            color = if (isSelected) Color(0xFF0F172A) else Color(0xFFCBD5E1),
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Post-capture Photo Review dialog displaying a memory-safe subsampled thumbnail,
 * EXIF dimensions/orientation, and Save / Save+Gallery / Retake / Discard actions.
 */
@Composable
fun PhotoCaptureReviewDialog(
    currentLang: AppLanguage,
    result: CapturedPhotoResult,
    defaultDestination: PhotoSaveDestination,
    isSavingMedia: Boolean,
    onSaveProjectOnly: () -> Unit,
    onSaveProjectAndGallery: () -> Unit,
    onRetake: () -> Unit,
    onRequestDiscard: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { /* Require explicit user choice */ },
        containerColor = Color(0xFF0F172A),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Color(0xFF38BDF8))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Strings.get(currentLang, "photo_review_title"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Memory-safe thumbnail preview (never decodes full-res photo into Compose)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = result.thumbnailUriString ?: result.uriString,
                        contentDescription = result.file.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Text(
                    text = result.file.name,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val sizeText = if (result.fileSize >= 1024L * 1024L) {
                    "%.2f MB".format(result.fileSize / (1024f * 1024f))
                } else {
                    "${(result.fileSize / 1024L).coerceAtLeast(1L)} KB"
                }

                Text(
                    text = "${result.width}×${result.height} • ${result.aspectRatio.label} • $sizeText",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
                Text(
                    text = "${result.format.label} • ${Strings.get(currentLang, "photo_flash_label")}: ${Strings.get(currentLang, result.flashMode.labelKey)} • EXIF ${result.orientationDegrees}°",
                    color = Color(0xFF38BDF8),
                    fontSize = 11.sp
                )

                if (result.controlMode == PhotoControlMode.PRO || result.appliedIso != null || result.appliedShutterNs != null) {
                    val modeLabel = if (result.controlMode == PhotoControlMode.PRO) {
                        Strings.get(currentLang, "pro_mode_pro")
                    } else {
                        Strings.get(currentLang, "pro_mode_auto")
                    }
                    val isoText = result.appliedIso?.let { "ISO $it" } ?: "ISO --"
                    val shutterText = result.appliedShutterNs?.let { PhotoProCapabilityResolver.formatShutterSpeed(it) } ?: "--"
                    val wbText = Strings.get(currentLang, result.appliedWhiteBalance.labelKey)
                    val focusText = result.appliedFocusDiopters?.let { PhotoProCapabilityResolver.formatFocusDistance(it) } ?: "AF"
                    val confirmLabel = if (result.controlMode == PhotoControlMode.PRO) {
                        if (result.isManualCaptureConfirmed) {
                            Strings.get(currentLang, "pro_manual_confirmed")
                        } else {
                            Strings.get(currentLang, "pro_manual_unconfirmed")
                        }
                    } else null

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF1E293B),
                        border = BorderStroke(
                            1.dp,
                            if (result.isManualCaptureConfirmed && result.controlMode == PhotoControlMode.PRO) {
                                Color(0xFF00E676).copy(alpha = 0.6f)
                            } else {
                                Color(0xFF334155)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "$modeLabel • $isoText • $shutterText • $focusText • $wbText",
                                color = Color(0xFFE2E8F0),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            confirmLabel?.let { lbl ->
                                Text(
                                    text = lbl,
                                    color = if (result.isManualCaptureConfirmed) Color(0xFF00E676) else Color(0xFFFFB703),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onSaveProjectOnly,
                        enabled = !isSavingMedia,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (defaultDestination == PhotoSaveDestination.PROJECT_ONLY) Color(0xFF00E676) else Color(0xFF1E293B)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("photo_save_button")
                    ) {
                        if (isSavingMedia) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Text(
                                text = Strings.get(currentLang, "photo_save_project"),
                                color = if (defaultDestination == PhotoSaveDestination.PROJECT_ONLY) Color.Black else Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = onSaveProjectAndGallery,
                        enabled = !isSavingMedia,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("photo_save_gallery_button")
                    ) {
                        Text(
                            text = Strings.get(currentLang, "photo_save_and_gallery"),
                            color = Color(0xFF0F172A),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = onRequestDiscard,
                        enabled = !isSavingMedia,
                        modifier = Modifier.testTag("photo_discard_button")
                    ) {
                        Text(Strings.get(currentLang, "discard"), color = Color(0xFFFF5252))
                    }
                    TextButton(
                        onClick = onRetake,
                        enabled = !isSavingMedia,
                        modifier = Modifier.testTag("photo_retake_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(Strings.get(currentLang, "photo_retake"), color = Color(0xFFCBD5E1))
                    }
                }
            }
        }
    )
}
