package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.alaminitbd.onecreatorsoft.audio.mastering.DeleteActionOutcome
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.RecycleBinEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.services.ExternalIntentService
import kotlinx.coroutines.launch
import java.io.File

private enum class StorageDetailTab { PROJECTS, LARGEST_FILES, EXPORTS, RECYCLE_BIN }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageInspectorScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit,
    onOpenProject: (projectId: String, projectType: String) -> Unit,
    onOpenRecycleBin: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }

    var snapshot by remember { mutableStateOf<StorageInspectorSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var activeTab by remember { mutableStateOf(StorageDetailTab.PROJECTS) }
    var confirmDeleteFile by remember { mutableStateOf<ManagedFileItem?>(null) }
    var confirmDeleteRecycleItem by remember { mutableStateOf<RecycleBinEntity?>(null) }

    fun reloadSnapshot() {
        isLoading = true
        scope.launch {
            snapshot = StorageInspectorEngine.inspectStorage(context, database)
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        reloadSnapshot()
    }

    fun openFileSafely(file: File, mimeType: String) {
        if (!file.exists()) {
            Toast.makeText(context, Strings.get(currentLang, "storage_file_missing"), Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ExternalIntentService.launchIntent(
                context = context,
                intent = intent,
                fallbackMessage = Strings.get(currentLang, "no_app_for_link")
            )
        }.onFailure {
            Toast.makeText(context, Strings.get(currentLang, "no_app_for_link"), Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFileSafely(file: File, mimeType: String) {
        if (!file.exists()) {
            Toast.makeText(context, Strings.get(currentLang, "storage_file_missing"), Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ExternalIntentService.shareChooser(
                context = context,
                intent = intent,
                chooserTitle = Strings.get(currentLang, "share"),
                fallbackMessage = Strings.get(currentLang, "no_app_for_link")
            )
        }
    }

    Scaffold(
        containerColor = Color(0xFF090D16),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = Strings.get(currentLang, "storage_inspector_title"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = Strings.get(currentLang, "storage_inspector_subtitle"),
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("storage_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { reloadSnapshot() }, modifier = Modifier.testTag("storage_refresh_button")) {
                        Icon(Icons.Default.Refresh, contentDescription = Strings.get(currentLang, "refresh"), tint = Color(0xFF00E5FF))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF090D16))
            )
        }
    ) { innerPadding ->
        val data = snapshot
        if (isLoading && data == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color(0xFF00E5FF))
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
        ) {
            if (data != null) {
                // Overview Card: Managed Storage vs Device Available
                item {
                    Surface(
                        color = Color(0xFF131D31),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(Strings.get(currentLang, "managed_storage_total"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                                    Text(
                                        text = Formatter.formatShortFileSize(context, data.totalManagedBytes),
                                        color = Color(0xFF00E5FF),
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(Strings.get(currentLang, "device_available_storage"), color = Color(0xFF94A3B8), fontSize = 12.sp)
                                    Text(
                                        text = data.availableDeviceBytes?.let { Formatter.formatShortFileSize(context, it) }
                                            ?: Strings.get(currentLang, "storage_measurement_unavailable"),
                                        color = Color(0xFF00E676),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val freed = StorageInspectorEngine.clearAppTemporaryCache(context)
                                            val freedFmt = Formatter.formatShortFileSize(context, freed)
                                            Toast.makeText(
                                                context,
                                                "${Strings.get(currentLang, "cache_cleared_detail")}: $freedFmt",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            reloadSnapshot()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("clear_temp_cache_button")
                                ) {
                                    Icon(Icons.Default.CleaningServices, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(Strings.get(currentLang, "clear_cache"), color = Color.White, fontSize = 12.sp)
                                }

                                OutlinedButton(
                                    onClick = onOpenRecycleBin,
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("open_recycle_bin_button")
                                ) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(Strings.get(currentLang, "recycle_bin_title"), color = Color(0xFFF59E0B), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                // Category Breakdown Card
                item {
                    Surface(
                        color = Color(0xFF131D31),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(Strings.get(currentLang, "storage_categories_heading"), color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            val totalForBar = data.totalManagedBytes.coerceAtLeast(1L)
                            data.categories.forEach { cat ->
                                val dotColor = when (cat.type) {
                                    StorageCategoryType.PROJECTS -> Color(0xFF38BDF8)
                                    StorageCategoryType.RECORDINGS -> Color(0xFFF43F5E)
                                    StorageCategoryType.VIDEO_EXPORTS -> Color(0xFFA855F7)
                                    StorageCategoryType.AUDIO_EXPORTS -> Color(0xFF10B981)
                                    StorageCategoryType.IMAGES_GRAPHICS -> Color(0xFF00E5FF)
                                    StorageCategoryType.TEMPORARY_CACHE -> Color(0xFF94A3B8)
                                    StorageCategoryType.RECYCLE_BIN -> Color(0xFFF59E0B)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${Strings.get(currentLang, cat.type.labelKey)} (${cat.fileCount})",
                                                color = Color.White,
                                                fontSize = 12.sp
                                            )
                                        }
                                        Text(
                                            text = Formatter.formatShortFileSize(context, cat.totalBytes),
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (cat.totalBytes.toFloat() / totalForBar.toFloat()).coerceIn(0f, 1f) },
                                        color = dotColor,
                                        trackColor = Color(0xFF0F172A),
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                                    )
                                }
                            }
                        }
                    }
                }

                // Detail Tab Selector
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val tabs = listOf(
                            StorageDetailTab.PROJECTS to Strings.get(currentLang, "projects"),
                            StorageDetailTab.LARGEST_FILES to Strings.get(currentLang, "storage_largest_files"),
                            StorageDetailTab.EXPORTS to Strings.get(currentLang, "exports"),
                            StorageDetailTab.RECYCLE_BIN to Strings.get(currentLang, "trash_tab")
                        )
                        tabs.forEach { (tab, label) ->
                            FilterChip(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                when (activeTab) {
                    StorageDetailTab.PROJECTS -> {
                        if (data.projectUsages.isEmpty()) {
                            item { EmptyStorageHint(Strings.get(currentLang, "no_projects_found")) }
                        } else {
                            items(data.projectUsages, key = { it.projectId }) { proj ->
                                Surface(
                                    color = Color(0xFF131D31),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenProject(proj.projectId, proj.projectType) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(proj.projectName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = "${proj.fileCount} ${Strings.get(currentLang, "storage_files_unit")} • ${Formatter.formatShortFileSize(context, proj.totalBytes)}",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 12.sp
                                            )
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF38BDF8))
                                    }
                                }
                            }
                        }
                    }

                    StorageDetailTab.LARGEST_FILES -> {
                        if (data.largestFiles.isEmpty()) {
                            item { EmptyStorageHint(Strings.get(currentLang, "storage_no_files")) }
                        } else {
                            items(data.largestFiles, key = { it.file.absolutePath }) { item ->
                                Surface(
                                    color = Color(0xFF131D31),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.displayName, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = "${Strings.get(currentLang, item.category.labelKey)} • ${Formatter.formatShortFileSize(context, item.sizeBytes)}",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                        }
                                        IconButton(onClick = { openFileSafely(item.file, item.mimeType) }) {
                                            Icon(Icons.Default.OpenInNew, contentDescription = Strings.get(currentLang, "export_history_open"), tint = Color(0xFF00E5FF), modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { shareFileSafely(item.file, item.mimeType) }) {
                                            Icon(Icons.Default.Share, contentDescription = Strings.get(currentLang, "share"), tint = Color(0xFFA855F7), modifier = Modifier.size(18.dp))
                                        }
                                        if (item.isDeletableToolboxFile) {
                                            IconButton(onClick = { confirmDeleteFile = item }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = Strings.get(currentLang, "delete"), tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    StorageDetailTab.EXPORTS -> {
                        if (data.recentExports.isEmpty()) {
                            item { EmptyStorageHint(Strings.get(currentLang, "export_history_empty")) }
                        } else {
                            items(data.recentExports, key = { it.id }) { exp ->
                                Surface(
                                    color = Color(0xFF131D31),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(exp.fileName, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = "${exp.exportFormat} • ${Formatter.formatShortFileSize(context, exp.fileSize)}",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                        }
                                        val filePath = runCatching { Uri.parse(exp.fileUri).takeIf { it.scheme == "file" }?.path }.getOrNull()
                                        if (filePath != null) {
                                            val f = File(filePath)
                                            IconButton(onClick = { openFileSafely(f, exp.mimeType) }) {
                                                Icon(Icons.Default.OpenInNew, contentDescription = Strings.get(currentLang, "export_history_open"), tint = Color(0xFF00E5FF), modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = { shareFileSafely(f, exp.mimeType) }) {
                                                Icon(Icons.Default.Share, contentDescription = Strings.get(currentLang, "share"), tint = Color(0xFFA855F7), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    StorageDetailTab.RECYCLE_BIN -> {
                        if (data.recycleBinItems.isEmpty()) {
                            item { EmptyStorageHint(Strings.get(currentLang, "recycle_bin_empty")) }
                        } else {
                            items(data.recycleBinItems, key = { it.id }) { item ->
                                Surface(
                                    color = Color(0xFF131D31),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.displayName, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = "${item.projectName} • ${Formatter.formatShortFileSize(context, item.fileSize)}",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                val outcome = StorageInspectorEngine.restoreRecycleBinItem(context, database, item.id)
                                                val msg = when (outcome) {
                                                    is DeleteActionOutcome.Restored -> Strings.get(currentLang, "recycle_bin_restore")
                                                    is DeleteActionOutcome.Failed -> outcome.reason
                                                    else -> Strings.get(currentLang, "error")
                                                }
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                reloadSnapshot()
                                            }
                                        }) {
                                            Icon(Icons.Default.RestoreFromTrash, contentDescription = Strings.get(currentLang, "recycle_bin_restore"), tint = Color(0xFF00E676), modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { confirmDeleteRecycleItem = item }) {
                                            Icon(Icons.Default.DeleteForever, contentDescription = Strings.get(currentLang, "recycle_bin_delete_perm"), tint = Color(0xFFF87171), modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Explicit confirmation dialog for deleting standalone toolbox exports
    val pendingFile = confirmDeleteFile
    if (pendingFile != null) {
        AlertDialog(
            onDismissRequest = { confirmDeleteFile = null },
            containerColor = Color(0xFF0F172A),
            title = { Text(Strings.get(currentLang, "confirm_delete_file_title"), color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "${pendingFile.displayName}\n\n${Strings.get(currentLang, "confirm_delete_file_msg")}",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteFile = null
                        val deleted = StorageInspectorEngine.deleteStandaloneToolboxFile(pendingFile.file, context.filesDir)
                        if (deleted) reloadSnapshot()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(Strings.get(currentLang, "delete"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteFile = null }) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            }
        )
    }

    // Explicit confirmation dialog for permanent Recycle Bin deletion
    val pendingRecycle = confirmDeleteRecycleItem
    if (pendingRecycle != null) {
        AlertDialog(
            onDismissRequest = { confirmDeleteRecycleItem = null },
            containerColor = Color(0xFF0F172A),
            title = { Text(Strings.get(currentLang, "recycle_bin_confirm_delete_title"), color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "${pendingRecycle.displayName}\n\n${Strings.get(currentLang, "recycle_bin_confirm_delete_msg")}",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteRecycleItem = null
                        scope.launch {
                            val outcome = StorageInspectorEngine.permanentlyDeleteRecycleBinItem(context, database, pendingRecycle.id)
                            if (outcome is DeleteActionOutcome.BlockedProtectedOriginal || outcome is DeleteActionOutcome.Failed) {
                                val msg = when (outcome) {
                                    is DeleteActionOutcome.BlockedProtectedOriginal -> outcome.reason
                                    is DeleteActionOutcome.Failed -> outcome.reason
                                    else -> ""
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            }
                            reloadSnapshot()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(Strings.get(currentLang, "recycle_bin_delete_perm"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteRecycleItem = null }) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@Composable
private fun EmptyStorageHint(text: String) {
    Surface(
        color = Color(0xFF131D31),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Color(0xFF1E293B)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            color = Color(0xFF94A3B8),
            fontSize = 12.sp,
            modifier = Modifier.padding(18.dp)
        )
    }
}
