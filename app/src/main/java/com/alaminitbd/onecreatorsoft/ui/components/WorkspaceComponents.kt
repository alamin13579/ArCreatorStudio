package com.alaminitbd.onecreatorsoft.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryAiAccent
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryAudioAccent
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryDesignAccent
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryUtilityAccent
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryVideoAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WorkspaceToolCategory(
    val titleKey: String,
    val filterChipKey: String,
    val accentColor: Color
) {
    VIDEO("cat_video_creation", "filter_video", CategoryVideoAccent),
    AUDIO("cat_audio_studio", "filter_audio", CategoryAudioAccent),
    DESIGN("cat_graphics_image", "filter_photo", CategoryDesignAccent),
    UTILITIES("cat_qr_utilities", "filter_offline", CategoryUtilityAccent),
    AI_CREATOR("cat_ai_creator_tools", "filter_research", CategoryAiAccent)
}

data class WorkspaceToolCardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: WorkspaceToolCategory,
    val isOnline: Boolean,
    val isSoon: Boolean,
    val icon: ImageVector,
    val accentColor: Color
)

@Composable
fun WorkspaceTopHeader(
    currentLang: AppLanguage,
    isAuthenticated: Boolean,
    userName: String,
    userPhotoUrl: String,
    onLoginClick: () -> Unit,
    onSignUpClick: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenExportHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSecurity: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isCompactWidth = maxWidth < 380.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                AppLogo(size = if (isCompactWidth) 32.dp else 36.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = Strings.get(currentLang, "app_name"),
                    style = if (isCompactWidth) {
                        MaterialTheme.typography.titleSmall
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!isAuthenticated) {
                    GuestHeaderAuthButtonsRow(
                        currentLang = currentLang,
                        onLoginClick = onLoginClick,
                        onSignUpClick = onSignUpClick,
                        compact = isCompactWidth
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onOpenProfile() }
                    ) {
                        HeaderProfileAvatar(
                            isAuthenticated = true,
                            userName = userName,
                            userPhotoUrl = userPhotoUrl,
                            sizeDp = 34
                        )
                    }
                }
                HeaderProfileMenuButton(
                    currentLang = currentLang,
                    isAuthenticated = isAuthenticated,
                    onLoginClick = onLoginClick,
                    onSignUpClick = onSignUpClick,
                    onOpenProfile = onOpenProfile,
                    onOpenProjects = onOpenProjects,
                    onOpenExportHistory = onOpenExportHistory,
                    onOpenSettings = onOpenSettings,
                    onOpenSecurity = onOpenSecurity,
                    onLogout = onLogout
                )
            }
        }
    }
}

