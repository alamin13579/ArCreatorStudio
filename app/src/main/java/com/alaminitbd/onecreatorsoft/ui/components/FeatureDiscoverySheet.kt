package com.alaminitbd.onecreatorsoft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.screens.HomeToolDef
import com.alaminitbd.onecreatorsoft.ui.screens.buildHomeTools

data class FeatureDiscoveryInfo(
    val toolId: String,
    val title: String,
    val description: String,
    val highlights: List<String>,
    val isOnline: Boolean,
    val isComingSoon: Boolean,
    val icon: ImageVector,
    val iconColor: Color
)

fun buildFeatureDiscoveryInfo(toolId: String, currentLang: AppLanguage): FeatureDiscoveryInfo {
    val normalizedId = when (toolId) {
        "camera_studio" -> "camera"
        "video_editor" -> "video_edit"
        "seo_pkg" -> "seo"
        "thumbnail_studio" -> "thumbnail"
        else -> toolId
    }
    val tool: HomeToolDef? = buildHomeTools(currentLang).firstOrNull { it.id == normalizedId }
    val descKey = when (normalizedId) {
        "camera" -> "feature_desc_camera"
        "teleprompter" -> "feature_desc_teleprompter"
        "ar_preview" -> "feature_desc_ar_preview"
        "screen_recorder" -> "feature_desc_screen_recorder"
        "video_edit" -> "feature_desc_video_editor"
        "video_compressor" -> "feature_desc_video_compressor"
        "audio_studio" -> "feature_desc_audio_studio"
        "lyrics_vocal_studio" -> "feature_desc_lyrics_studio"
        "audio_extractor" -> "feature_desc_audio_extractor"
        "thumbnail", "graphics_studio", "print_studio" -> "feature_desc_design_studio"
        "seo", "hook_generator", "ai_idea" -> "feature_desc_ai_growth"
        "script_formatter", "script_lib" -> "feature_desc_script_tools"
        "qr_code", "qr_scanner" -> "feature_desc_qr_tools"
        "image_tools", "image_mockup" -> "feature_desc_image_tools"
        "storage_inspector" -> "feature_desc_storage"
        else -> "feature_desc_general"
    }

    return FeatureDiscoveryInfo(
        toolId = normalizedId,
        title = tool?.title ?: Strings.get(currentLang, "app_name"),
        description = Strings.get(currentLang, descKey),
        highlights = listOf(
            Strings.get(currentLang, "feature_highlight_project_sync"),
            Strings.get(currentLang, "feature_highlight_export_ready"),
            Strings.get(currentLang, "feature_highlight_creator_workflow")
        ),
        isOnline = tool?.isOnline ?: false,
        isComingSoon = tool?.isSoon ?: false,
        icon = tool?.icon ?: Icons.Default.Public,
        iconColor = tool?.iconColor ?: Color(0xFF38BDF8)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeatureDiscoverySheet(
    currentLang: AppLanguage,
    info: FeatureDiscoveryInfo,
    isAuthenticated: Boolean,
    onOpenTool: () -> Unit,
    onLoginClick: () -> Unit,
    onSignUpClick: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131D31),
        modifier = Modifier.testTag("feature_discovery_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(info.iconColor.copy(alpha = 0.16f))
                        .border(1.dp, info.iconColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = info.icon,
                        contentDescription = info.title,
                        tint = info.iconColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = info.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (info.isOnline) Color(0x2200E676) else Color(0x2238BDF8)
                        ) {
                            Text(
                                text = if (info.isOnline) Strings.get(currentLang, "online") else Strings.get(currentLang, "offline"),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (info.isOnline) Color(0xFF00E676) else Color(0xFF38BDF8),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        if (!isAuthenticated && !info.isComingSoon) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0x33F59E0B)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = Color(0xFFFFD166),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = Strings.get(currentLang, "login_required"),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFFFFD166)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = info.description,
                fontSize = 14.sp,
                color = Color(0xFFCBD5E1),
                lineHeight = 20.sp
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                info.highlights.forEach { bullet ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = bullet,
                            fontSize = 13.sp,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                }
            }

            if (isAuthenticated || info.isComingSoon) {
                Button(
                    onClick = onOpenTool,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("feature_discovery_open_button")
                ) {
                    Text(
                        text = if (info.isComingSoon) Strings.get(currentLang, "soon_badge") else Strings.get(currentLang, "open_tool"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Text(
                    text = Strings.get(currentLang, "sign_in_to_continue"),
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSignUpClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("feature_discovery_signup_button")
                    ) {
                        Text(
                            text = Strings.get(currentLang, "sign_up"),
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = onLoginClick,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("feature_discovery_login_button")
                    ) {
                        Text(
                            text = Strings.get(currentLang, "login"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .height(48.dp)
            ) {
                Text(Strings.get(currentLang, "close"), color = Color(0xFF94A3B8))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
