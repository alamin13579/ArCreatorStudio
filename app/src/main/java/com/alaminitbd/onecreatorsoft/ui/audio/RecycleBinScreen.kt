package com.alaminitbd.onecreatorsoft.ui.audio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.audio.mastering.MasteringViewModel
import com.alaminitbd.onecreatorsoft.audio.mastering.RecycleBinRepository
import com.alaminitbd.onecreatorsoft.data.AppDatabase
import com.alaminitbd.onecreatorsoft.data.RecycleBinEntity
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

private val BinBg = Color(0xFF090D16)
private val BinCard = Color(0xFF0F172A)
private val BinBorder = Color(0xFF1E293B)
private val BinCyan = Color(0xFF00E5FF)
private val BinGreen = Color(0xFF00E676)
private val BinAmber = Color(0xFFFFB300)
private val BinRed = Color(0xFFFF5252)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecycleBinScreen(
    currentLang: AppLanguage,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val database = remember { AppDatabase.getDatabase(context) }
    val viewModel = remember { MasteringViewModel(context, "", database) }
    DisposableEffect(viewModel) {
        onDispose { viewModel.stopAudioPlayback() }
    }
    val uiState by viewModel.uiState.collectAsState()
    var pendingPermDelete by remember { mutableStateOf<RecycleBinEntity?>(null) }

    Scaffold(
        containerColor = BinBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF131D31)),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("btn_recycle_bin_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = Strings.get(currentLang, "back"), tint = Color.White)
                    }
                },
                title = {
                    Column {
                        Text(Strings.get(currentLang, "recycle_bin_title"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(Strings.get(currentLang, "recycle_bin_subtitle"), color = BinAmber, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = { viewModel.runManualExpiredCleanup() },
                border = BorderStroke(1.dp, BinAmber.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().testTag("btn_manual_recycle_cleanup")
            ) {
                Icon(Icons.Default.CleaningServices, contentDescription = null, tint = BinAmber, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(Strings.get(currentLang, "recycle_bin_cleanup_now"), color = BinAmber, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            }

            uiState.statusMessage?.let { msg ->
                Surface(
                    color = BinGreen.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, BinGreen.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(msg, color = BinGreen, fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                }
            }

            uiState.errorMessage?.let { err ->
                Surface(
                    color = BinRed.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, BinRed.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(err, color = BinRed, fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                }
            }

            if (uiState.recycleBinItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = BinAmber.copy(alpha = 0.7f), modifier = Modifier.size(48.dp))
                        Text(Strings.get(currentLang, "recycle_bin_empty"), color = Color(0xFF94A3B8), fontSize = 14.sp)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.recycleBinItems, key = { it.id }) { item ->
                        RecycleBinItemCard(
                            currentLang = currentLang,
                            item = item,
                            onRestore = { viewModel.restoreFromRecycleBin(item) },
                            onDeletePermanently = { pendingPermDelete = item }
                        )
                    }
                }
            }
        }
    }

    pendingPermDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingPermDelete = null },
            containerColor = BinCard,
            title = {
                Text(
                    text = Strings.get(currentLang, "recycle_bin_confirm_delete_title"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(target.displayName, color = BinCyan, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(
                        text = Strings.get(currentLang, "recycle_bin_confirm_delete_msg"),
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.permanentlyDeleteRecycleItem(target)
                        pendingPermDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BinRed),
                    modifier = Modifier.testTag("btn_confirm_perm_delete")
                ) {
                    Text(Strings.get(currentLang, "recycle_bin_delete_perm"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPermDelete = null }) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@Composable
private fun RecycleBinItemCard(
    currentLang: AppLanguage,
    item: RecycleBinEntity,
    onRestore: () -> Unit,
    onDeletePermanently: () -> Unit
) {
    val daysLeft = remember(item.expiresAt) { RecycleBinRepository.remainingDays(item.expiresAt) }
    Surface(
        color = BinCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (item.isProtectedOriginal) BinGreen.copy(alpha = 0.5f) else BinBorder),
        modifier = Modifier.fillMaxWidth().testTag("recycle_item_${item.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("${item.projectName} • ${item.versionType}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                }
                Surface(
                    color = BinAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, BinAmber.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "$daysLeft ${Strings.get(currentLang, "recycle_bin_days_left")}",
                        color = BinAmber,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (item.isProtectedOriginal) {
                Surface(
                    color = BinGreen.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, BinGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(Strings.get(currentLang, "recycle_bin_protected_badge"), color = BinGreen, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text(Strings.get(currentLang, "recycle_bin_protected_note"), color = Color(0xFFCBD5E1), fontSize = 10.sp)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRestore,
                    colors = ButtonDefaults.buttonColors(containerColor = BinGreen),
                    modifier = Modifier.weight(1f).testTag("btn_restore_${item.id}")
                ) {
                    Icon(Icons.Default.RestoreFromTrash, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "recycle_bin_restore"), color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onDeletePermanently,
                    border = BorderStroke(1.dp, BinRed),
                    modifier = Modifier.weight(1f).testTag("btn_perm_delete_${item.id}")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = BinRed, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(Strings.get(currentLang, "recycle_bin_delete_perm"), color = BinRed, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}
