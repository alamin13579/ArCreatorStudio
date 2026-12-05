package com.alaminitbd.onecreatorsoft.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alaminitbd.onecreatorsoft.data.*
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    currentLang: AppLanguage,
    projectRepository: ProjectRepository,
    scope: CoroutineScope,
    onNavigateBack: () -> Unit,
    onOpenStudioForProject: (String) -> Unit = {},
    onOpenVideoEditorForProject: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedSection by remember { mutableStateOf("ACTIVE") } // "ACTIVE", "ARCHIVED", "TRASH", "FAVORITES"
    var selectedProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var sortBy by remember { mutableStateOf("updated") } // "name", "updated", "opened"

    // Dialog States
    var showCreateDialog by remember { mutableStateOf(false) }
    var newProjectName by remember { mutableStateOf("") }
    var newProjectDesc by remember { mutableStateOf("") }
    var newProjectType by remember { mutableStateOf("video") }

    // Counts
    val activeCount by projectRepository.getActiveProjectsCount().collectAsState(initial = 0)
    val archivedCount by projectRepository.getArchivedProjectsCount().collectAsState(initial = 0)
    val trashCount by projectRepository.getTrashProjectsCount().collectAsState(initial = 0)
    val favoriteCount by projectRepository.getFavoriteProjectsCount().collectAsState(initial = 0)

    val activeList by projectRepository.getProjectsByStatus(ProjectStatus.ACTIVE).collectAsState(initial = emptyList())
    val archivedList by projectRepository.getProjectsByStatus(ProjectStatus.ARCHIVED).collectAsState(initial = emptyList())
    val trashList by projectRepository.getProjectsByStatus(ProjectStatus.TRASH).collectAsState(initial = emptyList())
    val favoritesList by projectRepository.getFavoriteProjects().collectAsState(initial = emptyList())

    val currentList = when (selectedSection) {
        "ARCHIVED" -> archivedList
        "TRASH" -> trashList
        "FAVORITES" -> favoritesList
        else -> activeList
    }

    val filteredList = currentList.filter {
        if (searchQuery.isBlank()) true
        else it.name.contains(searchQuery, ignoreCase = true) || it.description.contains(searchQuery, ignoreCase = true)
    }.let { list ->
        when (sortBy) {
            "name" -> list.sortedBy { it.name.lowercase() }
            "opened" -> list.sortedByDescending { it.lastOpenedAt }
            else -> list.sortedByDescending { it.updatedAt }
        }
    }

    if (selectedProject != null) {
        ProjectDetailsScreen(
            currentLang = currentLang,
            project = selectedProject!!,
            projectRepository = projectRepository,
            scope = scope,
            onBack = { selectedProject = null },
            onOpenStudio = onOpenStudioForProject,
            onOpenVideoEditor = onOpenVideoEditorForProject
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppLogo(
                            size = 26.dp,
                            contentDescription = Strings.get(currentLang, "app_name")
                        )
                        Text(
                            text = Strings.get(currentLang, "project_manager"),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF131D31))
            )
        },
        floatingActionButton = {
            if (selectedSection == "ACTIVE") {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = Color(0xFF2563EB),
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New Project")
                }
            }
        },
        containerColor = BackgroundDark
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Metrics Row Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = Strings.get(currentLang, "active_projects"),
                    count = activeCount,
                    color = Color(0xFF38BDF8),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = Strings.get(currentLang, "favorite_projects"),
                    count = favoriteCount,
                    color = Color(0xFFFFB703),
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = Strings.get(currentLang, "archived_projects"),
                    count = archivedCount,
                    color = Color(0xFF94A3B8),
                    modifier = Modifier.weight(1f)
                )
            }

            // Search Bar & Sort Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search projects...", color = Color(0xFF64748B), fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = Color(0xFF94A3B8)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF94A3B8))
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color(0xFF1E293B),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            // Tabs Row (Active, Favorites, Archived, Trash)
            TabRow(
                selectedTabIndex = when (selectedSection) {
                    "FAVORITES" -> 1
                    "ARCHIVED" -> 2
                    "TRASH" -> 3
                    else -> 0
                },
                containerColor = Color(0xFF131D31),
                contentColor = Color.White,
                indicator = { tabPositions ->
                    val index = when (selectedSection) {
                        "FAVORITES" -> 1
                        "ARCHIVED" -> 2
                        "TRASH" -> 3
                        else -> 0
                    }
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[index]),
                        color = Color(0xFF38BDF8)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
            ) {
                Tab(
                    selected = selectedSection == "ACTIVE",
                    onClick = { selectedSection = "ACTIVE" },
                    text = { Text("${Strings.get(currentLang, "active_tab")} ($activeCount)", fontSize = 12.sp) }
                )
                Tab(
                    selected = selectedSection == "FAVORITES",
                    onClick = { selectedSection = "FAVORITES" },
                    text = { Text("${Strings.get(currentLang, "favorites_tab")} ($favoriteCount)", fontSize = 12.sp) }
                )
                Tab(
                    selected = selectedSection == "ARCHIVED",
                    onClick = { selectedSection = "ARCHIVED" },
                    text = { Text("${Strings.get(currentLang, "archived_tab")} ($archivedCount)", fontSize = 12.sp) }
                )
                Tab(
                    selected = selectedSection == "TRASH",
                    onClick = { selectedSection = "TRASH" },
                    text = { Text("${Strings.get(currentLang, "trash_tab")} ($trashCount)", fontSize = 12.sp) }
                )
            }

            // Project List or Empty State
            if (filteredList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = Color(0xFF475569),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = Strings.get(currentLang, "no_projects_found"),
                            color = Color(0xFF94A3B8),
                            fontSize = 14.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredList, key = { it.id }) { proj ->
                        ProjectItemCard(
                            project = proj,
                            currentLang = currentLang,
                            onOpen = {
                                scope.launch { projectRepository.openProject(proj.id) }
                                selectedProject = proj
                            },
                            onToggleFavorite = {
                                scope.launch { projectRepository.toggleFavorite(proj.id, proj.isFavorite) }
                            },
                            onArchive = {
                                scope.launch {
                                    projectRepository.archiveProject(proj.id)
                                    Toast.makeText(context, "Project archived", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onRestore = {
                                scope.launch {
                                    projectRepository.restoreProject(proj.id)
                                    Toast.makeText(context, "Project restored", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onMoveToTrash = {
                                scope.launch {
                                    projectRepository.moveToTrash(proj.id)
                                    Toast.makeText(context, "Moved to Trash", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onDuplicate = {
                                scope.launch {
                                    projectRepository.duplicateProject(proj.id)
                                    Toast.makeText(context, "Project duplicated", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onPermanentDelete = {
                                scope.launch {
                                    projectRepository.permanentlyDeleteProject(proj.id)
                                    Toast.makeText(context, "Project deleted permanently", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }
        }

        // Create Project Dialog
        if (showCreateDialog) {
            AlertDialog(
                onDismissRequest = { showCreateDialog = false },
                containerColor = Color(0xFF161F33),
                title = { Text(Strings.get(currentLang, "new_project"), color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = newProjectName,
                            onValueChange = { newProjectName = it },
                            label = { Text(Strings.get(currentLang, "project_name")) },
                            placeholder = { Text(Strings.get(currentLang, "default_project_name"), color = Color(0xFF64748B)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newProjectDesc,
                            onValueChange = { newProjectDesc = it },
                            label = { Text(Strings.get(currentLang, "project_description")) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(90.dp)
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val finalName = if (newProjectName.isNotBlank()) newProjectName.trim() else Strings.get(currentLang, "default_project_name")
                            scope.launch {
                                val created = projectRepository.createProject(
                                    name = finalName,
                                    description = newProjectDesc,
                                    projectType = newProjectType,
                                    language = currentLang.code
                                )
                                selectedProject = created
                                newProjectName = ""
                                newProjectDesc = ""
                                showCreateDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) {
                        Text(Strings.get(currentLang, "create_project"))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateDialog = false }) {
                        Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                    }
                }
            )
        }
    }
}

@Composable
fun MetricCard(
    title: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF161F33),
        border = BorderStroke(1.dp, Color(0xFF1E293B)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, fontSize = 11.sp, color = Color(0xFF94A3B8), maxLines = 1)
            Spacer(modifier = Modifier.height(4.dp))
            Text(count.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}

@Composable
fun ProjectItemCard(
    project: ProjectEntity,
    currentLang: AppLanguage,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onArchive: () -> Unit,
    onRestore: () -> Unit,
    onMoveToTrash: () -> Unit,
    onDuplicate: () -> Unit,
    onPermanentDelete: () -> Unit
) {
    var expandedMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val sdf = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF161F33),
        border = BorderStroke(1.dp, if (project.isFavorite) Color(0x66FFB703) else Color(0xFF1E293B)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Project Type Badge Icon
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E293B)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (project.projectType) {
                        "audio" -> Icons.Default.Audiotrack
                        "script" -> Icons.Default.Description
                        else -> Icons.Default.Movie
                    },
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = project.name,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (project.isFavorite) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Favorite",
                            tint = Color(0xFFFFB703),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                if (project.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = project.description,
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Updated: ${sdf.format(Date(project.updatedAt))}",
                    fontSize = 11.sp,
                    color = Color(0xFF64748B)
                )
            }

            // Quick actions menu
            Box {
                IconButton(onClick = { expandedMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Menu", tint = Color(0xFF94A3B8))
                }
                DropdownMenu(
                    expanded = expandedMenu,
                    onDismissRequest = { expandedMenu = false },
                    modifier = Modifier.background(Color(0xFF1E293B))
                ) {
                    DropdownMenuItem(
                        text = { Text(if (project.isFavorite) "Remove Favorite" else "Favorite", color = Color.White) },
                        onClick = { expandedMenu = false; onToggleFavorite() },
                        leadingIcon = { Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFB703)) }
                    )
                    DropdownMenuItem(
                        text = { Text(Strings.get(currentLang, "duplicate"), color = Color.White) },
                        onClick = { expandedMenu = false; onDuplicate() },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color(0xFF38BDF8)) }
                    )
                    if (project.status == ProjectStatus.ACTIVE) {
                        DropdownMenuItem(
                            text = { Text(Strings.get(currentLang, "archive"), color = Color.White) },
                            onClick = { expandedMenu = false; onArchive() },
                            leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null, tint = Color(0xFF94A3B8)) }
                        )
                        DropdownMenuItem(
                            text = { Text(Strings.get(currentLang, "move_to_trash"), color = Color(0xFFEF4444)) },
                            onClick = { expandedMenu = false; onMoveToTrash() },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444)) }
                        )
                    } else if (project.status == ProjectStatus.ARCHIVED) {
                        DropdownMenuItem(
                            text = { Text(Strings.get(currentLang, "restore"), color = Color(0xFF38BDF8)) },
                            onClick = { expandedMenu = false; onRestore() },
                            leadingIcon = { Icon(Icons.Default.Unarchive, contentDescription = null, tint = Color(0xFF38BDF8)) }
                        )
                        DropdownMenuItem(
                            text = { Text(Strings.get(currentLang, "move_to_trash"), color = Color(0xFFEF4444)) },
                            onClick = { expandedMenu = false; onMoveToTrash() },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444)) }
                        )
                    } else {
                        // TRASH
                        DropdownMenuItem(
                            text = { Text(Strings.get(currentLang, "restore"), color = Color(0xFF38BDF8)) },
                            onClick = { expandedMenu = false; onRestore() },
                            leadingIcon = { Icon(Icons.Default.RestoreFromTrash, contentDescription = null, tint = Color(0xFF38BDF8)) }
                        )
                        DropdownMenuItem(
                            text = { Text(Strings.get(currentLang, "delete_permanently"), color = Color(0xFFEF4444)) },
                            onClick = { expandedMenu = false; showDeleteConfirm = true },
                            leadingIcon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color(0xFFEF4444)) }
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = Color(0xFF161F33),
            title = { Text(Strings.get(currentLang, "delete_permanently"), color = Color.White) },
            text = { Text(Strings.get(currentLang, "delete_project_warning"), color = Color(0xFFCBD5E1)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onPermanentDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(Strings.get(currentLang, "delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDetailsScreen(
    currentLang: AppLanguage,
    project: ProjectEntity,
    projectRepository: ProjectRepository,
    scope: CoroutineScope,
    onBack: () -> Unit,
    onOpenStudio: (String) -> Unit = {},
    onOpenVideoEditor: (String) -> Unit = {}
) {
    androidx.activity.compose.BackHandler {
        onBack()
    }
    val context = LocalContext.current
    var currentSubTab by remember { mutableIntStateOf(0) } // 0: Media, 1: Scripts, 2: Folders, 3: Settings
    val mediaAssets by projectRepository.getMediaAssets(project.id).collectAsState(initial = emptyList())
    val scripts by projectRepository.getProjectScripts(project.id).collectAsState(initial = emptyList())

    // Rename dialog
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf(project.name) }

    // Media Picker launcher
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) {
                // Ignore if not supported
            }

            scope.launch {
                val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val mediaType = when {
                    mimeType.startsWith("video/") -> MediaType.VIDEO
                    mimeType.startsWith("audio/") -> MediaType.AUDIO
                    mimeType.startsWith("image/") -> MediaType.IMAGE
                    else -> MediaType.OTHER
                }
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "imported_media"

                projectRepository.importMedia(
                    projectId = project.id,
                    sourceUri = uri,
                    fileName = fileName,
                    mediaType = mediaType,
                    mimeType = mimeType
                )
                Toast.makeText(context, "Media imported to project", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Add Script Dialog
    var showAddScriptDialog by remember { mutableStateOf(false) }
    var scriptTitleInput by remember { mutableStateOf("") }
    var scriptContentInput by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(project.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        Text(project.projectType.uppercase(), fontSize = 11.sp, color = Color(0xFF38BDF8))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { onOpenVideoEditor(project.id) }) {
                        Icon(Icons.Default.MovieFilter, contentDescription = Strings.get(currentLang, "tool_video_editor"), tint = Color(0xFFA855F7))
                    }
                    IconButton(onClick = { onOpenStudio(project.id) }) {
                        Icon(Icons.Default.Videocam, contentDescription = Strings.get(currentLang, "record_in_studio"), tint = Color(0xFF38BDF8))
                    }
                    IconButton(onClick = { showRenameDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "Rename", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF131D31))
            )
        },
        floatingActionButton = {
            if (currentSubTab == 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FloatingActionButton(
                        onClick = { onOpenStudio(project.id) },
                        containerColor = Color(0xFFFF1744),
                        contentColor = Color.White
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = Strings.get(currentLang, "record_in_studio"))
                    }
                    FloatingActionButton(
                        onClick = { mediaPickerLauncher.launch(arrayOf("*/*")) },
                        containerColor = Color(0xFF2563EB),
                        contentColor = Color.White
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Import Media")
                    }
                }
            } else if (currentSubTab == 1) {
                FloatingActionButton(
                    onClick = { showAddScriptDialog = true },
                    containerColor = Color(0xFF2563EB),
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Script")
                }
            }
        },
        containerColor = BackgroundDark
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(
                selectedTabIndex = currentSubTab,
                containerColor = Color(0xFF131D31),
                contentColor = Color.White,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(tabPositions[currentSubTab]),
                        color = Color(0xFF38BDF8)
                    )
                }
            ) {
                Tab(
                    selected = currentSubTab == 0,
                    onClick = { currentSubTab = 0 },
                    text = { Text("${Strings.get(currentLang, "media_library")} (${mediaAssets.size})", fontSize = 12.sp) }
                )
                Tab(
                    selected = currentSubTab == 1,
                    onClick = { currentSubTab = 1 },
                    text = { Text("${Strings.get(currentLang, "scripts")} (${scripts.size})", fontSize = 12.sp) }
                )
                Tab(
                    selected = currentSubTab == 2,
                    onClick = { currentSubTab = 2 },
                    text = { Text("${Strings.get(currentLang, "folders_tab")} (11)", fontSize = 12.sp) }
                )
            }

            when (currentSubTab) {
                0 -> {
                    // Media Library tab
                    if (mediaAssets.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                                Icon(Icons.Default.PermMedia, contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(60.dp))
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = Strings.get(currentLang, "no_imported_media"),
                                    color = Color(0xFF94A3B8),
                                    fontSize = 14.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(mediaAssets, key = { it.id }) { asset ->
                                MediaAssetCard(
                                    asset = asset,
                                    onDelete = {
                                        scope.launch {
                                            projectRepository.removeMediaAsset(asset, deleteLocalFile = false)
                                            Toast.makeText(context, "Asset removed from project", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                1 -> {
                    // Scripts tab
                    if (scripts.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(60.dp))
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = Strings.get(currentLang, "no_scripts_yet"),
                                    color = Color(0xFF94A3B8),
                                    fontSize = 14.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(scripts, key = { it.id }) { script ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF161F33),
                                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(script.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            IconButton(onClick = {
                                                scope.launch { projectRepository.deleteProjectScript(script.id) }
                                            }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444))
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(script.content, fontSize = 13.sp, color = Color(0xFFCBD5E1), maxLines = 4)
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // Folders tab
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(ProjectStorageManager.ALL_FOLDERS) { folderName ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF161F33),
                                border = BorderStroke(1.dp, Color(0xFF1E293B))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Folder, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(24.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(folderName, fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showRenameDialog) {
            AlertDialog(
                onDismissRequest = { showRenameDialog = false },
                containerColor = Color(0xFF161F33),
                title = { Text(Strings.get(currentLang, "rename_project"), color = Color.White) },
                text = {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (renameText.isNotBlank()) {
                                scope.launch {
                                    projectRepository.renameProject(project.id, renameText.trim())
                                    showRenameDialog = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) {
                        Text(Strings.get(currentLang, "save"))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRenameDialog = false }) {
                        Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                    }
                }
            )
        }

        if (showAddScriptDialog) {
            AlertDialog(
                onDismissRequest = { showAddScriptDialog = false },
                containerColor = Color(0xFF161F33),
                title = { Text(Strings.get(currentLang, "create_new_script"), color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = scriptTitleInput,
                            onValueChange = { scriptTitleInput = it },
                            label = { Text(Strings.get(currentLang, "script_title_hint")) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = scriptContentInput,
                            onValueChange = { scriptContentInput = it },
                            label = { Text(Strings.get(currentLang, "script_body_hint")) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (scriptTitleInput.isNotBlank()) {
                                scope.launch {
                                    projectRepository.saveProjectScript(
                                        projectId = project.id,
                                        title = scriptTitleInput.trim(),
                                        content = scriptContentInput,
                                        language = currentLang.code
                                    )
                                    scriptTitleInput = ""
                                    scriptContentInput = ""
                                    showAddScriptDialog = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                    ) {
                        Text(Strings.get(currentLang, "save"))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAddScriptDialog = false }) {
                        Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                    }
                }
            )
        }
    }
}

@Composable
fun MediaAssetCard(
    asset: MediaAssetEntity,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF161F33),
        border = BorderStroke(1.dp, Color(0xFF1E293B)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1E293B)),
                contentAlignment = Alignment.Center
            ) {
                if (asset.thumbnailUri != null) {
                    AsyncImage(
                        model = asset.thumbnailUri,
                        contentDescription = asset.displayName,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = when (asset.mediaType) {
                            MediaType.VIDEO -> Icons.Default.Videocam
                            MediaType.AUDIO -> Icons.Default.MusicNote
                            MediaType.IMAGE -> Icons.Default.Image
                            else -> Icons.Default.InsertDriveFile
                        },
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = asset.displayName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${asset.mediaType} • ${asset.mimeType}",
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
            }

            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFEF4444))
            }
        }
    }
}
