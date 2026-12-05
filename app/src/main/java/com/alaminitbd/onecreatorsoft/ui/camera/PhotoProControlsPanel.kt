package com.alaminitbd.onecreatorsoft.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import java.util.Locale
import kotlin.math.roundToInt

private enum class ProControlDrawer {
    NONE,
    ISO,
    SHUTTER,
    FOCUS,
    WB
}

/**
 * Compact AUTO / PRO selector pill for Photo Mode.
 */
@Composable
fun PhotoAutoProModeTogglePill(
    currentLang: AppLanguage,
    controlMode: PhotoControlMode,
    enabled: Boolean,
    onSelectMode: (PhotoControlMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0F172A).copy(alpha = 0.85f),
        border = BorderStroke(1.dp, Color(0xFF334155)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(PhotoControlMode.AUTO, PhotoControlMode.PRO).forEach { mode ->
                val isSelected = controlMode == mode
                val labelKey = if (mode == PhotoControlMode.AUTO) "pro_mode_auto" else "pro_mode_pro"
                val tag = if (mode == PhotoControlMode.AUTO) "photo_mode_auto_pill" else "photo_mode_pro_pill"
                val activeBg = if (mode == PhotoControlMode.PRO) Color(0xFFFFB703) else Color(0xFF38BDF8)
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = if (isSelected) activeBg else Color.Transparent,
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .clickable(enabled = enabled) { onSelectMode(mode) }
                        .testTag(tag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (mode == PhotoControlMode.PRO) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = if (isSelected) Color(0xFF0F172A) else Color(0xFFCBD5E1),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = Strings.get(currentLang, labelKey),
                            color = if (isSelected) Color(0xFF0F172A) else Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Slim DSLR telemetry readout strip showing live Camera2 TotalCaptureResult values
 * and genuine hardware manual confirmation status.
 */
@Composable
fun PhotoTelemetryHudStrip(
    currentLang: AppLanguage,
    capabilities: PhotoProCapabilities,
    settings: PhotoProSettings,
    telemetry: PhotoSensorTelemetry,
    modifier: Modifier = Modifier
) {
    val isoText = telemetry.appliedIso?.let { "ISO $it" }
        ?: settings.manualIso?.let { "ISO $it" }
        ?: "ISO --"
    val shutterText = PhotoProCapabilityResolver.formatShutterSpeed(
        telemetry.appliedExposureTimeNs ?: settings.manualShutterNs
    ).let { if (it == "Auto") "--" else it }
    val focusText = if (settings.manualFocusDiopters != null) {
        PhotoProCapabilityResolver.formatFocusDistance(
            telemetry.appliedFocusDiopters ?: settings.manualFocusDiopters
        )
    } else {
        "AF"
    }
    val wbText = Strings.get(currentLang, settings.whiteBalance.labelKey)

    val hasManualExposureRequest = settings.manualIso != null || settings.manualShutterNs != null
    val hasManualFocusRequest = settings.manualFocusDiopters != null
    val anyManualConfirmed = (hasManualExposureRequest && telemetry.isManualExposureConfirmed) ||
        (hasManualFocusRequest && telemetry.isManualFocusConfirmed)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.72f),
        border = BorderStroke(
            1.dp,
            if (anyManualConfirmed) Color(0xFF00E676).copy(alpha = 0.65f) else Color(0xFF334155)
        ),
        modifier = modifier.testTag("photo_pro_telemetry_hud")
    ) {
        LazyRow(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    anyManualConfirmed -> Color(0xFF00E676)
                                    hasManualExposureRequest || hasManualFocusRequest -> Color(0xFFFFB703)
                                    else -> Color(0xFF38BDF8)
                                }
                            )
                    )
                    Text(
                        text = "${Strings.get(currentLang, "pro_hardware_level")}: ${capabilities.hardwareLevel.label}",
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            item {
                Text(
                    text = isoText,
                    color = if (settings.manualIso != null) Color(0xFFFFB703) else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            item {
                Text(
                    text = shutterText,
                    color = if (settings.manualShutterNs != null) Color(0xFFFFB703) else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            item {
                Text(
                    text = focusText,
                    color = if (settings.manualFocusDiopters != null) Color(0xFF38BDF8) else Color(0xFFCBD5E1),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            item {
                Text(
                    text = wbText,
                    color = if (settings.whiteBalance != PhotoWhiteBalanceMode.AUTO) Color(0xFF38BDF8) else Color(0xFFCBD5E1),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (settings.aeLocked || telemetry.appliedAeLocked) {
                item {
                    HudFlagBadge(text = Strings.get(currentLang, "pro_ae_lock"), color = Color(0xFFFFB703))
                }
            }
            if (settings.afLocked) {
                item {
                    HudFlagBadge(text = Strings.get(currentLang, "pro_af_lock"), color = Color(0xFF38BDF8))
                }
            }
        }
    }
}

@Composable
private fun HudFlagBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.2f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f))
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

/**
 * Non-crowding DSLR-style Pro manual controls panel for Photo Mode.
 * Displays a compact horizontal parameter chip row and at most one contextual adjustment drawer.
 */
@Composable
fun PhotoProControlsPanel(
    currentLang: AppLanguage,
    capabilities: PhotoProCapabilities,
    settings: PhotoProSettings,
    telemetry: PhotoSensorTelemetry,
    enabled: Boolean,
    onSelectIso: (Int?) -> Unit,
    onSelectShutterNs: (Long?) -> Unit,
    onSelectFocusDiopters: (Float?) -> Unit,
    onSelectWhiteBalance: (PhotoWhiteBalanceMode) -> Unit,
    onToggleAeLock: (Boolean) -> Unit,
    onToggleAfLock: (Boolean) -> Unit,
    onResetToAuto: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeDrawer by remember { mutableStateOf(ProControlDrawer.NONE) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Contextual single open drawer above the horizontal chip bar
        AnimatedVisibility(
            visible = activeDrawer != ProControlDrawer.NONE,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0F172A).copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Color(0xFF334155)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (activeDrawer) {
                        ProControlDrawer.ISO -> IsoDrawerContent(
                            currentLang = currentLang,
                            capabilities = capabilities,
                            settings = settings,
                            telemetry = telemetry,
                            enabled = enabled,
                            onSelectIso = onSelectIso,
                            onClose = { activeDrawer = ProControlDrawer.NONE }
                        )
                        ProControlDrawer.SHUTTER -> ShutterDrawerContent(
                            currentLang = currentLang,
                            capabilities = capabilities,
                            settings = settings,
                            telemetry = telemetry,
                            enabled = enabled,
                            onSelectShutterNs = onSelectShutterNs,
                            onClose = { activeDrawer = ProControlDrawer.NONE }
                        )
                        ProControlDrawer.FOCUS -> FocusDrawerContent(
                            currentLang = currentLang,
                            capabilities = capabilities,
                            settings = settings,
                            telemetry = telemetry,
                            enabled = enabled,
                            onSelectFocusDiopters = onSelectFocusDiopters,
                            onClose = { activeDrawer = ProControlDrawer.NONE }
                        )
                        ProControlDrawer.WB -> WhiteBalanceDrawerContent(
                            currentLang = currentLang,
                            capabilities = capabilities,
                            settings = settings,
                            enabled = enabled,
                            onSelectWhiteBalance = onSelectWhiteBalance,
                            onClose = { activeDrawer = ProControlDrawer.NONE }
                        )
                        ProControlDrawer.NONE -> Unit
                    }
                }
            }
        }

        // Compact Pro parameter strip
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0F172A).copy(alpha = 0.86f),
            border = BorderStroke(1.dp, Color(0xFF1E293B)),
            modifier = Modifier.fillMaxWidth()
        ) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // ISO
                item {
                    val isoValue = settings.manualIso?.toString()
                        ?: if (capabilities.isManualIsoSupported) Strings.get(currentLang, "pro_auto_label") else "N/A"
                    ProParameterChip(
                        title = Strings.get(currentLang, "pro_iso"),
                        value = isoValue,
                        isSelected = activeDrawer == ProControlDrawer.ISO,
                        isManualActive = settings.manualIso != null,
                        isSupported = capabilities.isManualIsoSupported,
                        onClick = {
                            activeDrawer = if (activeDrawer == ProControlDrawer.ISO) ProControlDrawer.NONE else ProControlDrawer.ISO
                        },
                        testTag = "pro_iso_chip"
                    )
                }

                // Shutter
                item {
                    val shutterValue = if (settings.manualShutterNs != null) {
                        PhotoProCapabilityResolver.formatShutterSpeed(settings.manualShutterNs)
                    } else if (capabilities.isManualShutterSupported) {
                        Strings.get(currentLang, "pro_auto_label")
                    } else {
                        "N/A"
                    }
                    ProParameterChip(
                        title = Strings.get(currentLang, "pro_shutter"),
                        value = shutterValue,
                        isSelected = activeDrawer == ProControlDrawer.SHUTTER,
                        isManualActive = settings.manualShutterNs != null,
                        isSupported = capabilities.isManualShutterSupported,
                        onClick = {
                            activeDrawer = if (activeDrawer == ProControlDrawer.SHUTTER) ProControlDrawer.NONE else ProControlDrawer.SHUTTER
                        },
                        testTag = "pro_shutter_chip"
                    )
                }

                // Focus
                item {
                    val focusValue = if (settings.manualFocusDiopters != null) {
                        PhotoProCapabilityResolver.formatFocusDistance(settings.manualFocusDiopters)
                    } else if (capabilities.isManualFocusSupported) {
                        "AF"
                    } else {
                        "AF"
                    }
                    ProParameterChip(
                        title = Strings.get(currentLang, "pro_focus"),
                        value = focusValue,
                        isSelected = activeDrawer == ProControlDrawer.FOCUS,
                        isManualActive = settings.manualFocusDiopters != null,
                        isSupported = capabilities.isManualFocusSupported,
                        onClick = {
                            activeDrawer = if (activeDrawer == ProControlDrawer.FOCUS) ProControlDrawer.NONE else ProControlDrawer.FOCUS
                        },
                        testTag = "pro_focus_chip"
                    )
                }

                // White Balance
                item {
                    ProParameterChip(
                        title = Strings.get(currentLang, "pro_wb"),
                        value = Strings.get(currentLang, settings.whiteBalance.labelKey),
                        isSelected = activeDrawer == ProControlDrawer.WB,
                        isManualActive = settings.whiteBalance != PhotoWhiteBalanceMode.AUTO,
                        isSupported = true,
                        onClick = {
                            activeDrawer = if (activeDrawer == ProControlDrawer.WB) ProControlDrawer.NONE else ProControlDrawer.WB
                        },
                        testTag = "pro_wb_chip"
                    )
                }

                // AE-Lock
                item {
                    val aeLockCapable = capabilities.isAeLockSupported &&
                        settings.manualIso == null &&
                        settings.manualShutterNs == null
                    ProToggleLockChip(
                        label = Strings.get(currentLang, "pro_ae_lock"),
                        isLocked = settings.aeLocked,
                        isSupported = aeLockCapable,
                        enabled = enabled && aeLockCapable,
                        onClick = { onToggleAeLock(!settings.aeLocked) },
                        testTag = "pro_ae_lock_chip"
                    )
                }

                // AF-Lock
                item {
                    val afLockCapable = capabilities.isAfLockSupported &&
                        settings.manualFocusDiopters == null
                    ProToggleLockChip(
                        label = Strings.get(currentLang, "pro_af_lock"),
                        isLocked = settings.afLocked,
                        isSupported = afLockCapable,
                        enabled = enabled && afLockCapable,
                        onClick = { onToggleAfLock(!settings.afLocked) },
                        testTag = "pro_af_lock_chip"
                    )
                }

                // Reset Auto
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF1E293B),
                        border = BorderStroke(1.dp, Color(0xFF475569)),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = enabled) {
                                activeDrawer = ProControlDrawer.NONE
                                onResetToAuto()
                            }
                            .testTag("pro_reset_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestartAlt,
                                contentDescription = Strings.get(currentLang, "pro_reset_auto"),
                                tint = Color(0xFFCBD5E1),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = Strings.get(currentLang, "pro_reset_auto"),
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProParameterChip(
    title: String,
    value: String,
    isSelected: Boolean,
    isManualActive: Boolean,
    isSupported: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val borderColor = when {
        isSelected -> Color(0xFF38BDF8)
        isManualActive -> Color(0xFFFFB703)
        !isSupported -> Color(0xFF1E293B)
        else -> Color(0xFF334155)
    }
    val bgColor = when {
        isSelected -> Color(0xFF1E293B)
        !isSupported -> Color(0xFF090D16)
        else -> Color(0xFF131D31)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 64.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                color = if (isSupported) Color(0xFF94A3B8) else Color(0xFF475569),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = value,
                color = when {
                    !isSupported -> Color(0xFF64748B)
                    isManualActive -> Color(0xFFFFB703)
                    isSelected -> Color(0xFF38BDF8)
                    else -> Color.White
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProToggleLockChip(
    label: String,
    isLocked: Boolean,
    isSupported: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val activeColor = Color(0xFFFFB703)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            isLocked -> activeColor
            !isSupported -> Color(0xFF090D16)
            else -> Color(0xFF131D31)
        },
        border = BorderStroke(
            1.dp,
            when {
                isLocked -> activeColor
                !isSupported -> Color(0xFF1E293B)
                else -> Color(0xFF334155)
            }
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = label,
                tint = when {
                    isLocked -> Color(0xFF0F172A)
                    !isSupported -> Color(0xFF475569)
                    else -> Color(0xFFCBD5E1)
                },
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = when {
                    isLocked -> Color(0xFF0F172A)
                    !isSupported -> Color(0xFF475569)
                    else -> Color.White
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DrawerHeaderRow(
    title: String,
    statusText: String?,
    statusColor: Color,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color(0xFF38BDF8),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            statusText?.let {
                Text(
                    text = it,
                    color = statusColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = Strings.get(AppLanguage.ENGLISH, "dismiss"),
                tint = Color(0xFF94A3B8)
            )
        }
    }
}

@Composable
private fun IsoDrawerContent(
    currentLang: AppLanguage,
    capabilities: PhotoProCapabilities,
    settings: PhotoProSettings,
    telemetry: PhotoSensorTelemetry,
    enabled: Boolean,
    onSelectIso: (Int?) -> Unit,
    onClose: () -> Unit
) {
    val isoRange = capabilities.isoRange
    val statusText = when {
        !capabilities.isManualIsoSupported || isoRange == null -> Strings.get(currentLang, "pro_sensor_manual_unavailable")
        settings.manualIso != null && telemetry.isManualExposureConfirmed ->
            "${Strings.get(currentLang, "pro_manual_confirmed")} (${isoRange.first}–${isoRange.last})"
        else -> "Range: ISO ${isoRange.first}–${isoRange.last}"
    }
    DrawerHeaderRow(
        title = "${Strings.get(currentLang, "pro_iso")}: ${settings.manualIso ?: Strings.get(currentLang, "pro_auto_label")}",
        statusText = statusText,
        statusColor = if (capabilities.isManualIsoSupported) {
            if (settings.manualIso != null && telemetry.isManualExposureConfirmed) Color(0xFF00E676) else Color(0xFF94A3B8)
        } else {
            Color(0xFFFFB703)
        },
        onClose = onClose
    )

    if (!capabilities.isManualIsoSupported || isoRange == null) {
        Text(
            text = "${Strings.get(currentLang, "pro_hardware_level")}: ${capabilities.hardwareLevel.label} • ${Strings.get(currentLang, "unsupported")}",
            color = Color(0xFF94A3B8),
            fontSize = 11.sp
        )
        return
    }

    val currentIso = (settings.manualIso ?: telemetry.appliedIso ?: isoRange.first)
        .coerceIn(isoRange.first, isoRange.last)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AutoModeSmallChip(
            label = Strings.get(currentLang, "pro_auto_label"),
            isActive = settings.manualIso == null,
            enabled = enabled,
            onClick = { onSelectIso(null) },
            testTag = "pro_iso_auto_chip"
        )
        Slider(
            value = currentIso.toFloat(),
            onValueChange = { raw ->
                val rounded = ((raw / 25f).roundToInt() * 25).coerceIn(isoRange.first, isoRange.last)
                onSelectIso(rounded)
            },
            enabled = enabled,
            valueRange = isoRange.first.toFloat()..isoRange.last.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFFFFB703),
                activeTrackColor = Color(0xFFFFB703),
                inactiveTrackColor = Color(0xFF334155)
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("pro_iso_slider")
        )
    }
}

@Composable
private fun ShutterDrawerContent(
    currentLang: AppLanguage,
    capabilities: PhotoProCapabilities,
    settings: PhotoProSettings,
    telemetry: PhotoSensorTelemetry,
    enabled: Boolean,
    onSelectShutterNs: (Long?) -> Unit,
    onClose: () -> Unit
) {
    val presets = remember(capabilities) {
        PhotoProCapabilityResolver.supportedShutterPresets(capabilities)
    }
    val expRange = capabilities.exposureTimeRangeNs
    val currentLabel = settings.manualShutterNs?.let { PhotoProCapabilityResolver.formatShutterSpeed(it) }
        ?: Strings.get(currentLang, "pro_auto_label")

    val statusText = when {
        !capabilities.isManualShutterSupported || expRange == null || presets.isEmpty() ->
            Strings.get(currentLang, "pro_sensor_manual_unavailable")
        settings.manualShutterNs != null && telemetry.isManualExposureConfirmed ->
            Strings.get(currentLang, "pro_manual_confirmed")
        else ->
            "${PhotoProCapabilityResolver.formatShutterSpeed(expRange.first)} – ${PhotoProCapabilityResolver.formatShutterSpeed(expRange.last)}"
    }

    DrawerHeaderRow(
        title = "${Strings.get(currentLang, "pro_shutter")}: $currentLabel",
        statusText = statusText,
        statusColor = if (capabilities.isManualShutterSupported) {
            if (settings.manualShutterNs != null && telemetry.isManualExposureConfirmed) Color(0xFF00E676) else Color(0xFF94A3B8)
        } else {
            Color(0xFFFFB703)
        },
        onClose = onClose
    )

    if (!capabilities.isManualShutterSupported || presets.isEmpty()) {
        Text(
            text = "${Strings.get(currentLang, "pro_hardware_level")}: ${capabilities.hardwareLevel.label} • ${Strings.get(currentLang, "unsupported")}",
            color = Color(0xFF94A3B8),
            fontSize = 11.sp
        )
        return
    }

    val targetNs = settings.manualShutterNs ?: telemetry.appliedExposureTimeNs ?: presets[presets.size / 2]
    val closestIndex = presets.indices.minByOrNull { kotlin.math.abs(presets[it] - targetNs) } ?: 0

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            AutoModeSmallChip(
                label = Strings.get(currentLang, "pro_auto_label"),
                isActive = settings.manualShutterNs == null,
                enabled = enabled,
                onClick = { onSelectShutterNs(null) },
                testTag = "pro_shutter_auto_chip"
            )
        }
        items(presets) { presetNs ->
            val isSel = settings.manualShutterNs == presetNs
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSel) Color(0xFFFFB703) else Color(0xFF1E293B),
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = enabled) { onSelectShutterNs(presetNs) }
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = PhotoProCapabilityResolver.formatShutterSpeed(presetNs),
                        color = if (isSel) Color(0xFF0F172A) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (isSel) FontWeight.Black else FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (presets.size > 1) {
        Slider(
            value = closestIndex.toFloat(),
            onValueChange = { idx ->
                val clamped = idx.roundToInt().coerceIn(0, presets.lastIndex)
                onSelectShutterNs(presets[clamped])
            },
            enabled = enabled,
            valueRange = 0f..presets.lastIndex.toFloat(),
            steps = (presets.size - 2).coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFFFFB703),
                activeTrackColor = Color(0xFFFFB703),
                inactiveTrackColor = Color(0xFF334155)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pro_shutter_slider")
        )
    }
}

@Composable
private fun FocusDrawerContent(
    currentLang: AppLanguage,
    capabilities: PhotoProCapabilities,
    settings: PhotoProSettings,
    telemetry: PhotoSensorTelemetry,
    enabled: Boolean,
    onSelectFocusDiopters: (Float?) -> Unit,
    onClose: () -> Unit
) {
    val maxDiopters = capabilities.minFocusDistanceDiopters
    val currentLabel = settings.manualFocusDiopters?.let {
        "${PhotoProCapabilityResolver.formatFocusDistance(it)} (${String.format(Locale.US, "%.2f D", it)})"
    } ?: "AF"

    val hyperfocalNote = if (capabilities.hyperfocalDistanceDiopters > 0f) {
        " • HF ${PhotoProCapabilityResolver.formatFocusDistance(capabilities.hyperfocalDistanceDiopters)}"
    } else ""

    val statusText = when {
        !capabilities.isManualFocusSupported || maxDiopters <= 0f ->
            Strings.get(currentLang, "pro_fixed_focus")
        settings.manualFocusDiopters != null && telemetry.isManualFocusConfirmed ->
            "${Strings.get(currentLang, "pro_manual_confirmed")}$hyperfocalNote"
        else ->
            "0.00 D (∞) – ${String.format(Locale.US, "%.2f D", maxDiopters)}$hyperfocalNote"
    }

    DrawerHeaderRow(
        title = "${Strings.get(currentLang, "pro_focus")}: $currentLabel",
        statusText = statusText,
        statusColor = if (capabilities.isManualFocusSupported) {
            if (settings.manualFocusDiopters != null && telemetry.isManualFocusConfirmed) Color(0xFF00E676) else Color(0xFF94A3B8)
        } else {
            Color(0xFFFFB703)
        },
        onClose = onClose
    )

    if (!capabilities.isManualFocusSupported || maxDiopters <= 0f) {
        return
    }

    val currentDiopters = (settings.manualFocusDiopters ?: telemetry.appliedFocusDiopters ?: 0f)
        .coerceIn(0f, maxDiopters)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AutoModeSmallChip(
            label = "AF",
            isActive = settings.manualFocusDiopters == null,
            enabled = enabled,
            onClick = { onSelectFocusDiopters(null) },
            testTag = "pro_focus_auto_chip"
        )
        Text(text = "∞", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Slider(
            value = currentDiopters,
            onValueChange = { value ->
                onSelectFocusDiopters(value.coerceIn(0f, maxDiopters))
            },
            enabled = enabled,
            valueRange = 0f..maxDiopters,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF38BDF8),
                activeTrackColor = Color(0xFF38BDF8),
                inactiveTrackColor = Color(0xFF334155)
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("pro_focus_slider")
        )
        Text(
            text = PhotoProCapabilityResolver.formatFocusDistance(maxDiopters),
            color = Color(0xFF94A3B8),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun WhiteBalanceDrawerContent(
    currentLang: AppLanguage,
    capabilities: PhotoProCapabilities,
    settings: PhotoProSettings,
    enabled: Boolean,
    onSelectWhiteBalance: (PhotoWhiteBalanceMode) -> Unit,
    onClose: () -> Unit
) {
    DrawerHeaderRow(
        title = "${Strings.get(currentLang, "pro_wb")}: ${Strings.get(currentLang, settings.whiteBalance.labelKey)}",
        statusText = if (!capabilities.isKelvinManualWbSupported) {
            Strings.get(currentLang, "pro_kelvin_unsupported")
        } else null,
        statusColor = Color(0xFF94A3B8),
        onClose = onClose
    )

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(PhotoWhiteBalanceMode.entries) { wb ->
            val isSupported = capabilities.supportedWhiteBalanceModes.contains(wb)
            val isSelected = settings.whiteBalance == wb
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when {
                    isSelected -> Color(0xFF38BDF8)
                    isSupported -> Color(0xFF1E293B)
                    else -> Color(0xFF090D16)
                },
                border = BorderStroke(
                    1.dp,
                    if (isSelected) Color(0xFF38BDF8) else Color(0xFF334155)
                ),
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = enabled && isSupported) {
                        onSelectWhiteBalance(wb)
                    }
                    .testTag("pro_wb_option_${wb.name.lowercase(Locale.US)}")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = Strings.get(currentLang, wb.labelKey) +
                            if (!isSupported) " (${Strings.get(currentLang, "unsupported")})" else "",
                        color = when {
                            isSelected -> Color(0xFF0F172A)
                            isSupported -> Color.White
                            else -> Color(0xFF64748B)
                        },
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoModeSmallChip(
    label: String,
    isActive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isActive) Color(0xFF38BDF8) else Color(0xFF1E293B),
        border = BorderStroke(1.dp, if (isActive) Color(0xFF38BDF8) else Color(0xFF475569)),
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (isActive) Color(0xFF0F172A) else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}
