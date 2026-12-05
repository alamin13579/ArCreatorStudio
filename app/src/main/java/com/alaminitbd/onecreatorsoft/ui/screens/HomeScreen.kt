package com.alaminitbd.onecreatorsoft.ui.screens

import android.content.Context
import android.content.res.Configuration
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.alaminitbd.onecreatorsoft.auth.AuthGateManager
import com.alaminitbd.onecreatorsoft.auth.RouteAccess
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ScriptEntity
import com.alaminitbd.onecreatorsoft.data.ScriptLibraryEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.components.QuickActionsSection
import com.alaminitbd.onecreatorsoft.ui.components.RecentProjectsSection
import com.alaminitbd.onecreatorsoft.ui.components.WorkspaceBottomBar
import com.alaminitbd.onecreatorsoft.ui.components.WorkspaceCategorySection
import com.alaminitbd.onecreatorsoft.ui.components.WorkspaceHeroSection
import com.alaminitbd.onecreatorsoft.ui.components.WorkspaceNavRail
import com.alaminitbd.onecreatorsoft.ui.components.WorkspaceToolCategory
import com.alaminitbd.onecreatorsoft.ui.components.WorkspaceTopHeader
import com.alaminitbd.onecreatorsoft.ui.theme.NeonBlue
import com.alaminitbd.onecreatorsoft.ui.theme.NeonCyan
import com.alaminitbd.onecreatorsoft.ui.theme.NeonGreen
import com.alaminitbd.onecreatorsoft.ui.theme.NeonOrange
import com.alaminitbd.onecreatorsoft.ui.theme.NeonPink
import com.alaminitbd.onecreatorsoft.ui.theme.NeonPurple
import com.alaminitbd.onecreatorsoft.ui.theme.NeonRed
import com.alaminitbd.onecreatorsoft.ui.theme.NeonTeal
import com.alaminitbd.onecreatorsoft.ui.theme.NeonYellow
import kotlinx.coroutines.flow.flowOf

data class HomeToolDef(
    val id: String,
    val title: String,
    val category: String,
    val isOnline: Boolean,
    val isSoon: Boolean,
    val icon: ImageVector,
    val iconColor: Color
)

data class FeaturedWorkflowDef(
    val id: String,
    val title: String,
    val subtitle: String,
    val toolId: String,
    val gradientColors: List<Color>,
    val icon: ImageVector
)

sealed class ContinueWorkTarget {
    data class ProjectTarget(val project: ProjectEntity) : ContinueWorkTarget()
    data class LibraryScriptTarget(val script: ScriptLibraryEntity) : ContinueWorkTarget()
    data class LegacyScriptTarget(val script: ScriptEntity) : ContinueWorkTarget()
    data object EmptyTarget : ContinueWorkTarget()
}

