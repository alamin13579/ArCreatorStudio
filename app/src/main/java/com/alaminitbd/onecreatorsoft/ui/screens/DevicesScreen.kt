package com.alaminitbd.onecreatorsoft.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alaminitbd.onecreatorsoft.data.DeviceRecord
import com.alaminitbd.onecreatorsoft.data.FirebaseRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    currentLang: AppLanguage,
    uid: String,
    onBack: () -> Unit
) {
    var devices by remember { mutableStateOf<List<DeviceRecord>>(emptyList()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(uid) {
        devices = FirebaseRepository.getUserDevices(uid)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(Strings.get(currentLang, "devices_title")) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = Strings.get(currentLang, "devices_limit_msg"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )

            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(devices) { device ->
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                Icon(Icons.Default.PhoneAndroid, contentDescription = "Device", tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text(device.model, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("OS: ${device.osVersion}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    FirebaseRepository.removeDevice(device.deviceId, uid)
                                    devices = FirebaseRepository.getUserDevices(uid)
                                }
                            }) {
                                Text("Remove", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}
