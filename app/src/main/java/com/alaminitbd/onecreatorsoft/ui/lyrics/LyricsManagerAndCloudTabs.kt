package com.alaminitbd.onecreatorsoft.ui.lyrics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentAggregate
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentEntity
import com.alaminitbd.onecreatorsoft.data.LyricsDocumentStatus
import com.alaminitbd.onecreatorsoft.data.LyricsSyncStatus
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

@Composable
fun MyLyricsManagerTab(
    currentLang: AppLanguage,
    uiState: LyricsStudioUiState,
    filteredDocuments: List<LyricsDocumentEntity>,
    recentDocuments: List<LyricsDocumentEntity>,
    onSearchChange: (String) -> Unit,
    onLanguageFilterChange: (String?) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onSortChange: (LyricsSortOption) -> Unit,
    onSelectDocument: (String) -> Unit,
    onToggleFavorite: (String, Boolean) -> Unit,
    onDuplicateSelected: () -> Unit,
    onSoftDeleteDocument: (String) -> Unit,
    onOpenNewDialog: (Boolean) -> Unit,
    onTriggerImportTxt: () -> Unit,
    onTriggerImportJson: () -> Unit,
    onOpenTrash: () -> Unit,
    onUpdateMetadata: (
        title: String?,
        artist: String?,
        lang: String?,
        category: String?,
        description: String?,
        status: LyricsDocumentStatus?
    ) -> Unit
) {
    val activeDoc = uiState.activeAggregate?.document

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick action bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onOpenNewDialog(false) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("lyrics_new_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "lyrics_new_document"))
                }
                OutlinedButton(
                    onClick = onTriggerImportTxt,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("lyrics_import_txt_btn")
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "lyrics_import_txt"))
                }
                OutlinedButton(
                    onClick = onTriggerImportJson,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("lyrics_import_json_btn")
                ) {
                    Icon(Icons.Default.RestorePage, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "lyrics_import_json"))
                }
                OutlinedButton(
                    onClick = onOpenTrash,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("lyrics_trash_open_btn")
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "lyrics_trash_btn"))
                }
            }
        }

        // Search box
        item {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth().testTag("lyrics_search_input"),
                placeholder = { Text(Strings.get(currentLang, "lyrics_search_hint")) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = Strings.get(currentLang, "close"))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
        }

        // Filters & Sort row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = uiState.favoritesOnly,
                    onClick = onToggleFavoritesOnly,
                    label = { Text(Strings.get(currentLang, "lyrics_favorites_only")) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (uiState.favoritesOnly) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
                listOf(null to Strings.get(currentLang, "lyrics_filter_all_langs"), "bn" to "বাংলা", "en" to "EN", "hi" to "हिन्दी", "ar" to "العربية", "ur" to "اردو").forEach { (code, label) ->
                    FilterChip(
                        selected = uiState.languageFilter == code,
                        onClick = { onLanguageFilterChange(code) },
                        label = { Text(label) }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    LyricsSortOption.UPDATED_DESC to Strings.get(currentLang, "lyrics_sort_updated"),
                    LyricsSortOption.CREATED_DESC to Strings.get(currentLang, "lyrics_sort_created"),
                    LyricsSortOption.TITLE_ASC to Strings.get(currentLang, "lyrics_sort_title")
                ).forEach { (opt, label) ->
                    FilterChip(
                        selected = uiState.sortOption == opt,
                        onClick = { onSortChange(opt) },
                        label = { Text(label) }
                    )
                }
            }
        }

        // Recently Opened Carousel
        if (recentDocuments.isNotEmpty()) {
            item {
                Text(
                    text = Strings.get(currentLang, "lyrics_recent_label"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recentDocuments, key = { "recent_${it.id}" }) { doc ->
                        AssistChip(
                            onClick = { onSelectDocument(doc.id) },
                            label = {
                                Text(
                                    text = doc.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (doc.isNasheed) Icons.Default.AutoAwesome else Icons.Default.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }
        }

        // Active Document Metadata Editor Card
        if (activeDoc != null) {
            item {
                ActiveDocumentMetadataCard(
                    currentLang = currentLang,
                    document = activeDoc,
                    customCategories = uiState.customCategories,
                    onUpdateMetadata = onUpdateMetadata,
                    onDuplicate = onDuplicateSelected,
                    onDelete = { onSoftDeleteDocument(activeDoc.id) }
                )
            }
        }

        // Filtered Documents List
        if (filteredDocuments.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = Strings.get(currentLang, "lyrics_empty_list"),
                        modifier = Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filteredDocuments, key = { it.id }) { doc ->
                val isSelected = doc.id == uiState.selectedDocumentId
                val isRtl = LyricsExportEngine.isRtlLanguage(doc.language)
                CompositionLocalProvider(
                    LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectDocument(doc.id) }
                            .testTag("lyrics_doc_card_${doc.id}"),
                        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = doc.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(doc.language.uppercase(), fontSize = 10.sp) },
                                        modifier = Modifier.height(24.dp)
                                    )
                                }
                                if (doc.artistAuthor.isNotBlank()) {
                                    Text(
                                        text = doc.artistAuthor,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${doc.category} • ${doc.songKey} • ${syncStatusLabel(currentLang, doc.cloudSyncStatus)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(
                                onClick = { onToggleFavorite(doc.id, doc.isFavorite) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (doc.isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = Strings.get(currentLang, "lyrics_favorites_only"),
                                    tint = if (doc.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onSoftDeleteDocument(doc.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = Strings.get(currentLang, "delete"),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveDocumentMetadataCard(
    currentLang: AppLanguage,
    document: LyricsDocumentEntity,
    customCategories: List<String>,
    onUpdateMetadata: (String?, String?, String?, String?, String?, LyricsDocumentStatus?) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val statusEnum = LyricsDocumentStatus.fromCode(document.status)
    val categories = remember(customCategories) {
        (listOf("Song", "Poetry", "Spoken Word") + NasheedCategories.DEFAULTS + customCategories).distinct()
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SegmentedButtonRowStatus(
                    currentLang = currentLang,
                    status = statusEnum,
                    onStatusChange = { onUpdateMetadata(null, null, null, null, null, it) }
                )
                Row {
                    IconButton(onClick = onDuplicate, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = Strings.get(currentLang, "lyrics_duplicate_action"))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = Strings.get(currentLang, "delete"))
                    }
                }
            }

            OutlinedTextField(
                value = document.title,
                onValueChange = { onUpdateMetadata(it, null, null, null, null, null) },
                label = { Text(Strings.get(currentLang, "lyrics_field_title")) },
                modifier = Modifier.fillMaxWidth().testTag("lyrics_title_field"),
                singleLine = true
            )
            OutlinedTextField(
                value = document.artistAuthor,
                onValueChange = { onUpdateMetadata(null, it, null, null, null, null) },
                label = { Text(Strings.get(currentLang, "lyrics_field_artist")) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Text(Strings.get(currentLang, "lyrics_field_language"), style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("bn" to "বাংলা", "en" to "English", "hi" to "हिन्दी", "ar" to "العربية", "ur" to "اردو").forEach { (code, name) ->
                    FilterChip(
                        selected = document.language.equals(code, ignoreCase = true),
                        onClick = { onUpdateMetadata(null, null, code, null, null, null) },
                        label = { Text(name) }
                    )
                }
            }

            Text(Strings.get(currentLang, "lyrics_field_category"), style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = document.category == cat,
                        onClick = { onUpdateMetadata(null, null, null, cat, null, null) },
                        label = { Text(cat) }
                    )
                }
            }

            OutlinedTextField(
                value = document.description,
                onValueChange = { onUpdateMetadata(null, null, null, null, it, null) },
                label = { Text(Strings.get(currentLang, "lyrics_field_description")) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )
        }
    }
}

@Composable
private fun SegmentedButtonRowStatus(
    currentLang: AppLanguage,
    status: LyricsDocumentStatus,
    onStatusChange: (LyricsDocumentStatus) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = status == LyricsDocumentStatus.DRAFT,
            onClick = { onStatusChange(LyricsDocumentStatus.DRAFT) },
            label = { Text(Strings.get(currentLang, "lyrics_status_draft")) }
        )
        FilterChip(
            selected = status == LyricsDocumentStatus.PUBLISHED,
            onClick = { onStatusChange(LyricsDocumentStatus.PUBLISHED) },
            label = { Text(Strings.get(currentLang, "lyrics_status_published")) }
        )
    }
}

@Composable
fun CloudLyricsLibraryTab(
    currentLang: AppLanguage,
    uiState: LyricsStudioUiState,
    documents: List<LyricsDocumentEntity>,
    isSignedIn: Boolean,
    onSyncCurrent: () -> Unit,
    onPullCloud: () -> Unit,
    onRetryAll: () -> Unit,
    onViewRulesProposal: () -> Unit,
    onSelectDocument: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = Strings.get(currentLang, "lyrics_cloud_title"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!isSignedIn) {
                        Text(
                            text = Strings.get(currentLang, "lyrics_cloud_signed_out"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (!uiState.cloudStatusMessage.isNullOrBlank()) {
                        Text(
                            text = uiState.cloudStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSyncCurrent,
                            enabled = isSignedIn && !uiState.isCloudBusy && uiState.activeAggregate != null,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("lyrics_cloud_sync_btn")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.get(currentLang, "lyrics_cloud_sync_now"))
                        }
                        OutlinedButton(
                            onClick = onPullCloud,
                            enabled = isSignedIn && !uiState.isCloudBusy,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.get(currentLang, "lyrics_cloud_pull_all"))
                        }
                        OutlinedButton(
                            onClick = onRetryAll,
                            enabled = isSignedIn && !uiState.isCloudBusy,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(Strings.get(currentLang, "lyrics_cloud_retry_all"))
                        }
                    }
                    OutlinedButton(
                        onClick = onViewRulesProposal,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(Strings.get(currentLang, "lyrics_cloud_view_rules"))
                    }
                }
            }
        }

        items(documents, key = { "cloud_${it.id}" }) { doc ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectDocument(doc.id) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(doc.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${syncStatusLabel(currentLang, doc.cloudSyncStatus)} • v${doc.cloudVersion}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!doc.syncErrorMessage.isNullOrBlank()) {
                            Text(
                                text = doc.syncErrorMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 2
                            )
                        }
                    }
                    Icon(
                        imageVector = when (LyricsSyncStatus.fromCode(doc.cloudSyncStatus)) {
                            LyricsSyncStatus.SYNCED -> Icons.Default.CloudDone
                            LyricsSyncStatus.PENDING_SYNC -> Icons.Default.CloudQueue
                            LyricsSyncStatus.SYNC_ERROR, LyricsSyncStatus.CONFLICT -> Icons.Default.ErrorOutline
                            LyricsSyncStatus.LOCAL_ONLY -> Icons.Default.CloudOff
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

fun syncStatusLabel(currentLang: AppLanguage, code: String): String {
    return when (LyricsSyncStatus.fromCode(code)) {
        LyricsSyncStatus.LOCAL_ONLY -> Strings.get(currentLang, "lyrics_cloud_status_local")
        LyricsSyncStatus.PENDING_SYNC -> Strings.get(currentLang, "lyrics_cloud_status_pending")
        LyricsSyncStatus.SYNCED -> Strings.get(currentLang, "lyrics_cloud_status_synced")
        LyricsSyncStatus.SYNC_ERROR -> Strings.get(currentLang, "lyrics_cloud_status_error")
        LyricsSyncStatus.CONFLICT -> Strings.get(currentLang, "lyrics_cloud_status_conflict")
    }
}
