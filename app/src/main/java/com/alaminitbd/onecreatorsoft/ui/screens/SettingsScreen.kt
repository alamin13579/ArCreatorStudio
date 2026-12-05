package com.alaminitbd.onecreatorsoft.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alaminitbd.onecreatorsoft.data.FirebaseRepository
import com.alaminitbd.onecreatorsoft.data.LicenseInfo
import com.alaminitbd.onecreatorsoft.data.PreferencesManager
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.services.ExternalIntentService
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    currentLang: AppLanguage,
    userName: String,
    email: String,
    photoUrl: String,
    currentThemeMode: String,
    currentUiScale: Float,
    currentOrientation: String,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (String) -> Unit,
    onUiScaleChange: (Float) -> Unit,
    onOrientationChange: (String) -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: (String?) -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToPaywall: () -> Unit = {},
    onNavigateToDevices: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onBack: () -> Unit,
    isAuthenticated: Boolean = true,
    onLoginClick: () -> Unit = {},
    onSignUpClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val prefsManager = remember { PreferencesManager(context.applicationContext) }
    val scrollState = rememberScrollState()
    val notificationsEnabled by prefsManager.notificationsEnabledFlow.collectAsState(initial = true)
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showLangPickerSheet by remember { mutableStateOf(false) }
    var licenseInfo by remember { mutableStateOf<LicenseInfo?>(null) }
    var deviceCount by remember { mutableStateOf(1) }

    LaunchedEffect(isAuthenticated) {
        val uid = if (isAuthenticated) FirebaseRepository.auth?.currentUser?.uid else null
        if (uid != null) {
            licenseInfo = FirebaseRepository.getLicense(uid)
            val devList = FirebaseRepository.getUserDevices(uid)
            if (devList.isNotEmpty()) {
                deviceCount = devList.size.coerceAtMost(2)
            }
        } else {
            licenseInfo = null
        }
    }

    val dir = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundDark)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "SETTINGS",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                AppLogo(
                    size = 28.dp,
                    contentDescription = Strings.get(currentLang, "app_name")
                )
            }

            if (!isAuthenticated) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF00B4D8), Color(0xFF7209B7))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0x33FFFFFF),
                                modifier = Modifier.size(52.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.PersonOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = Strings.get(currentLang, "guest_label"),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = Strings.get(currentLang, "sign_in_to_continue"),
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = onSignUpClick,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) {
                                Text(Strings.get(currentLang, "sign_up"), fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            Button(
                                onClick = onLoginClick,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                modifier = Modifier.weight(1f).height(44.dp)
                            ) {
                                Text(Strings.get(currentLang, "login"), fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                            }
                        }
                    }
                }
            } else {
                // Top Profile Card (Gradient)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF00B4D8), Color(0xFF7209B7))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (photoUrl.isNotBlank()) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = "Profile Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, Color.White, CircleShape)
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF38BDF8),
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = userName.trim().firstOrNull()?.uppercase() ?: "C",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userName.ifBlank { Strings.get(currentLang, "creator_account") },
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            if (email.isNotBlank()) {
                                Text(
                                    text = email,
                                    fontSize = 13.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            val isExpired = licenseInfo?.status == "expired"
                            val isPremium = licenseInfo?.plan == "premium"
                            val planLabel = if (isExpired) "Expired" else if (isPremium) "Premium" else "Trial"
                            val expiryText = if (isExpired) {
                                "Trial Expired"
                            } else {
                                licenseInfo?.expiresAt?.let { exp ->
                                    val df = java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.getDefault())
                                    "Expires: ${df.format(java.util.Date(exp))}"
                                } ?: "Expires: --"
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isExpired) Color(0x44EF4444) else if (isPremium) Color(0x44F59E0B) else Color(0x4438BDF8)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        tint = if (isExpired) Color(0xFFEF4444) else if (isPremium) Color(0xFFFFD166) else Color(0xFF38BDF8),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = planLabel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isExpired) Color(0xFFEF4444) else if (isPremium) Color(0xFFFFD166) else Color(0xFF38BDF8)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = expiryText,
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                    }
                }

                // Group 1: Account
                SettingsGroupCard(title = "Account") {
                    val isExpired = licenseInfo?.status == "expired"
                    val isPremium = licenseInfo?.plan == "premium"
                    val planLabel = if (isExpired) "Expired" else if (isPremium) "Premium" else "Trial"

                    SettingsRowItem(
                        icon = Icons.Default.Person,
                        label = Strings.get(currentLang, "profile"),
                        trailingText = "",
                        onClick = onNavigateToProfile
                    )
                    Divider(color = Color(0xFF1E293B))
                    SettingsRowItem(
                        icon = Icons.Default.CreditCard,
                        label = "Plan",
                        trailingText = planLabel,
                        onClick = onNavigateToPaywall
                    )
                    Divider(color = Color(0xFF1E293B))
                    SettingsRowItem(
                        icon = Icons.Default.Devices,
                        label = Strings.get(currentLang, "devices_title"),
                        trailingText = "Devices $deviceCount/2",
                        onClick = onNavigateToDevices
                    )
                }
            }

            // Group 2: Appearance
            SettingsGroupCard(title = "Appearance") {
                // Language row
                SettingsRowItem(
                    icon = Icons.Default.Language,
                    label = "Language",
                    trailingText = currentLang.nativeName,
                    onClick = { showLangPickerSheet = true }
                )
                Divider(color = Color(0xFF1E293B))
                // Theme Mode segmented control
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Palette, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Theme", fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0F172A))
                            .padding(2.dp)
                    ) {
                        listOf("dark", "light", "system").forEach { mode ->
                            val isSel = currentThemeMode == mode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFF38BDF8) else Color.Transparent)
                                    .clickable { onThemeModeChange(mode) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = mode.replaceFirstChar { it.uppercase() },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSel) Color(0xFF0F172A) else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }
                Divider(color = Color(0xFF1E293B))
                // Orientation segmented control
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ScreenRotation, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Orientation", fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0F172A))
                            .padding(2.dp)
                    ) {
                        listOf("auto", "portrait", "landscape").forEach { ori ->
                            val isSel = currentOrientation.equals(ori, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFF38BDF8) else Color.Transparent)
                                    .clickable { onOrientationChange(ori) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = ori.replaceFirstChar { it.uppercase() },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSel) Color(0xFF0F172A) else Color(0xFF94A3B8)
                                )
                            }
                        }
                    }
                }
                Divider(color = Color(0xFF1E293B))
                // UI Size slider
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FormatSize, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("UI Size", fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Slider(
                        value = currentUiScale,
                        onValueChange = { onUiScaleChange(it) },
                        valueRange = 0.9f..1.3f,
                        steps = 3,
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF38BDF8),
                            activeTrackColor = Color(0xFF38BDF8)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Adjust text size", fontSize = 11.sp, color = Color(0xFF64748B))
                        Text("Adjust text size", fontSize = 13.sp, color = Color(0xFF94A3B8))
                        Text("Adjust text size", fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Group 3: Preferences
            SettingsGroupCard(title = "Preferences") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Notifications", fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { enabled ->
                            coroutineScope.launch { prefsManager.setNotificationsEnabled(enabled) }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF0F172A),
                            checkedTrackColor = Color(0xFF38BDF8)
                        )
                    )
                }
                Divider(color = Color(0xFF1E293B))
                SettingsRowItem(
                    icon = Icons.Default.DeleteSweep,
                    label = "Clear Cache",
                    trailingText = "",
                    onClick = {
                        coroutineScope.launch {
                            val freedBytes = withContext(Dispatchers.IO) {
                                clearTemporaryCacheDirectory(context.cacheDir)
                            }
                            val freedKb = (freedBytes / 1024L).coerceAtLeast(0L)
                            val msg = if (freedKb > 0L) {
                                "${Strings.get(currentLang, "cache_cleared_detail")} (${freedKb} KB)"
                            } else {
                                Strings.get(currentLang, "cache_cleared_detail")
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }

            // Group 4: About
            SettingsGroupCard(title = "About") {
                SettingsRowItem(
                    icon = Icons.Default.HelpOutline,
                    label = "Support",
                    trailingText = "contact@alaminitbd.com",
                    onClick = {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:contact@alaminitbd.com")
                            putExtra(Intent.EXTRA_SUBJECT, "AR Creator Studio Support")
                        }
                        ExternalIntentService.launchIntent(
                            context = context,
                            intent = intent,
                            fallbackMessage = "Contact: contact@alaminitbd.com"
                        )
                    }
                )
                Divider(color = Color(0xFF1E293B))
                SettingsRowItem(
                    icon = Icons.Default.Policy,
                    label = "Privacy Policy",
                    onClick = {
                        ExternalIntentService.openUrl(
                            context = context,
                            url = "https://onecreatorsoft.web.app/privacy",
                            fallbackMessage = Strings.get(currentLang, "no_app_for_link")
                        )
                    }
                )
                Divider(color = Color(0xFF1E293B))
                SettingsRowItem(
                    icon = Icons.Default.Description,
                    label = "Terms of Service",
                    onClick = {
                        ExternalIntentService.openUrl(
                            context = context,
                            url = "https://onecreatorsoft.web.app/terms",
                            fallbackMessage = Strings.get(currentLang, "no_app_for_link")
                        )
                    }
                )
                Divider(color = Color(0xFF1E293B))
                SettingsRowItem(
                    icon = Icons.Default.Info,
                    label = "About",
                    onClick = onNavigateToAbout
                )
                Divider(color = Color(0xFF1E293B))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Version 1.0", fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                    Text("Build 2026.1", fontSize = 12.sp, color = Color(0xFF64748B))
                }
            }

            // Copyright notice banner
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppLogo(
                    size = 22.dp,
                    contentDescription = Strings.get(currentLang, "app_name")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "© 2026 AR Creator Studio. Developed by Alamin ITBD",
                    fontSize = 12.sp,
                    color = Color(0xFF64748B),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }

            if (isAuthenticated) {
                // Logout Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, Color(0xFFEF4444), RoundedCornerShape(16.dp))
                        .clickable { onLogout() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = Strings.get(currentLang, "logout"),
                            tint = Color(0xFFEF4444)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = Strings.get(currentLang, "logout"),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF4444)
                        )
                    }
                }

                // Delete Account Button (Red text)
                TextButton(
                    onClick = { showDeleteConfirmDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = Strings.get(currentLang, "delete_account"),
                        color = Color(0xFFEF4444),
                        fontSize = 14.sp
                    )
                }
            }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Language Selector Dialog
    if (showLangPickerSheet) {
        AlertDialog(
            onDismissRequest = { showLangPickerSheet = false },
            title = { Text("Select Language", color = Color.White) },
            containerColor = Color(0xFF161F33),
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.values().forEach { lang ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (currentLang == lang) Color(0xFF38BDF8) else Color(0xFF0F172A))
                                .clickable {
                                    onLanguageChange(lang)
                                    showLangPickerSheet = false
                                }
                                .padding(14.dp)
                        ) {
                            Text(
                                text = lang.nativeName,
                                fontWeight = FontWeight.Bold,
                                color = if (currentLang == lang) Color(0xFF0F172A) else Color.White
                            )
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    if (showDeleteConfirmDialog) {
        val currentUser = FirebaseRepository.auth?.currentUser
        val isEmailPasswordUser = currentUser?.providerData?.any { it.providerId == com.google.firebase.auth.EmailAuthProvider.PROVIDER_ID } == true
        var passwordInput by remember { mutableStateOf("") }
        var passwordError by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = Color(0xFF161F33),
            icon = {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = "Warning",
                    tint = Color(0xFFEF4444)
                )
            },
            title = { Text(Strings.get(currentLang, "delete_account"), color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Are you sure you want to delete your account? All your Firestore data, device registrations, and licenses will be permanently deleted.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 14.sp
                    )
                    if (isEmailPasswordUser) {
                        Text(
                            text = Strings.get(currentLang, "delete_account_confirm"),
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp
                        )
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = {
                                passwordInput = it
                                passwordError = false
                            },
                            label = { Text(Strings.get(currentLang, "enter_password")) },
                            singleLine = true,
                            isError = passwordError,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFFEF4444),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isEmailPasswordUser && passwordInput.isBlank()) {
                            passwordError = true
                            return@Button
                        }
                        showDeleteConfirmDialog = false
                        onDeleteAccount(if (isEmailPasswordUser) passwordInput else null)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(Strings.get(currentLang, "delete"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@Composable
fun SettingsGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF94A3B8),
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF131D31))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(20.dp))
        ) {
            Column(content = content)
        }
    }
}

@Composable
fun SettingsRowItem(
    icon: ImageVector,
    label: String,
    trailingText: String = "",
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 14.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                fontSize = 15.sp,
                color = Color.White,
                fontWeight = FontWeight.Medium
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (trailingText.isNotBlank()) {
                Text(
                    text = trailingText,
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                tint = Color(0xFF64748B),
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

internal fun clearTemporaryCacheDirectory(cacheDir: java.io.File?): Long {
    if (cacheDir == null || !cacheDir.exists()) return 0L
    var freed = 0L
    cacheDir.listFiles()?.forEach { child ->
        freed += deleteRecursivelyCountingBytes(child)
    }
    return freed
}

private fun deleteRecursivelyCountingBytes(file: java.io.File): Long {
    if (file.isDirectory) {
        var total = 0L
        file.listFiles()?.forEach { total += deleteRecursivelyCountingBytes(it) }
        file.delete()
        return total
    }
    val size = file.length()
    return if (file.delete()) size else 0L
}

