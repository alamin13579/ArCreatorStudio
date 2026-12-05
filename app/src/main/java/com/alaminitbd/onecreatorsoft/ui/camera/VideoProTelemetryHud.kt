package com.alaminitbd.onecreatorsoft.ui.camera

import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.camera.VideoControlMode
import com.alaminitbd.onecreatorsoft.camera.VideoProCapabilityResolver
import com.alaminitbd.onecreatorsoft.camera.VideoProControlStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetryConfirmStatus
import com.alaminitbd.onecreatorsoft.camera.VideoProTelemetrySnapshot
import com.alaminitbd.onecreatorsoft.camera.VideoProWhiteBalanceMode
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationState
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationStatus
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.theme.BorderDark
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryUtilityAccent
import com.alaminitbd.onecreatorsoft.ui.theme.CreateFabGradient
import com.alaminitbd.onecreatorsoft.ui.theme.NeonCyan
import com.alaminitbd.onecreatorsoft.ui.theme.NeonGreen
import com.alaminitbd.onecreatorsoft.ui.theme.NeonRed
import com.alaminitbd.onecreatorsoft.ui.theme.PrimaryDark
import com.alaminitbd.onecreatorsoft.ui.theme.SurfaceCardDark
import com.alaminitbd.onecreatorsoft.ui.theme.SurfaceDark
import com.alaminitbd.onecreatorsoft.ui.theme.TertiaryDark

/**
 * Compact CapCut-inspired AUTO / PRO selector pill and panel expand/collapse chip for Video Mode.
 */
