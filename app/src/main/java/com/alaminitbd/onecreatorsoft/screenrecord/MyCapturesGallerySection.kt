package com.alaminitbd.onecreatorsoft.screenrecord

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.alaminitbd.onecreatorsoft.audio.mastering.DeleteActionOutcome
import com.alaminitbd.onecreatorsoft.audio.mastering.RecycleBinRepository
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.MediaAssetEntity
import com.alaminitbd.onecreatorsoft.data.ProjectEntity
import com.alaminitbd.onecreatorsoft.data.ProjectRepository
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyCapturesGallerySection(
    currentLang: AppLanguage,
    projectRepository: ProjectRepository,
    projects: List<ProjectEntity>,
    scope: CoroutineScope,
    onEditInVideoEditor: (String) -> Unit,
    onCompressVideo: (projectId: String, assetId: String) -> Unit,
    onExtractAudio: (projectId: String, assetId: String) -> Unit
) {
    val context = LocalContext.current
    val database = remember { AppDatabase.getDatabase(context) }
    val recycleBinRepo = remember(database) { RecycleBinRepository(context.applicationContext, database) }

    val videosFlow = remember(projectRepository) { projectRepository.getAllActiveVideoAssets() }
    val videoAssets by videosFlow.collectAsState(initial = emptyList())
    val projectNamesById = remember(projects) { projects.associate { it.id to it.name } }

    var previewAsset by remember { mutableStateOf<MediaAssetEntity?>(null) }
    var deleteCandidate by remember { mutableStateOf<MediaAssetEntity?>(null) }
    var exportingAssetId by remember { mutableStateOf<String?>(null) }

    if (videoAssets.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("my_captures_empty_state")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.VideoLibrary,
                            contentDescription = Strings.get(currentLang, "screen_rec_my_captures"),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Text(
                    text = Strings.get(currentLang, "screen_rec_my_captures"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = Strings.get(currentLang, "screen_rec_no_captures"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        videoAssets.forEach { asset ->
            val fileAccessible = remember(asset.localUri) {
                ProjectStorageManager.isMediaAccessible(context, asset.localUri)
            }
            val localFile = remember(asset.localUri) {
                resolveLocalFileFromUri(asset.localUri)
            }
            val projectName = projectNamesById[asset.projectId] ?: Strings.get(currentLang, "default_project_name")
            val isExportingThis = exportingAssetId == asset.id

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("capture_card_${asset.id}")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 88.dp, height = 64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!asset.thumbnailUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = Uri.parse(asset.thumbnailUri),
                                    contentDescription = asset.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Movie,
                                    contentDescription = asset.displayName,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            if (asset.duration > 0L) {
                                Surface(
                                    color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                ) {
                                    Text(
                                        text = formatDurationMs(asset.duration),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = asset.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sizeMb = "%.1f MB".format((asset.fileSize.coerceAtLeast(0L)) / (1024f * 1024f))
                            val resText = if (asset.width > 0 && asset.height > 0) "${asset.width}x${asset.height} • " else ""
                            Text(
                                text = "$resText${formatDurationMs(asset.duration)} • $sizeMb",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "$projectName • ${formatShortDate(asset.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = { deleteCandidate = asset },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("capture_delete_${asset.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = Strings.get(currentLang, "delete"),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (!fileAccessible) {
                        Text(
                            text = Strings.get(currentLang, "screen_rec_file_missing"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalButton(
                                onClick = { previewAsset = asset },
                                modifier = Modifier.testTag("capture_preview_${asset.id}")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Strings.get(currentLang, "screen_rec_preview_video"), fontSize = 12.sp)
                            }

                            Button(
                                onClick = { onEditInVideoEditor(asset.projectId) },
                                modifier = Modifier.testTag("capture_edit_${asset.id}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Strings.get(currentLang, "screen_rec_edit_video"), fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = { onCompressVideo(asset.projectId, asset.id) },
                                modifier = Modifier.testTag("capture_compress_${asset.id}")
                            ) {
                                Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Strings.get(currentLang, "screen_rec_compress_video"), fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = { onExtractAudio(asset.projectId, asset.id) },
                                modifier = Modifier.testTag("capture_extract_audio_${asset.id}")
                            ) {
                                Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(Strings.get(currentLang, "screen_rec_extract_audio"), fontSize = 12.sp)
                            }

                            if (localFile != null && localFile.exists()) {
                                OutlinedButton(
                                    enabled = !isExportingThis,
                                    onClick = {
                                        exportingAssetId = asset.id
                                        scope.launch {
                                            val result = ScreenRecorderMediaStoreExporter.exportVideoToGallery(
                                                context = context,
                                                sourceFile = localFile,
                                                displayName = asset.displayName,
                                                durationMs = asset.duration
                                            )
                                            exportingAssetId = null
                                            val msg = when (result) {
                                                is GalleryExportResult.Success -> Strings.get(currentLang, "screen_rec_export_success")
                                                is GalleryExportResult.Failure -> "${Strings.get(currentLang, "screen_rec_export_failed")}: ${result.reason}"
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        }
                                    },
                                    modifier = Modifier.testTag("capture_save_gallery_${asset.id}")
                                ) {
                                    if (isExportingThis) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text(Strings.get(currentLang, "screen_rec_save_to_gallery"), fontSize = 12.sp)
                                }

                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            val shareUri = FileProvider.getUriForFile(
                                                context,
                                                "${context.packageName}.fileprovider",
                                                localFile
                                            )
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "video/mp4"
                                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, asset.displayName))
                                        }.onFailure {
                                            Toast.makeText(context, Strings.get(currentLang, "no_app_for_link"), Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.testTag("capture_share_${asset.id}")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(Strings.get(currentLang, "share"), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    previewAsset?.let { asset ->
        Dialog(onDismissRequest = { previewAsset = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = asset.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(Uri.parse(asset.localUri))
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = false
                                        start()
                                    }
                                    setOnErrorListener { _, _, _ -> true }
                                }
                            },
                            onRelease = { view ->
                                runCatching { view.stopPlayback() }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { previewAsset = null }) {
                            Text(Strings.get(currentLang, "close"))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            val pId = asset.projectId
                            previewAsset = null
                            onEditInVideoEditor(pId)
                        }) {
                            Text(Strings.get(currentLang, "screen_rec_edit_video"))
                        }
                    }
                }
            }
        }
    }

    deleteCandidate?.let { asset ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(Strings.get(currentLang, "screen_rec_delete_confirm_title")) },
            text = { Text(Strings.get(currentLang, "screen_rec_delete_confirm_body")) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        deleteCandidate = null
                        scope.launch {
                            when (recycleBinRepo.softDeleteMediaAsset(asset)) {
                                is DeleteActionOutcome.MovedToRecycleBin -> {
                                    Toast.makeText(
                                        context,
                                        Strings.get(currentLang, "screen_rec_moved_to_recycle_bin"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                                is DeleteActionOutcome.BlockedProtectedOriginal -> {
                                    Toast.makeText(
                                        context,
                                        Strings.get(currentLang, "screen_rec_delete_blocked_protected"),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                                else -> {
                                    Toast.makeText(
                                        context,
                                        Strings.get(currentLang, "screen_rec_export_failed"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    }
                ) {
                    Text(Strings.get(currentLang, "delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text(Strings.get(currentLang, "cancel"))
                }
            }
        )
    }
}

private fun resolveLocalFileFromUri(uriString: String): File? {
    return runCatching {
        val parsed = Uri.parse(uriString)
        when (parsed.scheme) {
            "file", null -> File(parsed.path ?: return null)
            else -> null
        }
    }.getOrNull()
}

private fun formatDurationMs(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    return "%02d:%02d".format(totalSec / 60L, totalSec % 60L)
}

private fun formatShortDate(millis: Long): String {
    if (millis <= 0L) return ""
    return runCatching {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))
    }.getOrDefault("")
}
