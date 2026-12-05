package com.alaminitbd.onecreatorsoft.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.alaminitbd.onecreatorsoft.auth.AuthGateManager
import com.alaminitbd.onecreatorsoft.auth.RouteAccess
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import com.alaminitbd.onecreatorsoft.ui.components.WorkspaceToolCard
import com.alaminitbd.onecreatorsoft.ui.components.WorkspaceToolCardItem
import com.alaminitbd.onecreatorsoft.ui.components.WorkspaceToolCategory
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryAiAccent
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryAudioAccent
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryDesignAccent
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryUtilityAccent
import com.alaminitbd.onecreatorsoft.ui.theme.CategoryVideoAccent

data class ToolItemData(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: String,
    val workspaceCategory: WorkspaceToolCategory,
    val isOnline: Boolean,
    val isSoon: Boolean,
    val icon: ImageVector,
    val iconColor: Color
)

fun buildWorkspaceToolCatalog(currentLang: AppLanguage): List<WorkspaceToolCardItem> = listOf(
    // A. Video Creation
    WorkspaceToolCardItem(
        id = "camera",
        title = Strings.get(currentLang, "tool_camera"),
        subtitle = Strings.get(currentLang, "tool_sub_camera"),
        category = WorkspaceToolCategory.VIDEO,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.PhotoCamera,
        accentColor = CategoryVideoAccent
    ),
    WorkspaceToolCardItem(
        id = "ar_preview",
        title = Strings.get(currentLang, "tool_ar_preview"),
        subtitle = Strings.get(currentLang, "tool_sub_ar_preview"),
        category = WorkspaceToolCategory.VIDEO,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.ViewInAr,
        accentColor = CategoryVideoAccent
    ),
    WorkspaceToolCardItem(
        id = "teleprompter",
        title = Strings.get(currentLang, "tool_teleprompter"),
        subtitle = Strings.get(currentLang, "tool_sub_teleprompter"),
        category = WorkspaceToolCategory.VIDEO,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.Tv,
        accentColor = CategoryVideoAccent
    ),
    WorkspaceToolCardItem(
        id = "video_edit",
        title = Strings.get(currentLang, "tool_video_editor"),
        subtitle = Strings.get(currentLang, "tool_sub_video_editor"),
        category = WorkspaceToolCategory.VIDEO,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.MovieFilter,
        accentColor = CategoryVideoAccent
    ),
    WorkspaceToolCardItem(
        id = "screen_recorder",
        title = Strings.get(currentLang, "tool_screen_recorder"),
        subtitle = Strings.get(currentLang, "tool_sub_screen_recorder"),
        category = WorkspaceToolCategory.VIDEO,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.Videocam,
        accentColor = CategoryVideoAccent
    ),
    WorkspaceToolCardItem(
        id = "video_compressor",
        title = Strings.get(currentLang, "video_compressor_title"),
        subtitle = Strings.get(currentLang, "tool_sub_video_compressor"),
        category = WorkspaceToolCategory.VIDEO,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.Compress,
        accentColor = CategoryVideoAccent
    ),

    // B. Audio Studio
    WorkspaceToolCardItem(
        id = "audio_studio",
        title = Strings.get(currentLang, "tool_audio_studio"),
        subtitle = Strings.get(currentLang, "tool_sub_audio_studio"),
        category = WorkspaceToolCategory.AUDIO,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.Mic,
        accentColor = CategoryAudioAccent
    ),
    WorkspaceToolCardItem(
        id = "lyrics_vocal_studio",
        title = Strings.get(currentLang, "lyrics_studio_title"),
        subtitle = Strings.get(currentLang, "tool_sub_lyrics_studio"),
        category = WorkspaceToolCategory.AUDIO,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.LibraryMusic,
        accentColor = CategoryAudioAccent
    ),
    WorkspaceToolCardItem(
        id = "audio_extractor",
        title = Strings.get(currentLang, "audio_extractor_title"),
        subtitle = Strings.get(currentLang, "tool_sub_audio_extractor"),
        category = WorkspaceToolCategory.AUDIO,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.AudioFile,
        accentColor = CategoryAudioAccent
    ),

    // C. Graphics & Image
    WorkspaceToolCardItem(
        id = "thumbnail",
        title = Strings.get(currentLang, "tool_thumbnail"),
        subtitle = Strings.get(currentLang, "tool_sub_thumbnail"),
        category = WorkspaceToolCategory.DESIGN,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.Image,
        accentColor = CategoryDesignAccent
    ),
    WorkspaceToolCardItem(
        id = "graphics_studio",
        title = Strings.get(currentLang, "tool_graphics_studio"),
        subtitle = Strings.get(currentLang, "tool_sub_graphics_studio"),
        category = WorkspaceToolCategory.DESIGN,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.Brush,
        accentColor = CategoryDesignAccent
    ),
    WorkspaceToolCardItem(
        id = "print_studio",
        title = Strings.get(currentLang, "tool_print_studio"),
        subtitle = Strings.get(currentLang, "tool_sub_print_studio"),
        category = WorkspaceToolCategory.DESIGN,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.Print,
        accentColor = CategoryDesignAccent
    ),
    WorkspaceToolCardItem(
        id = "image_tools",
        title = Strings.get(currentLang, "image_tools_title"),
        subtitle = Strings.get(currentLang, "tool_sub_image_tools"),
        category = WorkspaceToolCategory.DESIGN,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.PhotoSizeSelectLarge,
        accentColor = CategoryDesignAccent
    ),
    WorkspaceToolCardItem(
        id = "image_mockup",
        title = Strings.get(currentLang, "mockup_tools_title"),
        subtitle = Strings.get(currentLang, "tool_sub_image_mockup"),
        category = WorkspaceToolCategory.DESIGN,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.Wallpaper,
        accentColor = CategoryDesignAccent
    ),

    // D. QR & Utilities
    WorkspaceToolCardItem(
        id = "qr_code",
        title = Strings.get(currentLang, "tool_qr_barcode"),
        subtitle = Strings.get(currentLang, "tool_sub_qr_barcode"),
        category = WorkspaceToolCategory.UTILITIES,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.QrCode,
        accentColor = CategoryUtilityAccent
    ),
    WorkspaceToolCardItem(
        id = "qr_scanner",
        title = Strings.get(currentLang, "scanner_title"),
        subtitle = Strings.get(currentLang, "tool_sub_scanner"),
        category = WorkspaceToolCategory.UTILITIES,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.QrCodeScanner,
        accentColor = CategoryUtilityAccent
    ),
    WorkspaceToolCardItem(
        id = "storage_inspector",
        title = Strings.get(currentLang, "storage_inspector_title"),
        subtitle = Strings.get(currentLang, "tool_sub_storage"),
        category = WorkspaceToolCategory.UTILITIES,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.Storage,
        accentColor = CategoryUtilityAccent
    ),

    // E. AI Creator Tools
    WorkspaceToolCardItem(
        id = "ai_idea",
        title = Strings.get(currentLang, "ai_idea_title"),
        subtitle = Strings.get(currentLang, "tool_sub_ai_idea"),
        category = WorkspaceToolCategory.AI_CREATOR,
        isOnline = true,
        isSoon = false,
        icon = Icons.Default.Lightbulb,
        accentColor = CategoryAiAccent
    ),
    WorkspaceToolCardItem(
        id = "hook_generator",
        title = Strings.get(currentLang, "hook_generator_title"),
        subtitle = Strings.get(currentLang, "tool_sub_hook_generator"),
        category = WorkspaceToolCategory.AI_CREATOR,
        isOnline = true,
        isSoon = false,
        icon = Icons.Default.Bolt,
        accentColor = CategoryAiAccent
    ),
    WorkspaceToolCardItem(
        id = "script_formatter",
        title = Strings.get(currentLang, "script_formatter_title"),
        subtitle = Strings.get(currentLang, "tool_sub_script_formatter"),
        category = WorkspaceToolCategory.AI_CREATOR,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.FormatAlignLeft,
        accentColor = CategoryAiAccent
    ),
    WorkspaceToolCardItem(
        id = "script_lib",
        title = Strings.get(currentLang, "script_library_title"),
        subtitle = Strings.get(currentLang, "tool_sub_script_library"),
        category = WorkspaceToolCategory.AI_CREATOR,
        isOnline = false,
        isSoon = false,
        icon = Icons.Default.MenuBook,
        accentColor = CategoryAiAccent
    ),
    WorkspaceToolCardItem(
        id = "seo",
        title = Strings.get(currentLang, "tool_seo_package"),
        subtitle = Strings.get(currentLang, "tool_sub_seo"),
        category = WorkspaceToolCategory.AI_CREATOR,
        isOnline = true,
        isSoon = false,
        icon = Icons.Default.QueryStats,
        accentColor = CategoryAiAccent
    )
)