@Composable
fun VideoAutoProModeTogglePill(
    currentLang: AppLanguage,
    controlMode: VideoControlMode,
    isPanelExpanded: Boolean,
    enabled: Boolean,
    onSelectMode: (VideoControlMode) -> Unit,
    onTogglePanelExpanded: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SurfaceDark.copy(alpha = 0.88f),
        border = BorderStroke(
            width = 1.dp,
            color = if (controlMode == VideoControlMode.PRO) TertiaryDark.copy(alpha = 0.65f) else BorderDark
        ),
        modifier = modifier.testTag("video_pro_mode_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(VideoControlMode.AUTO, VideoControlMode.PRO).forEach { mode ->
                val isSelected = controlMode == mode
                val labelKey = if (mode == VideoControlMode.AUTO) "pro_mode_auto" else "pro_mode_pro"
                val tag = if (mode == VideoControlMode.AUTO) "video_mode_auto_pill" else "video_mode_pro_pill"
                val pillModifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .let { base ->
                        when {
                            isSelected && mode == VideoControlMode.PRO -> base.background(
                                brush = Brush.horizontalGradient(CreateFabGradient)
                            )
                            isSelected -> base.background(PrimaryDark)
                            else -> base
                        }
                    }
                    .clickable(enabled = enabled) {
                        if (mode == VideoControlMode.PRO && controlMode == VideoControlMode.PRO) {
                            onTogglePanelExpanded()
                        } else {
                            onSelectMode(mode)
                        }
                    }
                    .testTag(tag)

                Box(
                    modifier = pillModifier,
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (mode == VideoControlMode.PRO) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = if (isSelected) TertiaryDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = Strings.get(currentLang, labelKey),
                            color = if (isSelected) Color.White else Color(0xFFCBD5E1),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
            }

            if (controlMode == VideoControlMode.PRO) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(SurfaceCardDark)
                        .clickable(enabled = enabled) { onTogglePanelExpanded() }
                        .testTag("video_pro_expand_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPanelExpanded) {
                            Icons.Default.KeyboardArrowDown
                        } else {
                            Icons.Default.KeyboardArrowUp
                        },
                        contentDescription = Strings.get(
                            currentLang,
                            if (isPanelExpanded) "video_pro_close_panel" else "video_pro_open_panel"
                        ),
                        tint = TertiaryDark,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Slim real-time Video Pro telemetry HUD strip backed strictly by CaptureResult observations.
 * Never displays CONFIRMED unless VideoProTelemetryTracker observed matching CaptureResult values.
 */
@Composable
fun VideoProLiveTelemetryHudStrip(
    currentLang: AppLanguage,
    videoProUi: VideoProUiState,
    stabilizationState: VideoStabilizationState,
    modifier: Modifier = Modifier
) {
    val telemetry = videoProUi.telemetry
    val effective = videoProUi.effectiveSettings
    val caps = videoProUi.capabilities
    val overallStatus = resolveOverallTelemetryConfirmStatus(videoProUi)
    val overallColor = telemetryConfirmColor(overallStatus)

    val isoText = telemetry.observedIso?.let { "ISO $it" }
        ?: effective.manualIso?.let { "ISO $it" }
        ?: "ISO --"

    val shutterText = VideoProCapabilityResolver.formatShutterSpeed(
        telemetry.observedExposureTimeNs ?: effective.manualShutterNs
    ).let { if (it == "Auto") "--" else it }

    val focusText = when {
        effective.afLocked -> Strings.get(currentLang, "pro_af_lock")
        effective.manualFocusDiopters != null -> VideoProCapabilityResolver.formatFocusDistance(
            telemetry.observedFocusDiopters ?: effective.manualFocusDiopters
        )
        else -> "AF"
    }

    val aeStateText = formatObservedAeState(currentLang, effective.aeLocked, effective.manualIso != null || effective.manualShutterNs != null, telemetry)
    val afStateText = formatObservedAfState(currentLang, effective.afLocked, effective.manualFocusDiopters != null, telemetry)
    val awbText = formatObservedAwbLabel(currentLang, effective.whiteBalance, telemetry)
    val stabText = formatStabilizationHudLabel(currentLang, stabilizationState)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, overallColor.copy(alpha = 0.6f)),
        modifier = modifier.testTag("video_pro_telemetry_hud")
    ) {
        LazyRow(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.testTag("video_pro_hud_overall_status")
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(overallColor)
                    )
                    Text(
                        text = telemetryConfirmLabel(currentLang, overallStatus),
                        color = overallColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            item {
                HudMetricChip(
                    label = "${Strings.get(currentLang, "pro_hardware_level")}: ${caps.hardwareLevel.label}",
                    accent = Color(0xFF94A3B8)
                )
            }

            item {
                HudMetricChip(
                    label = isoText,
                    badge = shortConfirmBadge(currentLang, telemetry.isoConfirmStatus),
                    accent = telemetryConfirmColor(telemetry.isoConfirmStatus),
                    tag = "video_pro_hud_iso"
                )
            }

            item {
                HudMetricChip(
                    label = shutterText,
                    badge = shortConfirmBadge(currentLang, telemetry.shutterConfirmStatus),
                    accent = telemetryConfirmColor(telemetry.shutterConfirmStatus),
                    tag = "video_pro_hud_shutter"
                )
            }

            item {
                HudMetricChip(
                    label = focusText,
                    badge = shortConfirmBadge(
                        currentLang,
                        if (effective.afLocked) telemetry.afLockConfirmStatus else telemetry.focusConfirmStatus
                    ),
                    accent = telemetryConfirmColor(
                        if (effective.afLocked) telemetry.afLockConfirmStatus else telemetry.focusConfirmStatus
                    ),
                    tag = "video_pro_hud_focus"
                )
            }

            item {
                HudMetricChip(
                    label = "${Strings.get(currentLang, "video_pro_hud_ae")}: $aeStateText",
                    accent = if (effective.aeLocked) TertiaryDark else CategoryUtilityAccent,
                    locked = effective.aeLocked,
                    tag = "video_pro_hud_ae"
                )
            }

            item {
                HudMetricChip(
                    label = "${Strings.get(currentLang, "video_pro_hud_af")}: $afStateText",
                    accent = if (effective.afLocked) TertiaryDark else NeonCyan,
                    locked = effective.afLocked,
                    tag = "video_pro_hud_af"
                )
            }

            item {
                HudMetricChip(
                    label = "${Strings.get(currentLang, "video_pro_hud_awb")}: $awbText",
                    accent = if (effective.whiteBalance != VideoProWhiteBalanceMode.AUTO) TertiaryDark else Color.White,
                    tag = "video_pro_hud_awb"
                )
            }

            item {
                HudMetricChip(
                    label = "${Strings.get(currentLang, "video_pro_hud_stab")}: $stabText",
                    accent = when (stabilizationState.effectiveStatus) {
                        VideoStabilizationStatus.CONFIRMED -> NeonGreen
                        VideoStabilizationStatus.CONFIGURED -> NeonCyan
                        else -> Color(0xFF94A3B8)
                    },
                    tag = "video_pro_hud_stab"
                )
            }
        }
    }
}

