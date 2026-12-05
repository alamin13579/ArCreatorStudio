package com.alaminitbd.onecreatorsoft.ui.camera

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShutterSpeed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.camera.VideoControlMode
import com.alaminitbd.onecreatorsoft.camera.VideoProCapabilityResolver
import com.alaminitbd.onecreatorsoft.camera.VideoProControlStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProSupportStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetryConfirmStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationState
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.theme.BorderDark
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryUtilityAccent
import com.alaminitbd.onecreatorsoft.ui.theme.CreateFabGradient
import com.alaminitbd.onecreatorsoft.ui.theme.HeaderGradient
import com.alaminitbd.onecreatorsoft.ui.theme.NeonCyan
import com.alaminitbd.onecreatorsoft.ui.theme.NeonGreen
import com.alaminitbd.onecreatorsoft.ui.theme.NeonRed
import com.alaminitbd.onecreatorsoft.ui.theme.PrimaryDark
import com.alaminitbd.onecreatorsoft.ui.theme.SecondaryDark
import com.alaminitbd.onecreatorsoft.ui.theme.SurfaceCardDark
import com.alaminitbd.onecreatorsoft.ui.theme.SurfaceDark
import com.alaminitbd.onecreatorsoft.ui.theme.SurfaceElevatedDark
import com.alaminitbd.onecreatorsoft.ui.theme.TertiaryDark
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class VideoProDrawerTab {
    NONE,
    ISO,
    SHUTTER,
    FOCUS,
    WB
}

/**
 * Full Video Pro Controls Panel for Camera Studio Video Mode.
 * Exposes Task B/C capabilities cleanly with honest capability gating, FPS-bounded shutter range,
 * requested vs effective vs confirmed telemetry readouts, lock mutual exclusion, and Reset to AUTO.
 */
