package com.alaminitbd.onecreatorsoft.ui.camera

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HdrOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.VideoStable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.camera.CompatibilitySupportStatus
import com.alaminitbd.onecreatorsoft.camera.HardwareStabilizationSupport
import com.alaminitbd.onecreatorsoft.camera.VideoCompatibilityMatrix
import com.alaminitbd.onecreatorsoft.camera.VideoDynamicRangeCapabilities
import com.alaminitbd.onecreatorsoft.camera.VideoDynamicRangeStatus
import com.alaminitbd.onecreatorsoft.camera.VideoHardwareCapabilities
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationState
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationStatus
import com.alaminitbd.onecreatorsoft.camera.VideoStabilizationType
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VideoHardwareCapabilitySheet(
    currentLang: AppLanguage,
    capabilities: VideoHardwareCapabilities,
    stabilizationState: VideoStabilizationState,
    dynamicRangeCapabilities: VideoDynamicRangeCapabilities,
    compatibilityMatrix: VideoCompatibilityMatrix,
    canChangeStabilization: Boolean,
    onSelectStabilization: (VideoStabilizationType) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0F172A),
        modifier = Modifier.testTag("video_hw_info_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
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
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = Strings.get(currentLang, "video_hw_caps_title"),
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = Strings.get(currentLang, "dismiss"),
                        tint = Color(0xFF94A3B8)
                    )
                }
            }

            // 1. Video Stabilization Section
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF131D31),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_stabilization_section")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoStable,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = Strings.get(currentLang, "video_stab_title"),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        StabilizationStatusBadge(
                            currentLang = currentLang,
                            status = stabilizationState.effectiveStatus
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val displayModes = listOf(
                            VideoStabilizationType.OFF,
                            VideoStabilizationType.ELECTRONIC,
                            VideoStabilizationType.AUTO
                        )
                        displayModes.forEach { mode ->
                            val isAllowed = stabilizationState.selectableTypes.contains(mode)
                            val isSelected = stabilizationState.selectedType == mode
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    isSelected -> Color(0xFF38BDF8)
                                    isAllowed -> Color(0xFF1E293B)
                                    else -> Color(0xFF0B1120)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) Color(0xFF38BDF8) else Color(0xFF334155)
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable(enabled = canChangeStabilization && isAllowed) {
                                        onSelectStabilization(mode)
                                    }
                                    .testTag("video_stab_option_${mode.name}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stabilizationTypeLabel(currentLang, mode),
                                        color = when {
                                            isSelected -> Color(0xFF0F172A)
                                            isAllowed -> Color.White
                                            else -> Color(0xFF64748B)
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "${Strings.get(currentLang, "video_hw_ois_label")}: " +
                            hardwareSupportLabel(currentLang, stabilizationState.capabilities.oisHardwareStatus) +
                            " • ${Strings.get(currentLang, "video_stab_ois_system_managed")}",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                }
            }

            // 2. Video Hardware Information Section
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF131D31),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${Strings.get(currentLang, "video_hw_caps_title")} (${capabilities.lensFacing.name})",
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    CapabilityKeyValueRow(
                        label = Strings.get(currentLang, "video_hw_camera_id"),
                        value = capabilities.cameraId ?: Strings.get(currentLang, "video_hw_unknown")
                    )
                    CapabilityKeyValueRow(
                        label = Strings.get(currentLang, "video_hw_level"),
                        value = capabilities.hardwareLevel.label
                    )
                    CapabilityKeyValueRow(
                        label = Strings.get(currentLang, "video_hw_focal_length"),
                        value = if (capabilities.focalLengthsMm.isEmpty()) {
                            Strings.get(currentLang, "video_hw_unknown")
                        } else {
                            capabilities.focalLengthsMm.joinToString(", ") {
                                String.format(Locale.US, "%.2f mm", it)
                            }
                        }
                    )
                    CapabilityKeyValueRow(
                        label = Strings.get(currentLang, "video_hw_sensor_orientation"),
                        value = capabilities.sensorOrientationDegrees?.let { "${it}°" }
                            ?: Strings.get(currentLang, "video_hw_unknown")
                    )
                    CapabilityKeyValueRow(
                        label = Strings.get(currentLang, "video_hw_ois_label"),
                        value = hardwareSupportLabel(currentLang, capabilities.stabilizationCapabilities.oisHardwareStatus)
                    )
                    CapabilityKeyValueRow(
                        label = Strings.get(currentLang, "video_hw_eis_label"),
                        value = hardwareSupportLabel(currentLang, capabilities.stabilizationCapabilities.eisHardwareStatus)
                    )
                }
            }

            // 3. Dynamic Range Capabilities Section (Profiling Only — Recording stays SDR)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF131D31),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.HdrOn,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = Strings.get(currentLang, "video_dr_section_title"),
                            color = Color(0xFF38BDF8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    CapabilityKeyValueRow(
                        label = Strings.get(currentLang, "video_dr_active_profile"),
                        value = dynamicRangeCapabilities.activeRecordingProfile
                    )
                    CapabilityKeyValueRow(
                        label = "SDR",
                        value = dynamicRangeStatusLabel(currentLang, dynamicRangeCapabilities.sdrStatus)
                    )
                    CapabilityKeyValueRow(
                        label = "HLG10",
                        value = dynamicRangeStatusLabel(currentLang, dynamicRangeCapabilities.hlg10Status)
                    )
                    CapabilityKeyValueRow(
                        label = "HDR10",
                        value = dynamicRangeStatusLabel(currentLang, dynamicRangeCapabilities.hdr10Status)
                    )
                    CapabilityKeyValueRow(
                        label = "HDR10+",
                        value = dynamicRangeStatusLabel(currentLang, dynamicRangeCapabilities.hdr10PlusStatus)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = Color(0xFFFFB703),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = Strings.get(currentLang, "video_dr_hdr_not_implemented"),
                            color = Color(0xFFFFD166),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // 4. Quality & FPS Compatibility Matrix
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF131D31),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = Strings.get(currentLang, "video_compat_section_title"),
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    CameraQuality.entries.forEach { quality ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = quality.label.substringBefore(" "),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(68.dp)
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(FrameRate.FPS_24, FrameRate.FPS_30, FrameRate.FPS_60).forEach { fps ->
                                    val status = compatibilityMatrix.statusFor(quality, fps)
                                    val chipColor = when (status) {
                                        CompatibilitySupportStatus.SUPPORTED -> Color(0xFF064E3B)
                                        CompatibilitySupportStatus.UNSUPPORTED -> Color(0xFF3F1D2B)
                                        CompatibilitySupportStatus.UNKNOWN -> Color(0xFF1E293B)
                                    }
                                    val textColor = when (status) {
                                        CompatibilitySupportStatus.SUPPORTED -> Color(0xFF34D399)
                                        CompatibilitySupportStatus.UNSUPPORTED -> Color(0xFFF87171)
                                        CompatibilitySupportStatus.UNKNOWN -> Color(0xFFFFD166)
                                    }
                                    val tagSuffix = when (status) {
                                        CompatibilitySupportStatus.SUPPORTED -> "✓"
                                        CompatibilitySupportStatus.UNSUPPORTED -> "✕"
                                        CompatibilitySupportStatus.UNKNOWN -> "?"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = chipColor
                                    ) {
                                        Text(
                                            text = "${fps.fps} $tagSuffix",
                                            color = textColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = Color(0xFF1E293B), modifier = Modifier.padding(vertical = 2.dp))

                    val activeCell = compatibilityMatrix.cellFor(
                        compatibilityMatrix.activeQuality,
                        compatibilityMatrix.activeFrameRate
                    )
                    if (activeCell != null) {
                        CapabilityKeyValueRow(
                            label = Strings.get(currentLang, "video_compat_stab_note"),
                            value = compatibilityLabel(currentLang, activeCell.stabilizationCompatibility)
                        )
                    }
                    Text(
                        text = Strings.get(currentLang, "video_compat_no_silent_downgrade"),
                        color = Color(0xFF94A3B8),
                        fontSize = 10.sp
                    )
                }
            }

            // 5. Limitations
            if (capabilities.recordingLimitations.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF131D31),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = Strings.get(currentLang, "video_hw_limitations_title"),
                            color = Color(0xFFFFB703),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        capabilities.recordingLimitations.forEach { code ->
                            Text(
                                text = "• ${limitationMessage(currentLang, code)}",
                                color = Color(0xFFCBD5E1),
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CapabilityKeyValueRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = Color(0xFF94A3B8),
            fontSize = 11.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun StabilizationStatusBadge(
    currentLang: AppLanguage,
    status: VideoStabilizationStatus
) {
    val (labelKey, bgColor, textColor) = when (status) {
        VideoStabilizationStatus.CONFIRMED -> Triple("video_stab_status_confirmed", Color(0xFF064E3B), Color(0xFF34D399))
        VideoStabilizationStatus.CONFIGURED -> Triple("video_stab_status_configured", Color(0xFF0C4A6E), Color(0xFF38BDF8))
        VideoStabilizationStatus.SELECTED -> Triple("video_stab_status_selected", Color(0xFF1E293B), Color(0xFF38BDF8))
        VideoStabilizationStatus.AVAILABLE -> Triple("video_stab_status_available", Color(0xFF1E293B), Color(0xFFCBD5E1))
        VideoStabilizationStatus.UNSUPPORTED -> Triple("video_stab_status_unsupported", Color(0xFF3F1D2B), Color(0xFFF87171))
        VideoStabilizationStatus.UNKNOWN -> Triple("video_stab_status_unknown", Color(0xFF1E293B), Color(0xFFFFD166))
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bgColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (status == VideoStabilizationStatus.CONFIRMED) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = Strings.get(currentLang, labelKey),
                color = textColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

fun stabilizationTypeLabel(currentLang: AppLanguage, type: VideoStabilizationType): String = when (type) {
    VideoStabilizationType.OFF -> Strings.get(currentLang, "video_stab_off")
    VideoStabilizationType.OPTICAL -> Strings.get(currentLang, "video_stab_optical_label")
    VideoStabilizationType.ELECTRONIC -> Strings.get(currentLang, "video_stab_electronic")
    VideoStabilizationType.AUTO -> Strings.get(currentLang, "video_stab_auto")
}

private fun hardwareSupportLabel(currentLang: AppLanguage, support: HardwareStabilizationSupport): String = when (support) {
    HardwareStabilizationSupport.SUPPORTED -> Strings.get(currentLang, "video_hw_supported")
    HardwareStabilizationSupport.UNSUPPORTED -> Strings.get(currentLang, "video_hw_unsupported")
    HardwareStabilizationSupport.UNKNOWN -> Strings.get(currentLang, "video_hw_unknown")
}

private fun dynamicRangeStatusLabel(currentLang: AppLanguage, status: VideoDynamicRangeStatus): String = when (status) {
    VideoDynamicRangeStatus.SDR_SUPPORTED,
    VideoDynamicRangeStatus.HLG10_SUPPORTED,
    VideoDynamicRangeStatus.HDR10_SUPPORTED,
    VideoDynamicRangeStatus.HDR10_PLUS_SUPPORTED -> Strings.get(currentLang, "video_hw_supported")
    VideoDynamicRangeStatus.UNSUPPORTED -> Strings.get(currentLang, "video_hw_unsupported")
    VideoDynamicRangeStatus.UNKNOWN -> Strings.get(currentLang, "video_hw_unknown")
}

private fun compatibilityLabel(currentLang: AppLanguage, status: CompatibilitySupportStatus): String = when (status) {
    CompatibilitySupportStatus.SUPPORTED -> Strings.get(currentLang, "video_hw_supported")
    CompatibilitySupportStatus.UNSUPPORTED -> Strings.get(currentLang, "video_hw_unsupported")
    CompatibilitySupportStatus.UNKNOWN -> Strings.get(currentLang, "video_compat_unverified")
}

private fun limitationMessage(currentLang: AppLanguage, code: String): String = when (code) {
    "LIMIT_PROBE_UNAVAILABLE" -> Strings.get(currentLang, "video_limit_probe_unavailable")
    "LIMIT_LEGACY_CAMERA2" -> Strings.get(currentLang, "video_limit_legacy_camera2")
    "LIMIT_NO_4K_UHD" -> Strings.get(currentLang, "video_limit_no_4k_uhd")
    "LIMIT_NO_60FPS" -> Strings.get(currentLang, "video_limit_no_60fps")
    "LIMIT_NO_EIS_CONTROL" -> Strings.get(currentLang, "video_limit_no_eis_control")
    "LIMIT_HDR_PROFILE_ONLY_SDR_ACTIVE" -> Strings.get(currentLang, "video_limit_hdr_profile_only")
    else -> code
}