@Composable
private fun HudMetricChip(
    label: String,
    accent: Color,
    badge: String? = null,
    locked: Boolean = false,
    tag: String? = null
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SurfaceCardDark.copy(alpha = 0.9f),
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.35f)),
        modifier = if (tag != null) Modifier.testTag(tag) else Modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (locked) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(11.dp)
                )
            }
            Text(
                text = label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            if (!badge.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(1.dp))
                Text(
                    text = badge,
                    color = accent,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
        }
    }
}

fun resolveOverallTelemetryConfirmStatus(videoProUi: VideoProUiState): VideoProTelemetryConfirmStatus {
    val t = videoProUi.telemetry
    if (!t.hasReceivedAnyResult) {
        return if (videoProUi.controlStatus == VideoProControlStatus.AUTO ||
            !videoProUi.effectiveSettings.hasAnyManualOverride()
        ) {
            VideoProTelemetryConfirmStatus.UNKNOWN
        } else {
            VideoProTelemetryConfirmStatus.REQUESTED_PENDING
        }
    }
    val relevant = buildList {
        val eff = videoProUi.effectiveSettings
        if (eff.manualIso != null) add(t.isoConfirmStatus)
        if (eff.manualShutterNs != null) add(t.shutterConfirmStatus)
        if (eff.manualFocusDiopters != null) add(t.focusConfirmStatus)
        if (eff.aeLocked) add(t.aeLockConfirmStatus)
        if (eff.afLocked) add(t.afLockConfirmStatus)
        if (eff.whiteBalance != VideoProWhiteBalanceMode.AUTO) add(t.whiteBalanceConfirmStatus)
    }
    if (relevant.isEmpty()) {
        return VideoProTelemetryConfirmStatus.AUTO
    }
    return when {
        relevant.any { it == VideoProTelemetryConfirmStatus.MISMATCH } -> VideoProTelemetryConfirmStatus.MISMATCH
        relevant.any { it == VideoProTelemetryConfirmStatus.REQUESTED_PENDING } -> VideoProTelemetryConfirmStatus.REQUESTED_PENDING
        relevant.all { it == VideoProTelemetryConfirmStatus.CONFIRMED } -> VideoProTelemetryConfirmStatus.CONFIRMED
        relevant.any { it == VideoProTelemetryConfirmStatus.UNKNOWN } -> VideoProTelemetryConfirmStatus.UNKNOWN
        else -> VideoProTelemetryConfirmStatus.AUTO
    }
}

fun telemetryConfirmLabel(lang: AppLanguage, status: VideoProTelemetryConfirmStatus): String {
    val key = when (status) {
        VideoProTelemetryConfirmStatus.CONFIRMED -> "video_pro_status_confirmed"
        VideoProTelemetryConfirmStatus.REQUESTED_PENDING -> "video_pro_status_pending"
        VideoProTelemetryConfirmStatus.MISMATCH -> "video_pro_status_mismatch"
        VideoProTelemetryConfirmStatus.AUTO -> "video_pro_status_auto"
        VideoProTelemetryConfirmStatus.UNKNOWN -> "video_pro_status_unknown"
    }
    return Strings.get(lang, key)
}