@Composable
fun VideoProControlsPanel(
    currentLang: AppLanguage,
    videoProUi: VideoProUiState,
    stabilizationState: VideoStabilizationState,
    activeFrameRate: FrameRate,
    enabled: Boolean,
    onSelectControlMode: (VideoControlMode) -> Unit,
    onSelectIso: (Int?) -> Unit,
    onSelectShutterNs: (Long?) -> Unit,
    onSelectFocusDiopters: (Float?) -> Unit,
    onSelectWhiteBalance: (VideoProWhiteBalanceMode) -> Unit,
    onToggleAeLock: (Boolean) -> Unit,
    onToggleAfLock: (Boolean) -> Unit,
    onResetToAuto: () -> Unit,
    onClosePanel: () -> Unit,
    modifier: Modifier = Modifier,
    initialDrawerTab: VideoProDrawerTab = VideoProDrawerTab.ISO
) {
    val capabilities = videoProUi.capabilities
    val effective = videoProUi.effectiveSettings
    val saved = videoProUi.savedSettings
    val telemetry = videoProUi.telemetry
    val isProMode = videoProUi.controlMode == VideoControlMode.PRO

    var activeDrawer by remember { mutableStateOf(initialDrawerTab) }
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    val manualExposureActive = effective.manualIso != null || effective.manualShutterNs != null
    val manualFocusActive = effective.manualFocusDiopters != null
    val controlsInteractable = enabled && isProMode && videoProUi.isAnyProControlSupported

    val aeLockDisabledReason: String? = when {
        !capabilities.isAeLockSupported -> Strings.get(currentLang, "video_pro_ae_lock_unsupported")
        manualExposureActive -> Strings.get(currentLang, "video_pro_ae_lock_disabled_manual")
        else -> null
    }
    val afLockDisabledReason: String? = when {
        !capabilities.isAfLockSupported -> Strings.get(currentLang, "video_pro_af_lock_unsupported")
        manualFocusActive -> Strings.get(currentLang, "video_pro_af_lock_disabled_manual")
        else -> null
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            containerColor = SurfaceDark,
            titleContentColor = Color.White,
            textContentColor = Color(0xFFCBD5E1),
            title = {
                Text(
                    text = Strings.get(currentLang, "video_pro_reset_confirm_title"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Text(
                    text = Strings.get(currentLang, "video_pro_reset_confirm_message"),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirmDialog = false
                        onResetToAuto()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = TertiaryDark),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("video_pro_reset_confirm_button")
                ) {
                    Text(
                        text = Strings.get(currentLang, "video_pro_reset_confirm_cta"),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetConfirmDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFCBD5E1)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("video_pro_reset_cancel_button")
                ) {
                    Text(Strings.get(currentLang, "cancel"))
                }
            },
            modifier = Modifier.testTag("video_pro_reset_dialog")
        )
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SurfaceDark.copy(alpha = 0.94f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(listOf(PrimaryDark.copy(alpha = 0.65f), SecondaryDark.copy(alpha = 0.65f)))
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("video_pro_controls_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Header: Lens Context, HW Level, Probe Status, Close
            VideoProPanelHeader(
                currentLang = currentLang,
                videoProUi = videoProUi,
                onClosePanel = onClosePanel
            )

            // 2. AUTO / PRO Mode Selector Strip inside Panel
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceCardDark,
                    border = BorderStroke(1.dp, BorderDark)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(VideoControlMode.AUTO, VideoControlMode.PRO).forEach { mode ->
                            val isSelected = videoProUi.controlMode == mode
                            val labelKey = if (mode == VideoControlMode.AUTO) "pro_mode_auto" else "pro_mode_pro"
                            val tag = if (mode == VideoControlMode.AUTO) {
                                "video_pro_panel_auto_btn"
                            } else {
                                "video_pro_panel_pro_btn"
                            }
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .let { m ->
                                        when {
                                            isSelected && mode == VideoControlMode.PRO -> m.background(
                                                Brush.horizontalGradient(CreateFabGradient)
                                            )
                                            isSelected -> m.background(PrimaryDark)
                                            else -> m
                                        }
                                    }
                                    .clickable(enabled = enabled) { onSelectControlMode(mode) }
                                    .padding(horizontal = 16.dp)
                                    .testTag(tag),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = Strings.get(currentLang, labelKey),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }
                }

                // Reset to AUTO Button
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceCardDark,
                    border = BorderStroke(1.dp, TertiaryDark.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = enabled) { showResetConfirmDialog = true }
                        .testTag("video_pro_reset_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = Strings.get(currentLang, "pro_reset_auto"),
                            tint = TertiaryDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = Strings.get(currentLang, "pro_reset_auto"),
                            color = TertiaryDark,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 3. Probing / Unsupported / Fallback / Partial Notices
            VideoProStatusNoticesSection(
                currentLang = currentLang,
                videoProUi = videoProUi
            )

            // 4. Horizontal Control Tabs (ISO, Shutter, Focus, WB, AE-L, AF-L)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_pro_tabs_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    val isoLabel = effective.manualIso?.let { "$it" } ?: Strings.get(currentLang, "pro_auto_label")
                    VideoProTabChip(
                        title = Strings.get(currentLang, "pro_iso"),
                        value = isoLabel,
                        isSelected = activeDrawer == VideoProDrawerTab.ISO,
                        isActiveOverride = effective.manualIso != null,
                        isSupported = capabilities.isManualIsoSupported,
                        confirmStatus = telemetry.isoConfirmStatus,
                        icon = Icons.Default.Tune,
                        tag = "video_pro_tab_iso",
                        onClick = {
                            activeDrawer = if (activeDrawer == VideoProDrawerTab.ISO) {
                                VideoProDrawerTab.NONE
                            } else {
                                VideoProDrawerTab.ISO
                            }
                        }
                    )
                }

                item {
                    val shutterLabel = effective.manualShutterNs?.let {
                        VideoProCapabilityResolver.formatShutterSpeed(it)
                    } ?: Strings.get(currentLang, "pro_auto_label")
                    VideoProTabChip(
                        title = Strings.get(currentLang, "pro_shutter"),
                        value = shutterLabel,
                        isSelected = activeDrawer == VideoProDrawerTab.SHUTTER,
                        isActiveOverride = effective.manualShutterNs != null,
                        isSupported = capabilities.isManualShutterSupported,
                        confirmStatus = telemetry.shutterConfirmStatus,
                        icon = Icons.Default.ShutterSpeed,
                        tag = "video_pro_tab_shutter",
                        onClick = {
                            activeDrawer = if (activeDrawer == VideoProDrawerTab.SHUTTER) {
                                VideoProDrawerTab.NONE
                            } else {
                                VideoProDrawerTab.SHUTTER
                            }
                        }
                    )
                }

                item {
                    val focusLabel = effective.manualFocusDiopters?.let {
                        VideoProCapabilityResolver.formatFocusDistance(it)
                    } ?: "AF"
                    VideoProTabChip(
                        title = Strings.get(currentLang, "pro_focus"),
                        value = focusLabel,
                        isSelected = activeDrawer == VideoProDrawerTab.FOCUS,
                        isActiveOverride = effective.manualFocusDiopters != null,
                        isSupported = capabilities.isManualFocusSupported,
                        confirmStatus = telemetry.focusConfirmStatus,
                        icon = Icons.Default.CenterFocusStrong,
                        tag = "video_pro_tab_focus",
                        onClick = {
                            activeDrawer = if (activeDrawer == VideoProDrawerTab.FOCUS) {
                                VideoProDrawerTab.NONE
                            } else {
                                VideoProDrawerTab.FOCUS
                            }
                        }
                    )
                }

                item {
                    VideoProTabChip(
                        title = Strings.get(currentLang, "pro_wb"),
                        value = Strings.get(currentLang, effective.whiteBalance.labelKey),
                        isSelected = activeDrawer == VideoProDrawerTab.WB,
                        isActiveOverride = effective.whiteBalance != VideoProWhiteBalanceMode.AUTO,
                        isSupported = capabilities.supportedWhiteBalanceModes.isNotEmpty(),
                        confirmStatus = telemetry.whiteBalanceConfirmStatus,
                        icon = Icons.Default.WbSunny,
                        tag = "video_pro_tab_wb",
                        onClick = {
                            activeDrawer = if (activeDrawer == VideoProDrawerTab.WB) {
                                VideoProDrawerTab.NONE
                            } else {
                                VideoProDrawerTab.WB
                            }
                        }
                    )
                }

                item {
                    val aeLockEnabled = controlsInteractable && capabilities.isAeLockSupported && !manualExposureActive
                    VideoProLockButton(
                        label = Strings.get(currentLang, "pro_ae_lock"),
                        locked = effective.aeLocked,
                        enabled = aeLockEnabled,
                        confirmStatus = telemetry.aeLockConfirmStatus,
                        tag = "video_pro_ae_lock_button",
                        onClick = { onToggleAeLock(!effective.aeLocked) }
                    )
                }

                item {
                    val afLockEnabled = controlsInteractable && capabilities.isAfLockSupported && !manualFocusActive
                    VideoProLockButton(
                        label = Strings.get(currentLang, "pro_af_lock"),
                        locked = effective.afLocked,
                        enabled = afLockEnabled,
                        confirmStatus = telemetry.afLockConfirmStatus,
                        tag = "video_pro_af_lock_button",
                        onClick = { onToggleAfLock(!effective.afLocked) }
                    )
                }
            }

            // Mutual Exclusion / Unsupported Lock Explanations (never silent!)
            if (isProMode && (aeLockDisabledReason != null || afLockDisabledReason != null)) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.testTag("video_pro_lock_explanations")
                ) {
                    aeLockDisabledReason?.let { reason ->
                        Text(
                            text = "• $reason",
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp
                        )
                    }
                    afLockDisabledReason?.let { reason ->
                        Text(
                            text = "• $reason",
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp
                        )
                    }
                }
            }

            // 5. Active Parameter Drawer
            AnimatedVisibility(
                visible = activeDrawer != VideoProDrawerTab.NONE,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceCardDark,
                    border = BorderStroke(1.dp, BorderDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when (activeDrawer) {
                        VideoProDrawerTab.ISO -> VideoProIsoDrawer(
                            currentLang = currentLang,
                            videoProUi = videoProUi,
                            enabled = controlsInteractable,
                            onSelectIso = onSelectIso
                        )
                        VideoProDrawerTab.SHUTTER -> VideoProShutterDrawer(
                            currentLang = currentLang,
                            videoProUi = videoProUi,
                            activeFrameRate = activeFrameRate,
                            enabled = controlsInteractable,
                            onSelectShutterNs = onSelectShutterNs
                        )
                        VideoProDrawerTab.FOCUS -> VideoProFocusDrawer(
                            currentLang = currentLang,
                            videoProUi = videoProUi,
                            enabled = controlsInteractable,
                            onSelectFocusDiopters = onSelectFocusDiopters
                        )
                        VideoProDrawerTab.WB -> VideoProWhiteBalanceDrawer(
                            currentLang = currentLang,
                            videoProUi = videoProUi,
                            enabled = enabled && (isProMode || saved.controlMode == VideoControlMode.PRO),
                            onSelectWhiteBalance = onSelectWhiteBalance
                        )
                        VideoProDrawerTab.NONE -> {}
                    }
                }
            }

            // 6. Stabilization & Sync Footer Summary
            HorizontalDivider(color = BorderDark)
            val stabTypeKey = when (stabilizationState.selectedType) {
                com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType.OFF -> "video_stab_off"
                com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType.OPTICAL -> "video_stab_optical_label"
                com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType.ELECTRONIC -> "video_stab_electronic"
                com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType.AUTO -> "video_stab_auto"
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${Strings.get(currentLang, "video_stab_title")}: ${
                        Strings.get(currentLang, stabTypeKey)
                    }",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${activeFrameRate.label} · ${capabilities.hardwareLevel.label}",
                    color = CategoryUtilityAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun VideoProPanelHeader(
    currentLang: AppLanguage,
    videoProUi: VideoProUiState,
    onClosePanel: () -> Unit
) {
    val caps = videoProUi.capabilities
    val lensLabel = if (caps.lensFacing == CameraLensFacing.FRONT) {
        Strings.get(currentLang, "video_pro_lens_front")
    } else {
        Strings.get(currentLang, "video_pro_lens_back")
    }
    val probeText = when {
        !videoProUi.isCapabilityProbeCompleted -> Strings.get(currentLang, "video_pro_probing_caps")
        caps.probeSucceeded -> Strings.get(currentLang, "video_pro_probe_ready")
        else -> Strings.get(currentLang, "video_pro_probe_failed")
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.linearGradient(HeaderGradient)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = TertiaryDark,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column {
                Text(
                    text = Strings.get(currentLang, "video_pro_title"),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = lensLabel,
                        color = CategoryUtilityAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "•",
                        color = Color(0xFF64748B),
                        fontSize = 10.sp
                    )
                    Text(
                        text = probeText,
                        color = if (caps.probeSucceeded) NeonGreen else TertiaryDark,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        IconButton(
            onClick = onClosePanel,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(SurfaceCardDark)
                .testTag("video_pro_close_button")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = Strings.get(currentLang, "video_pro_close_panel"),
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun VideoProStatusNoticesSection(
    currentLang: AppLanguage,
    videoProUi: VideoProUiState
) {
    val caps = videoProUi.capabilities

    if (!videoProUi.isCapabilityProbeCompleted) {
        NoticeBannerCard(
            text = Strings.get(currentLang, "video_pro_probing_caps"),
            accent = CategoryUtilityAccent,
            icon = Icons.Default.Info,
            tag = "video_pro_probing_notice"
        )
    } else if (!caps.probeSucceeded) {
        NoticeBannerCard(
            text = Strings.get(currentLang, "video_pro_probe_failed"),
            accent = TertiaryDark,
            icon = Icons.Default.Warning,
            tag = "video_pro_probe_failed_banner"
        )
    } else if (!videoProUi.isAnyProControlSupported && videoProUi.controlMode == VideoControlMode.PRO) {
        NoticeBannerCard(
            text = Strings.get(currentLang, "video_pro_no_controls_supported"),
            accent = TertiaryDark,
            icon = Icons.Default.Warning,
            tag = "video_pro_unsupported_banner"
        )
    }

    if (videoProUi.didFallbackToAuto || videoProUi.controlStatus == VideoProControlStatus.FALLBACK_AUTO) {
        val msg = videoProUi.lastErrorNotice?.takeIf { it.isNotBlank() }
            ?: Strings.get(currentLang, "video_pro_fallback_auto_banner")
        NoticeBannerCard(
            text = msg,
            accent = TertiaryDark,
            icon = Icons.Default.Warning,
            tag = "video_pro_fallback_banner"
        )
    } else if (videoProUi.controlStatus == VideoProControlStatus.PRO_PARTIAL_FALLBACK ||
        videoProUi.statusNotices.isNotEmpty()
    ) {
        val msg = videoProUi.statusNotices.firstOrNull()
            ?: Strings.get(currentLang, "video_pro_partial_fallback_banner")
        NoticeBannerCard(
            text = msg,
            accent = CategoryUtilityAccent,
            icon = Icons.Default.Info,
            tag = "video_pro_partial_notice_banner"
        )
    }
}

@Composable
private fun NoticeBannerCard(
    text: String,
    accent: Color,
    icon: ImageVector,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                color = Color.White,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun VideoProTabChip(
    title: String,
    value: String,
    isSelected: Boolean,
    isActiveOverride: Boolean,
    isSupported: Boolean,
    confirmStatus: VideoProTelemetryConfirmStatus,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    val borderColor = when {
        isSelected -> NeonCyan
        isActiveOverride -> TertiaryDark
        !isSupported -> BorderDark.copy(alpha = 0.6f)
        else -> BorderDark
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) SurfaceElevatedDark else SurfaceCardDark,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = when {
                        !isSupported -> Color(0xFF64748B)
                        isActiveOverride -> TertiaryDark
                        isSelected -> NeonCyan
                        else -> Color(0xFFCBD5E1)
                    },
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = title,
                    color = if (!isSupported) Color(0xFF64748B) else Color(0xFF94A3B8),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (isActiveOverride) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(telemetryConfirmColor(confirmStatus))
                    )
                }
            }
            Text(
                text = value,
                color = when {
                    !isSupported -> Color(0xFF64748B)
                    isActiveOverride -> TertiaryDark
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
private fun VideoProLockButton(
    label: String,
    locked: Boolean,
    enabled: Boolean,
    confirmStatus: VideoProTelemetryConfirmStatus,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            locked -> TertiaryDark.copy(alpha = 0.2f)
            enabled -> SurfaceCardDark
            else -> SurfaceDark
        },
        border = BorderStroke(
            1.dp,
            when {
                locked -> TertiaryDark
                enabled -> BorderDark
                else -> BorderDark.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onClick() }
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (locked) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = label,
                tint = when {
                    locked -> TertiaryDark
                    enabled -> Color.White
                    else -> Color(0xFF64748B)
                },
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = when {
                    locked -> TertiaryDark
                    enabled -> Color.White
                    else -> Color(0xFF64748B)
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            if (locked) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(telemetryConfirmColor(confirmStatus))
                )
            }
        }
    }
}

@Composable
private fun VideoProIsoDrawer(
    currentLang: AppLanguage,
    videoProUi: VideoProUiState,
    enabled: Boolean,
    onSelectIso: (Int?) -> Unit
) {
    val caps = videoProUi.capabilities
    val saved = videoProUi.savedSettings
    val effective = videoProUi.effectiveSettings
    val telemetry = videoProUi.telemetry
    val isoRange = caps.isoRange

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .testTag("video_pro_drawer_iso"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!caps.isManualIsoSupported || isoRange == null) {
            UnsupportedAxisNotice(
                text = Strings.get(currentLang, "pro_sensor_manual_unavailable"),
                tag = "video_pro_iso_unsupported_notice"
            )
            return
        }

        val currentEffectiveIso = effective.manualIso ?: telemetry.observedIso ?: isoRange.first
        var sliderIso by remember(effective.manualIso, isoRange) {
            mutableFloatStateOf(currentEffectiveIso.toFloat().coerceIn(isoRange.first.toFloat(), isoRange.last.toFloat()))
        }
        var lastSentIso by remember { mutableIntStateOf(effective.manualIso ?: -1) }
        LaunchedEffect(effective.manualIso) {
            effective.manualIso?.let {
                sliderIso = it.toFloat().coerceIn(isoRange.first.toFloat(), isoRange.last.toFloat())
                lastSentIso = it
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${Strings.get(currentLang, "pro_iso")} (${isoRange.first}–${isoRange.last})",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            AutoAxisChip(
                label = Strings.get(currentLang, "pro_auto_label"),
                selected = effective.manualIso == null,
                enabled = enabled,
                tag = "video_pro_iso_auto_chip",
                onClick = {
                    lastSentIso = -1
                    onSelectIso(null)
                }
            )
        }

        RequestedEffectiveConfirmedRow(
            currentLang = currentLang,
            requested = saved.manualIso?.toString() ?: Strings.get(currentLang, "pro_auto_label"),
            effective = effective.manualIso?.toString() ?: Strings.get(currentLang, "pro_auto_label"),
            confirmed = telemetry.observedIso?.toString() ?: "--",
            confirmStatus = telemetry.isoConfirmStatus,
            confirmTag = "video_pro_iso_confirm_badge"
        )

        Slider(
            value = sliderIso,
            onValueChange = { raw ->
                sliderIso = raw
                val rounded = raw.roundToInt().coerceIn(isoRange.first, isoRange.last)
                if (rounded != lastSentIso) {
                    lastSentIso = rounded
                    onSelectIso(rounded)
                }
            },
            valueRange = isoRange.first.toFloat()..isoRange.last.toFloat(),
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = TertiaryDark,
                activeTrackColor = PrimaryDark,
                inactiveTrackColor = BorderDark
            ),
            modifier = Modifier.testTag("video_pro_iso_slider")
        )

        if (effective.manualIso != null && effective.manualShutterNs == null) {
            Text(
                text = "• ${Strings.get(currentLang, "video_pro_auto_assisted_companion")}",
                color = CategoryUtilityAccent,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun VideoProShutterDrawer(
    currentLang: AppLanguage,
    videoProUi: VideoProUiState,
    activeFrameRate: FrameRate,
    enabled: Boolean,
    onSelectShutterNs: (Long?) -> Unit
) {
    val caps = videoProUi.capabilities
    val saved = videoProUi.savedSettings
    val effective = videoProUi.effectiveSettings
    val telemetry = videoProUi.telemetry
    val expRange = caps.effectiveExposureTimeRangeNs

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .testTag("video_pro_drawer_shutter"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!caps.isManualShutterSupported || expRange == null) {
            UnsupportedAxisNotice(
                text = Strings.get(currentLang, "pro_sensor_manual_unavailable"),
                tag = "video_pro_shutter_unsupported_notice"
            )
            return
        }

        val currentEffectiveNs = effective.manualShutterNs ?: telemetry.observedExposureTimeNs ?: expRange.last
        var sliderFrac by remember(effective.manualShutterNs, expRange) {
            val span = (expRange.last - expRange.first).coerceAtLeast(1L).toFloat()
            val clamped = currentEffectiveNs.coerceIn(expRange.first, expRange.last)
            mutableFloatStateOf(((clamped - expRange.first) / span).coerceIn(0f, 1f))
        }
        var lastSentShutter by remember { mutableLongStateOf(effective.manualShutterNs ?: -1L) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = Strings.get(currentLang, "pro_shutter"),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${Strings.get(currentLang, "video_pro_fps_shutter_ceiling")} (${activeFrameRate.fps} FPS · max ${
                        VideoProCapabilityResolver.formatShutterSpeed(caps.maxExposureTimeForFpsNs)
                    })",
                    color = CategoryUtilityAccent,
                    fontSize = 10.sp,
                    modifier = Modifier.testTag("video_pro_shutter_fps_notice")
                )
            }
            AutoAxisChip(
                label = Strings.get(currentLang, "pro_auto_label"),
                selected = effective.manualShutterNs == null,
                enabled = enabled,
                tag = "video_pro_shutter_auto_chip",
                onClick = {
                    lastSentShutter = -1L
                    onSelectShutterNs(null)
                }
            )
        }

        RequestedEffectiveConfirmedRow(
            currentLang = currentLang,
            requested = saved.manualShutterNs?.let { VideoProCapabilityResolver.formatShutterSpeed(it) }
                ?: Strings.get(currentLang, "pro_auto_label"),
            effective = effective.manualShutterNs?.let { VideoProCapabilityResolver.formatShutterSpeed(it) }
                ?: Strings.get(currentLang, "pro_auto_label"),
            confirmed = telemetry.observedExposureTimeNs?.let { VideoProCapabilityResolver.formatShutterSpeed(it) }
                ?: "--",
            confirmStatus = telemetry.shutterConfirmStatus,
            confirmTag = "video_pro_shutter_confirm_badge"
        )

        if (caps.supportedShutterPresetsNs.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(caps.supportedShutterPresetsNs) { presetNs ->
                    val isSelected = effective.manualShutterNs == presetNs
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) TertiaryDark else SurfaceElevatedDark,
                        border = BorderStroke(1.dp, if (isSelected) TertiaryDark else BorderDark),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = enabled) {
                                lastSentShutter = presetNs
                                onSelectShutterNs(presetNs)
                            }
                            .testTag("video_pro_shutter_preset_$presetNs")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = VideoProCapabilityResolver.formatShutterSpeed(presetNs),
                                color = if (isSelected) Color(0xFF0F172A) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        Slider(
            value = sliderFrac,
            onValueChange = { frac ->
                sliderFrac = frac
                val span = (expRange.last - expRange.first).coerceAtLeast(1L)
                val targetNs = (expRange.first + (span * frac.toDouble()).roundToLong())
                    .coerceIn(expRange.first, expRange.last)
                if (targetNs != lastSentShutter) {
                    lastSentShutter = targetNs
                    onSelectShutterNs(targetNs)
                }
            },
            valueRange = 0f..1f,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = TertiaryDark,
                activeTrackColor = PrimaryDark,
                inactiveTrackColor = BorderDark
            ),
            modifier = Modifier.testTag("video_pro_shutter_slider")
        )

        if (effective.manualShutterNs != null && effective.manualIso == null) {
            Text(
                text = "• ${Strings.get(currentLang, "video_pro_auto_assisted_companion")}",
                color = CategoryUtilityAccent,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun VideoProFocusDrawer(
    currentLang: AppLanguage,
    videoProUi: VideoProUiState,
    enabled: Boolean,
    onSelectFocusDiopters: (Float?) -> Unit
) {
    val caps = videoProUi.capabilities
    val saved = videoProUi.savedSettings
    val effective = videoProUi.effectiveSettings
    val telemetry = videoProUi.telemetry

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .testTag("video_pro_drawer_focus"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!caps.isManualFocusSupported || caps.minFocusDistanceDiopters <= 0f) {
            val reasonKey = if (caps.isFixedFocus) {
                "pro_fixed_focus"
            } else {
                "video_pro_manual_focus_unsupported"
            }
            UnsupportedAxisNotice(
                text = Strings.get(currentLang, reasonKey),
                tag = "video_pro_focus_unsupported_notice"
            )
            return
        }

        val maxD = caps.minFocusDistanceDiopters
        var sliderDiopters by remember(effective.manualFocusDiopters, maxD) {
            mutableFloatStateOf((effective.manualFocusDiopters ?: 0f).coerceIn(0f, maxD))
        }
        var lastSentQuantized by remember {
            mutableIntStateOf(((effective.manualFocusDiopters ?: -1f) * 20f).roundToInt())
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = Strings.get(currentLang, "pro_focus"),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${Strings.get(currentLang, "video_pro_min_focus_label")}: ${
                        String.format(Locale.US, "%.2fD", maxD)
                    } (${VideoProCapabilityResolver.formatFocusDistance(maxD)})",
                    color = Color(0xFF94A3B8),
                    fontSize = 10.sp
                )
            }
            AutoAxisChip(
                label = "AF",
                selected = effective.manualFocusDiopters == null,
                enabled = enabled,
                tag = "video_pro_focus_auto_chip",
                onClick = {
                    lastSentQuantized = -1
                    onSelectFocusDiopters(null)
                }
            )
        }

        RequestedEffectiveConfirmedRow(
            currentLang = currentLang,
            requested = saved.manualFocusDiopters?.let { VideoProCapabilityResolver.formatFocusDistance(it) } ?: "AF",
            effective = effective.manualFocusDiopters?.let { VideoProCapabilityResolver.formatFocusDistance(it) } ?: "AF",
            confirmed = telemetry.observedFocusDiopters?.let { VideoProCapabilityResolver.formatFocusDistance(it) } ?: "--",
            confirmStatus = telemetry.focusConfirmStatus,
            confirmTag = "video_pro_focus_confirm_badge"
        )

        Slider(
            value = sliderDiopters,
            onValueChange = { raw ->
                val clamped = raw.coerceIn(0f, maxD)
                sliderDiopters = clamped
                val quantized = (clamped * 20f).roundToInt()
                if (quantized != lastSentQuantized) {
                    lastSentQuantized = quantized
                    onSelectFocusDiopters(quantized / 20f)
                }
            },
            valueRange = 0f..maxD,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = TertiaryDark,
                activeTrackColor = NeonCyan,
                inactiveTrackColor = BorderDark
            ),
            modifier = Modifier.testTag("video_pro_focus_slider")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "∞ (${Strings.get(currentLang, "video_pro_infinity_label")})",
                color = Color(0xFF94A3B8),
                fontSize = 10.sp
            )
            Text(
                text = "${Strings.get(currentLang, "video_pro_near_label")} (${
                    VideoProCapabilityResolver.formatFocusDistance(maxD)
                })",
                color = Color(0xFF94A3B8),
                fontSize = 10.sp
            )
        }

        if (effective.manualFocusDiopters != null) {
            Text(
                text = "• ${Strings.get(currentLang, "video_pro_tap_focus_manual_hint")}",
                color = CategoryUtilityAccent,
                fontSize = 10.sp
            )
        } else if (effective.afLocked) {
            Text(
                text = "• ${Strings.get(currentLang, "video_pro_tap_focus_aflock_hint")}",
                color = TertiaryDark,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun VideoProWhiteBalanceDrawer(
    currentLang: AppLanguage,
    videoProUi: VideoProUiState,
    enabled: Boolean,
    onSelectWhiteBalance: (VideoProWhiteBalanceMode) -> Unit
) {
    val caps = videoProUi.capabilities
    val effective = videoProUi.effectiveSettings
    val telemetry = videoProUi.telemetry

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .testTag("video_pro_drawer_wb"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = Strings.get(currentLang, "white_balance"),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = telemetryConfirmLabel(currentLang, telemetry.whiteBalanceConfirmStatus),
                color = telemetryConfirmColor(telemetry.whiteBalanceConfirmStatus),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("video_pro_wb_confirm_badge")
            )
        }

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("video_pro_wb_presets_row"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(VideoProWhiteBalanceMode.entries) { wbMode ->
                val isSupported = caps.supportedWhiteBalanceModes.contains(wbMode)
                val isSelected = effective.whiteBalance == wbMode
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        isSelected -> PrimaryDark
                        isSupported -> SurfaceElevatedDark
                        else -> SurfaceDark
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            isSelected -> NeonCyan
                            isSupported -> BorderDark
                            else -> BorderDark.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = enabled && isSupported) {
                            onSelectWhiteBalance(wbMode)
                        }
                        .testTag("video_pro_wb_${wbMode.name}")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = Strings.get(currentLang, wbMode.labelKey) +
                                if (!isSupported) " (${Strings.get(currentLang, "unsupported")})" else "",
                            color = when {
                                isSelected -> Color.White
                                isSupported -> Color(0xFFE2E8F0)
                                else -> Color(0xFF64748B)
                            },
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (caps.whiteBalanceSupport == VideoProSupportStatus.UNSUPPORTED ||
            caps.supportedWhiteBalanceModes.size <= 1
        ) {
            Text(
                text = "• ${Strings.get(currentLang, "video_pro_wb_auto_only")}",
                color = Color(0xFF94A3B8),
                fontSize = 10.sp
            )
        }

        // Explicit Kelvin WB unavailability note (never fake Kelvin slider on Camera2)
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SurfaceElevatedDark,
            border = BorderStroke(1.dp, BorderDark),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("video_pro_kelvin_unavailable_note")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = CategoryUtilityAccent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = Strings.get(currentLang, "pro_kelvin_unsupported"),
                    color = Color(0xFFCBD5E1),
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun AutoAxisChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) PrimaryDark else SurfaceElevatedDark,
        border = BorderStroke(1.dp, if (selected) NeonCyan else BorderDark),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onClick() }
            .testTag(tag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black
            )
        }
    }
}

@Composable
private fun RequestedEffectiveConfirmedRow(
    currentLang: AppLanguage,
    requested: String,
    effective: String,
    confirmed: String,
    confirmStatus: VideoProTelemetryConfirmStatus,
    confirmTag: String
) {
    val statusColor = telemetryConfirmColor(confirmStatus)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatPill(
            caption = Strings.get(currentLang, "video_pro_requested_label"),
            value = requested,
            accent = Color(0xFF94A3B8),
            modifier = Modifier.weight(1f)
        )
        StatPill(
            caption = Strings.get(currentLang, "video_pro_effective_label"),
            value = effective,
            accent = CategoryUtilityAccent,
            modifier = Modifier.weight(1f)
        )
        StatPill(
            caption = telemetryConfirmLabel(currentLang, confirmStatus),
            value = confirmed,
            accent = statusColor,
            modifier = Modifier
                .weight(1f)
                .testTag(confirmTag)
        )
    }
}

@Composable
private fun StatPill(
    caption: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = SurfaceElevatedDark,
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = caption,
                color = accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UnsupportedAxisNotice(
    text: String,
    tag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = null,
            tint = TertiaryDark,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            color = Color(0xFFCBD5E1),
            fontSize = 11.sp
        )
    }
}