@Composable
fun WorkspaceHeroSection(
    currentLang: AppLanguage,
    isAuthenticated: Boolean,
    userName: String,
    onExploreTools: () -> Unit,
    onLoginClick: () -> Unit,
    onSignUpClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val greetingText = if (!isAuthenticated) {
        Strings.get(currentLang, "welcome")
    } else if (userName.isNotBlank()) {
        "${Strings.get(currentLang, "greeting")}, $userName"
    } else {
        Strings.get(currentLang, "workspace_greeting")
    }

    val supportingDesc = if (!isAuthenticated) {
        Strings.get(currentLang, "hero_guest_desc")
    } else {
        Strings.get(currentLang, "hero_creator_desc")
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("workspace_hero_section")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            colors.primaryContainer.copy(alpha = 0.50f),
                            colors.secondaryContainer.copy(alpha = 0.35f),
                            colors.surface
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = greetingText,
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = Strings.get(currentLang, "tagline"),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface
                )

                Text(
                    text = supportingDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onExploreTools,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hero_explore_tools_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Explore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Strings.get(currentLang, "explore_tools"),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!isAuthenticated) {
                        OutlinedButton(
                            onClick = onSignUpClick,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.outlineVariant),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("hero_create_account_button")
                        ) {
                            Text(
                                text = Strings.get(currentLang, "sign_up"),
                                color = colors.onSurface,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class QuickActionSpec(
    val tag: String,
    val labelKey: String,
    val icon: ImageVector,
    val accent: Color,
    val routeOrTool: String
)

@Composable
fun QuickActionsSection(
    currentLang: AppLanguage,
    isAuthenticated: Boolean,
    onActionTriggered: (routeOrTool: String, actionLabel: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val actions = remember {
        listOf(
            QuickActionSpec(
                tag = "quick_action_record",
                labelKey = "quick_action_record_video",
                icon = Icons.Default.Videocam,
                accent = CategoryVideoAccent,
                routeOrTool = "camera_studio"
            ),
            QuickActionSpec(
                tag = "quick_action_create_project",
                labelKey = "create_project",
                icon = Icons.Default.CreateNewFolder,
                accent = CategoryDesignAccent,
                routeOrTool = "projects"
            ),
            QuickActionSpec(
                tag = "quick_action_edit",
                labelKey = "quick_action_edit_video",
                icon = Icons.Default.MovieFilter,
                accent = CategoryAiAccent,
                routeOrTool = "video_edit"
            ),
            QuickActionSpec(
                tag = "quick_action_record_audio",
                labelKey = "quick_action_record_audio",
                icon = Icons.Default.Mic,
                accent = CategoryAudioAccent,
                routeOrTool = "audio_studio"
            )
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = Strings.get(currentLang, "quick_actions"),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onBackground
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useFourColumns = maxWidth >= 560.dp
            val rows = if (useFourColumns) listOf(actions) else actions.chunked(2)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { spec ->
                            val label = Strings.get(currentLang, spec.labelKey)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = colors.surfaceContainer,
                                border = BorderStroke(1.dp, colors.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        onActionTriggered(spec.routeOrTool, label)
                                    }
                                    .testTag(spec.tag)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(spec.accent.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = spec.icon,
                                            contentDescription = label,
                                            tint = spec.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WorkspaceCategorySection(
    currentLang: AppLanguage,
    category: WorkspaceToolCategory,
    tools: List<WorkspaceToolCardItem>,
    onToolClick: (WorkspaceToolCardItem) -> Unit,
    onViewAllClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (tools.isEmpty()) return
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(category.accentColor)
                )
                Text(
                    text = Strings.get(currentLang, category.titleKey),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onViewAllClick != null) {
                TextButton(
                    onClick = onViewAllClick,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = Strings.get(currentLang, "view_all"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary
                    )
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cols = when {
                maxWidth >= 820.dp -> 4
                maxWidth >= 580.dp -> 3
                else -> 2
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tools.chunked(cols).forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowTools.forEach { tool ->
                            WorkspaceToolCard(
                                currentLang = currentLang,
                                tool = tool,
                                onClick = { onToolClick(tool) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(cols - rowTools.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WorkspaceToolCard(
    currentLang: AppLanguage,
    tool: WorkspaceToolCardItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceContainer,
        border = BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag("home_tool_${tool.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tool.accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = tool.title,
                        tint = tool.accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (tool.isSoon) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = colors.primaryContainer
                    ) {
                        Text(
                            text = Strings.get(currentLang, "soon_badge"),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else if (tool.isOnline) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CategoryAiAccent.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = Strings.get(currentLang, "online"),
                            style = MaterialTheme.typography.labelSmall,
                            color = CategoryAiAccent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun RecentProjectsSection(
    currentLang: AppLanguage,
    isAuthenticated: Boolean,
    recentProjects: List<ProjectEntity>,
    onResumeProject: (ProjectEntity) -> Unit,
    onOpenProjects: () -> Unit,
    onExploreTools: () -> Unit,
    onSignUpClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = Strings.get(currentLang, "recent_projects_title"),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground
            )
            if (isAuthenticated) {
                TextButton(
                    onClick = onOpenProjects,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = Strings.get(currentLang, "view_all"),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary
                    )
                }
            }
        }

        if (!isAuthenticated) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, colors.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("guest_projects_empty_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = Strings.get(currentLang, "guest_projects_empty_title"),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onSurface
                    )
                    Text(
                        text = Strings.get(currentLang, "guest_projects_empty_desc"),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExploreTools,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("guest_empty_explore_tools")
                        ) {
                            Text(
                                text = Strings.get(currentLang, "explore_tools"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = onSignUpClick,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("guest_empty_create_account")
                        ) {
                            Text(
                                text = Strings.get(currentLang, "create_an_account"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else if (recentProjects.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, colors.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_projects_empty_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = Strings.get(currentLang, "no_recent_projects"),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onSurface
                        )
                        Text(
                            text = Strings.get(currentLang, "no_projects_yet_desc"),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onOpenProjects,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text(
                            text = Strings.get(currentLang, "create_project"),
                            maxLines = 1
                        )
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                recentProjects.take(4).forEach { project ->
                    val typeIcon = when (project.projectType.lowercase()) {
                        "audio" -> Icons.Default.AudioFile
                        "script" -> Icons.Default.Description
                        else -> Icons.Default.Videocam
                    }
                    val typeColor = when (project.projectType.lowercase()) {
                        "audio" -> CategoryAudioAccent
                        "script" -> CategoryAiAccent
                        else -> CategoryVideoAccent
                    }
                    val modifiedTs = maxOf(project.lastOpenedAt, project.updatedAt)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceContainer,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onResumeProject(project) }
                            .testTag("recent_project_card_${project.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!project.coverImageUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = project.coverImageUri,
                                    contentDescription = project.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(typeColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = typeIcon,
                                        contentDescription = project.projectType,
                                        tint = typeColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = project.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = typeColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = project.projectType.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = typeColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (modifiedTs > 0L) {
                                        Text(
                                            text = dateFmt.format(Date(modifiedTs)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                                contentDescription = Strings.get(currentLang, "open_project"),
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WorkspaceBottomBar(
    currentLang: AppLanguage,
    currentTab: String,
    onSelectTab: (String) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = colors.primary,
        selectedTextColor = colors.primary,
        indicatorColor = colors.primaryContainer,
        unselectedIconColor = colors.onSurfaceVariant,
        unselectedTextColor = colors.onSurfaceVariant
    )

    NavigationBar(
        containerColor = colors.surface,
        tonalElevation = 2.dp,
        windowInsets = NavigationBarDefaults.windowInsets,
        modifier = modifier
            .fillMaxWidth()
            .testTag("workspace_bottom_bar")
    ) {
        NavigationBarItem(
            selected = currentTab == "home",
            onClick = { onSelectTab("home") },
            icon = {
                Icon(
                    imageVector = if (currentTab == "home") Icons.Filled.Home else Icons.Outlined.Home,
                    contentDescription = Strings.get(currentLang, "home")
                )
            },
            label = {
                Text(
                    text = Strings.get(currentLang, "home"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            colors = itemColors,
            modifier = Modifier.testTag("nav_home")
        )
        NavigationBarItem(
            selected = currentTab == "tools",
            onClick = { onSelectTab("tools") },
            icon = {
                Icon(
                    imageVector = if (currentTab == "tools") Icons.Filled.GridView else Icons.Outlined.GridView,
                    contentDescription = Strings.get(currentLang, "tools")
                )
            },
            label = {
                Text(
                    text = Strings.get(currentLang, "tools"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            colors = itemColors,
            modifier = Modifier.testTag("nav_tools")
        )
        NavigationBarItem(
            selected = false,
            onClick = onOpenProjects,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = Strings.get(currentLang, "projects")
                )
            },
            label = {
                Text(
                    text = Strings.get(currentLang, "projects"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            colors = itemColors,
            modifier = Modifier.testTag("nav_projects")
        )
        NavigationBarItem(
            selected = false,
            onClick = onOpenProfile,
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = Strings.get(currentLang, "profile")
                )
            },
            label = {
                Text(
                    text = Strings.get(currentLang, "profile"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            colors = itemColors,
            modifier = Modifier.testTag("nav_profile")
        )
    }
}

@Composable
fun WorkspaceNavRail(
    currentLang: AppLanguage,
    currentTab: String,
    onSelectTab: (String) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val itemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = colors.primary,
        selectedTextColor = colors.primary,
        indicatorColor = colors.primaryContainer,
        unselectedIconColor = colors.onSurfaceVariant,
        unselectedTextColor = colors.onSurfaceVariant
    )

    NavigationRail(
        containerColor = colors.surface,
        modifier = modifier.testTag("workspace_nav_rail")
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        NavigationRailItem(
            selected = currentTab == "home",
            onClick = { onSelectTab("home") },
            icon = {
                Icon(
                    imageVector = if (currentTab == "home") Icons.Filled.Home else Icons.Outlined.Home,
                    contentDescription = Strings.get(currentLang, "home")
                )
            },
            label = { Text(Strings.get(currentLang, "home"), maxLines = 1) },
            colors = itemColors
        )
        NavigationRailItem(
            selected = currentTab == "tools",
            onClick = { onSelectTab("tools") },
            icon = {
                Icon(
                    imageVector = if (currentTab == "tools") Icons.Filled.GridView else Icons.Outlined.GridView,
                    contentDescription = Strings.get(currentLang, "tools")
                )
            },
            label = { Text(Strings.get(currentLang, "tools"), maxLines = 1) },
            colors = itemColors
        )
        Spacer(modifier = Modifier.weight(1f))
        NavigationRailItem(
            selected = false,
            onClick = onOpenProjects,
            icon = { Icon(Icons.Outlined.Folder, contentDescription = Strings.get(currentLang, "projects")) },
            label = { Text(Strings.get(currentLang, "projects"), maxLines = 1) },
            colors = itemColors
        )
        NavigationRailItem(
            selected = false,
            onClick = onOpenProfile,
            icon = { Icon(Icons.Outlined.Person, contentDescription = Strings.get(currentLang, "profile")) },
            label = { Text(Strings.get(currentLang, "profile"), maxLines = 1) },
            colors = itemColors
        )
        Spacer(modifier = Modifier.height(12.dp))
    }
}