fun telemetryConfirmColor(status: VideoProTelemetryConfirmStatus): Color = when (status) {
    VideoProTelemetryConfirmStatus.CONFIRMED -> NeonGreen
    VideoProTelemetryConfirmStatus.REQUESTED_PENDING -> TertiaryDark
    VideoProTelemetryConfirmStatus.MISMATCH -> NeonRed
    VideoProTelemetryConfirmStatus.AUTO -> CategoryUtilityAccent
    VideoProTelemetryConfirmStatus.UNKNOWN -> Color(0xFF94A3B8)
}

private fun shortConfirmBadge(lang: AppLanguage, status: VideoProTelemetryConfirmStatus): String? = when (status) {
    VideoProTelemetryConfirmStatus.CONFIRMED -> "✓"
    VideoProTelemetryConfirmStatus.REQUESTED_PENDING -> Strings.get(lang, "video_pro_status_pending")
    VideoProTelemetryConfirmStatus.MISMATCH -> "!"
    VideoProTelemetryConfirmStatus.AUTO,
    VideoProTelemetryConfirmStatus.UNKNOWN -> null
}

private fun formatObservedAeState(
    lang: AppLanguage,
    aeLocked: Boolean,
    manualExposure: Boolean,
    telemetry: VideoProTelemetrySnapshot
): String {
    if (manualExposure || telemetry.observedAeMode == CaptureRequest.CONTROL_AE_MODE_OFF) {
        return "M"
    }
    if (aeLocked || telemetry.observedAeLocked == true ||
        telemetry.observedAeState == CaptureResult.CONTROL_AE_STATE_LOCKED
    ) {
        return Strings.get(lang, "pro_ae_lock")
    }
    return when (telemetry.observedAeState) {
        CaptureResult.CONTROL_AE_STATE_CONVERGED -> "CONV"
        CaptureResult.CONTROL_AE_STATE_SEARCHING -> "SEEK"
        else -> Strings.get(lang, "pro_auto_label")
    }
}

private fun formatObservedAfState(
    lang: AppLanguage,
    afLocked: Boolean,
    manualFocus: Boolean,
    telemetry: VideoProTelemetrySnapshot
): String {
    if (manualFocus || telemetry.observedAfMode == CaptureRequest.CONTROL_AF_MODE_OFF) {
        return "MF"
    }
    if (afLocked ||
        telemetry.observedAfState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
        telemetry.observedAfState == CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED
    ) {
        return Strings.get(lang, "pro_af_lock")
    }
    return when (telemetry.observedAfState) {
        CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED -> "OK"
        CaptureResult.CONTROL_AF_STATE_ACTIVE_SCAN,
        CaptureResult.CONTROL_AF_STATE_PASSIVE_SCAN -> "SCAN"
        else -> "AF"
    }
}

private fun formatObservedAwbLabel(
    lang: AppLanguage,
    effectiveWb: VideoProWhiteBalanceMode,
    telemetry: VideoProTelemetrySnapshot
): String {
    val matched = telemetry.observedAwbMode?.let { mode ->
        VideoProWhiteBalanceMode.entries.firstOrNull { it.camera2AwbMode == mode }
    } ?: effectiveWb
    return Strings.get(lang, matched.labelKey)
}

private fun formatStabilizationHudLabel(
    lang: AppLanguage,
    stabilizationState: VideoStabilizationState
): String = when (stabilizationState.effectiveStatus) {
    VideoStabilizationStatus.CONFIRMED -> "${Strings.get(lang, "video_stab_status_confirmed")} ✓"
    VideoStabilizationStatus.CONFIGURED -> Strings.get(lang, "video_stab_status_configured")
    VideoStabilizationStatus.UNSUPPORTED -> Strings.get(lang, "video_stab_status_unsupported")
    VideoStabilizationStatus.UNKNOWN -> Strings.get(lang, "video_stab_status_unknown")
    else -> Strings.get(lang, "video_stab_off")
}