fun buildHomeTools(currentLang: AppLanguage): List<HomeToolDef> = listOf(
    HomeToolDef("teleprompter", Strings.get(currentLang, "tool_teleprompter"), "Video", false, false, Icons.Default.Tv, NeonCyan),
    HomeToolDef("camera", Strings.get(currentLang, "tool_camera"), "Video", false, false, Icons.Default.PhotoCamera, NeonYellow),
    HomeToolDef("ar_preview", Strings.get(currentLang, "tool_ar_preview"), "Video", false, false, Icons.Default.ViewInAr, NeonCyan),
    HomeToolDef("screen_recorder", Strings.get(currentLang, "tool_screen_recorder"), "Video", false, false, Icons.Default.FiberManualRecord, NeonRed),
    HomeToolDef("video_edit", Strings.get(currentLang, "tool_video_editor"), "Video", false, false, Icons.Default.MovieFilter, NeonPurple),
    HomeToolDef("video_compressor", Strings.get(currentLang, "video_compressor_title"), "Video", false, false, Icons.Default.Compress, NeonBlue),
    HomeToolDef("news_studio", Strings.get(currentLang, "tool_news_studio"), "Video", false, true, Icons.Default.Newspaper, NeonPink),
    HomeToolDef("thumbnail", Strings.get(currentLang, "tool_thumbnail"), "Design", false, false, Icons.Default.Image, NeonRed),
    HomeToolDef("audio_studio", Strings.get(currentLang, "tool_audio_studio"), "Audio", false, false, Icons.Default.Mic, NeonPurple),
    HomeToolDef("lyrics_vocal_studio", Strings.get(currentLang, "lyrics_studio_title"), "Audio", false, false, Icons.Default.LibraryMusic, NeonTeal),
    HomeToolDef("audio_extractor", Strings.get(currentLang, "audio_extractor_title"), "Audio", false, false, Icons.Default.AudioFile, NeonGreen),
    HomeToolDef("qr_code", Strings.get(currentLang, "tool_qr_barcode"), "Offline", false, false, Icons.Default.QrCode, NeonGreen),
    HomeToolDef("qr_scanner", Strings.get(currentLang, "scanner_title"), "Offline", false, false, Icons.Default.QrCodeScanner, NeonCyan),
    HomeToolDef("image_tools", Strings.get(currentLang, "image_tools_title"), "Design", false, false, Icons.Default.PhotoSizeSelectLarge, NeonTeal),
    HomeToolDef("image_mockup", Strings.get(currentLang, "mockup_tools_title"), "Design", false, false, Icons.Default.Wallpaper, NeonOrange),
    HomeToolDef("storage_inspector", Strings.get(currentLang, "storage_inspector_title"), "Offline", false, false, Icons.Default.Storage, NeonBlue),
    HomeToolDef("hook_generator", Strings.get(currentLang, "hook_generator_title"), "Research", true, false, Icons.Default.Bolt, NeonYellow),
    HomeToolDef("script_formatter", Strings.get(currentLang, "script_formatter_title"), "Offline", false, false, Icons.Default.FormatAlignLeft, NeonPurple),
    HomeToolDef("script_lib", Strings.get(currentLang, "script_library_title"), "Offline", false, false, Icons.Default.MenuBook, NeonCyan),
    HomeToolDef("print_studio", Strings.get(currentLang, "tool_print_studio"), "Design", false, false, Icons.Default.Print, NeonBlue),
    HomeToolDef("graphics_studio", Strings.get(currentLang, "tool_graphics_studio"), "Design", false, false, Icons.Default.Brush, NeonOrange),
    HomeToolDef("trend_research", Strings.get(currentLang, "tool_trend_research"), "Research", true, true, Icons.Default.TrendingUp, NeonPink),
    HomeToolDef("seo", Strings.get(currentLang, "tool_seo_package"), "Research", true, false, Icons.Default.QueryStats, NeonYellow),
    HomeToolDef("ai_idea", Strings.get(currentLang, "ai_idea_title"), "Research", true, false, Icons.Default.Lightbulb, NeonYellow)
)

fun resolveContinueWorkTarget(
    recentProject: ProjectEntity?,
    recentLibraryScript: ScriptLibraryEntity?,
    recentLegacyScript: ScriptEntity?
): ContinueWorkTarget {
    val projectTs = recentProject?.let { maxOf(it.lastOpenedAt, it.updatedAt) } ?: Long.MIN_VALUE
    val libScriptTs = recentLibraryScript?.updatedAt ?: Long.MIN_VALUE
    val legacyTs = recentLegacyScript?.updatedAt ?: Long.MIN_VALUE

    val maxTs = maxOf(projectTs, libScriptTs, legacyTs)
    if (maxTs == Long.MIN_VALUE) return ContinueWorkTarget.EmptyTarget

    return when (maxTs) {
        projectTs if recentProject != null -> ContinueWorkTarget.ProjectTarget(recentProject)
        libScriptTs if recentLibraryScript != null -> ContinueWorkTarget.LibraryScriptTarget(recentLibraryScript)
        else -> recentLegacyScript?.let { ContinueWorkTarget.LegacyScriptTarget(it) } ?: ContinueWorkTarget.EmptyTarget
    }
}