@Composable
fun ToolsScreen(
    currentLang: AppLanguage,
    onNavigateToTool: (String) -> Unit,
    isAuthenticated: Boolean = true,
    onDiscoverTool: ((String) -> Unit)? = null,
    initialCategoryFilter: WorkspaceToolCategory? = null
) {
    val colors = MaterialTheme.colorScheme
    val dir = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    var selectedCategory by remember(initialCategoryFilter) { mutableStateOf(initialCategoryFilter) }
    var searchQuery by remember { mutableStateOf("") }
    var isGridView by remember { mutableStateOf(true) }

    val catalog = remember(currentLang) { buildWorkspaceToolCatalog(currentLang) }

    val filteredTools = remember(catalog, selectedCategory, searchQuery) {
        catalog.filter { item ->
            val catMatch = selectedCategory == null || item.category == selectedCategory
            val q = searchQuery.trim()
            val queryMatch = q.isEmpty() ||
                item.title.contains(q, ignoreCase = true) ||
                item.subtitle.contains(q, ignoreCase = true)
            catMatch && queryMatch
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("tools_screen"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppLogo(
                        size = 28.dp,
                        contentDescription = Strings.get(currentLang, "app_name")
                    )
                    Text(
                        text = Strings.get(currentLang, "tools"),
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onBackground
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceContainer,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { isGridView = !isGridView }
                        .testTag("tools_view_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isGridView) Icons.Default.GridView else Icons.Default.ViewList,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isGridView) Strings.get(currentLang, "grid_view") else Strings.get(currentLang, "list_view"),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurface
                        )
                    }
                }
            }

            // Search bar
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, colors.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = Strings.get(currentLang, "search_hint"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                            cursorBrush = SolidColor(colors.primary),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = Strings.get(currentLang, "cancel"),
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val allSelected = selectedCategory == null
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (allSelected) colors.primary else colors.surfaceContainer,
                    border = BorderStroke(1.dp, if (allSelected) colors.primary else colors.outlineVariant),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { selectedCategory = null }
                ) {
                    Text(
                        text = Strings.get(currentLang, "filter_all"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (allSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (allSelected) colors.onPrimary else colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                WorkspaceToolCategory.values().forEach { cat ->
                    val isSel = selectedCategory == cat
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) colors.primary else colors.surfaceContainer,
                        border = BorderStroke(1.dp, if (isSel) colors.primary else colors.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedCategory = if (isSel) null else cat }
                    ) {
                        Text(
                            text = Strings.get(currentLang, cat.titleKey),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSel) colors.onPrimary else colors.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            if (filteredTools.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = Strings.get(currentLang, "no_matching_tools"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val gridColumns = when {
                        !isGridView -> 1
                        maxWidth >= 820.dp -> 4
                        maxWidth >= 580.dp -> 3
                        else -> 2
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(gridColumns),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(filteredTools, key = { it.id }) { tool ->
                            WorkspaceToolCard(
                                currentLang = currentLang,
                                tool = tool,
                                onClick = {
                                    val isPublicTool = AuthGateManager.classifyRoute(
                                        AuthGateManager.mapToolIdToRoute(tool.id)
                                    ) == RouteAccess.PUBLIC
                                    if (!isAuthenticated && !isPublicTool && onDiscoverTool != null) {
                                        onDiscoverTool(tool.id)
                                    } else {
                                        onNavigateToTool(tool.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