@Composable
fun HomeScreen(
    currentLang: AppLanguage,
    context: Context,
    userName: String,
    userPhotoUrl: String,
    uid: String,
    onNavigateToTool: (String, Int) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenPaywall: () -> Unit,
    onResumeProject: (ProjectEntity) -> Unit = { onOpenProjects() },
    onResumeScript: (String) -> Unit = { onNavigateToTool("script_lib", 1) },
    isAuthenticated: Boolean = uid.isNotBlank(),
    onLoginClick: () -> Unit = {},
    onSignUpClick: () -> Unit = {},
    onOpenExportHistory: () -> Unit = {},
    onOpenSecurity: () -> Unit = {},
    onLogout: () -> Unit = {},
    onDiscoverTool: (String) -> Unit = { toolId -> onNavigateToTool(toolId, 1) },
    onRequireAuthForAction: (String, String) -> Unit = { toolId, _ -> onNavigateToTool(toolId, 1) }
) {
    val colors = MaterialTheme.colorScheme
    val layoutDirection = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val configuration = LocalConfiguration.current

    var currentTab by remember { mutableStateOf("home") }
    var toolsTabCategoryFilter by remember { mutableStateOf<WorkspaceToolCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<WorkspaceToolCategory?>(null) }

    // Recent projects strictly from local Room repository when authenticated (zero network calls)
    val db = remember(context) { AppDatabase.getDatabase(context.applicationContext) }
    val recentProjects by remember(isAuthenticated, uid, db) {
        if (isAuthenticated && uid.isNotBlank()) {
            db.projectDao().getRecentProjects(5)
        } else {
            flowOf(emptyList())
        }
    }.collectAsState(initial = emptyList())

    val catalog = remember(currentLang) { buildWorkspaceToolCatalog(currentLang) }
    val filteredCatalog = remember(catalog, selectedCategory, searchQuery) {
        val q = searchQuery.trim()
        catalog.filter { item ->
            val matchesCat = selectedCategory == null || item.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                item.title.contains(q, ignoreCase = true) ||
                item.subtitle.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    val openToolsWithFilter: (WorkspaceToolCategory?) -> Unit = { cat ->
        toolsTabCategoryFilter = cat
        currentTab = "tools"
    }

    val handleQuickAction: (String, String) -> Unit = { routeOrTool, label ->
        if (routeOrTool == "projects") {
            onOpenProjects()
        } else {
            val targetRoute = AuthGateManager.mapToolIdToRoute(routeOrTool)
            val isPublicTool = AuthGateManager.classifyRoute(targetRoute) == RouteAccess.PUBLIC
            if (isAuthenticated || isPublicTool) {
                onNavigateToTool(routeOrTool, 1)
            } else {
                onRequireAuthForAction(routeOrTool, label)
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            val useRail = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || maxWidth >= 700.dp

            if (useRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    WorkspaceNavRail(
                        currentLang = currentLang,
                        currentTab = currentTab,
                        onSelectTab = { tab ->
                            if (tab == "tools") toolsTabCategoryFilter = null
                            currentTab = tab
                        },
                        onOpenProjects = onOpenProjects,
                        onOpenProfile = onOpenProfile
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        if (currentTab == "tools") {
                            ToolsScreen(
                                currentLang = currentLang,
                                onNavigateToTool = { toolId -> onNavigateToTool(toolId, 1) },
                                isAuthenticated = isAuthenticated,
                                onDiscoverTool = onDiscoverTool,
                                initialCategoryFilter = toolsTabCategoryFilter
                            )
                        } else {
                            HomeWorkspaceBody(
                                currentLang = currentLang,
                                isAuthenticated = isAuthenticated,
                                userName = userName,
                                userPhotoUrl = userPhotoUrl,
                                recentProjects = recentProjects,
                                searchQuery = searchQuery,
                                onSearchQueryChange = { searchQuery = it },
                                selectedCategory = selectedCategory,
                                onSelectCategory = { selectedCategory = it },
                                filteredCatalog = filteredCatalog,
                                onExploreTools = { openToolsWithFilter(null) },
                                onViewCategory = { cat -> openToolsWithFilter(cat) },
                                onToolClick = { tool ->
                                    val isPublicTool = AuthGateManager.classifyRoute(
                                        AuthGateManager.mapToolIdToRoute(tool.id)
                                    ) == RouteAccess.PUBLIC
                                    if (!isAuthenticated && !isPublicTool) onDiscoverTool(tool.id)
                                    else onNavigateToTool(tool.id, if (tool.isSoon) 2 else 1)
                                },
                                onQuickAction = handleQuickAction,
                                onResumeProject = onResumeProject,
                                onOpenProjects = onOpenProjects,
                                onOpenProfile = onOpenProfile,
                                onOpenExportHistory = onOpenExportHistory,
                                onOpenSettings = onOpenSettings,
                                onOpenSecurity = onOpenSecurity,
                                onLoginClick = onLoginClick,
                                onSignUpClick = onSignUpClick,
                                onLogout = onLogout
                            )
                        }
                    }
                }
            } else {
                Scaffold(
                    containerColor = colors.background,
                    contentWindowInsets = WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    ),
                    bottomBar = {
                        WorkspaceBottomBar(
                            currentLang = currentLang,
                            currentTab = currentTab,
                            onSelectTab = { tab ->
                                if (tab == "tools") toolsTabCategoryFilter = null
                                currentTab = tab
                            },
                            onOpenProjects = onOpenProjects,
                            onOpenProfile = onOpenProfile
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (currentTab == "tools") {
                            ToolsScreen(
                                currentLang = currentLang,
                                onNavigateToTool = { toolId -> onNavigateToTool(toolId, 1) },
                                isAuthenticated = isAuthenticated,
                                onDiscoverTool = onDiscoverTool,
                                initialCategoryFilter = toolsTabCategoryFilter
                            )
                        } else {
                            HomeWorkspaceBody(
                                currentLang = currentLang,
                                isAuthenticated = isAuthenticated,
                                userName = userName,
                                userPhotoUrl = userPhotoUrl,
                                recentProjects = recentProjects,
                                searchQuery = searchQuery,
                                onSearchQueryChange = { searchQuery = it },
                                selectedCategory = selectedCategory,
                                onSelectCategory = { selectedCategory = it },
                                filteredCatalog = filteredCatalog,
                                onExploreTools = { openToolsWithFilter(null) },
                                onViewCategory = { cat -> openToolsWithFilter(cat) },
                                onToolClick = { tool ->
                                    val isPublicTool = AuthGateManager.classifyRoute(
                                        AuthGateManager.mapToolIdToRoute(tool.id)
                                    ) == RouteAccess.PUBLIC
                                    if (!isAuthenticated && !isPublicTool) onDiscoverTool(tool.id)
                                    else onNavigateToTool(tool.id, if (tool.isSoon) 2 else 1)
                                },
                                onQuickAction = handleQuickAction,
                                onResumeProject = onResumeProject,
                                onOpenProjects = onOpenProjects,
                                onOpenProfile = onOpenProfile,
                                onOpenExportHistory = onOpenExportHistory,
                                onOpenSettings = onOpenSettings,
                                onOpenSecurity = onOpenSecurity,
                                onLoginClick = onLoginClick,
                                onSignUpClick = onSignUpClick,
                                onLogout = onLogout
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeWorkspaceBody(
    currentLang: AppLanguage,
    isAuthenticated: Boolean,
    userName: String,
    userPhotoUrl: String,
    recentProjects: List<ProjectEntity>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    selectedCategory: WorkspaceToolCategory?,
    onSelectCategory: (WorkspaceToolCategory?) -> Unit,
    filteredCatalog: List<com.alaminitbd.onecreatorsoft.ui.components.WorkspaceToolCardItem>,
    onExploreTools: () -> Unit,
    onViewCategory: (WorkspaceToolCategory) -> Unit,
    onToolClick: (com.alaminitbd.onecreatorsoft.ui.components.WorkspaceToolCardItem) -> Unit,
    onQuickAction: (String, String) -> Unit,
    onResumeProject: (ProjectEntity) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenExportHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSecurity: () -> Unit,
    onLoginClick: () -> Unit,
    onSignUpClick: () -> Unit,
    onLogout: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val visibleCategories = remember(selectedCategory) {
        if (selectedCategory != null) listOf(selectedCategory)
        else WorkspaceToolCategory.values().toList()
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .testTag("home_workspace_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item(key = "header") {
                WorkspaceTopHeader(
                    currentLang = currentLang,
                    isAuthenticated = isAuthenticated,
                    userName = userName,
                    userPhotoUrl = userPhotoUrl,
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

            item(key = "hero") {
                WorkspaceHeroSection(
                    currentLang = currentLang,
                    isAuthenticated = isAuthenticated,
                    userName = userName,
                    onExploreTools = onExploreTools,
                    onLoginClick = onLoginClick,
                    onSignUpClick = onSignUpClick
                )
            }

            item(key = "quick_actions") {
                QuickActionsSection(
                    currentLang = currentLang,
                    isAuthenticated = isAuthenticated,
                    onActionTriggered = onQuickAction
                )
            }

            item(key = "recent_projects") {
                RecentProjectsSection(
                    currentLang = currentLang,
                    isAuthenticated = isAuthenticated,
                    recentProjects = recentProjects,
                    onResumeProject = onResumeProject,
                    onOpenProjects = onOpenProjects,
                    onExploreTools = onExploreTools,
                    onSignUpClick = onSignUpClick
                )
            }

            item(key = "search_and_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    onValueChange = onSearchQueryChange,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                                    cursorBrush = SolidColor(colors.primary),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("home_search_input")
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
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
                            border = BorderStroke(
                                1.dp,
                                if (allSelected) colors.primary else colors.outlineVariant
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectCategory(null) }
                                .testTag("home_filter_all")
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
                                border = BorderStroke(
                                    1.dp,
                                    if (isSel) colors.primary else colors.outlineVariant
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectCategory(if (isSel) null else cat) }
                                    .testTag("home_filter_${cat.name.lowercase()}")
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
                }
            }

            if (filteredCatalog.isEmpty()) {
                item(key = "empty_search") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceContainer,
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = Strings.get(currentLang, "no_matching_tools"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                visibleCategories.forEach { cat ->
                    val toolsInCat = filteredCatalog.filter { it.category == cat }
                    if (toolsInCat.isNotEmpty()) {
                        item(key = "cat_${cat.name}") {
                            WorkspaceCategorySection(
                                currentLang = currentLang,
                                category = cat,
                                tools = toolsInCat,
                                onToolClick = onToolClick,
                                onViewAllClick = { onViewCategory(cat) }
                            )
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}
