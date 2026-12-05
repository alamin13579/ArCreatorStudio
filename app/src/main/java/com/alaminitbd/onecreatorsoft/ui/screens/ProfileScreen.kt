package com.alaminitbd.onecreatorsoft.ui.screens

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
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark

@Composable
fun ProfileScreen(
    currentLang: AppLanguage,
    userName: String,
    email: String,
    photoUrl: String,
    onNavigateToDevices: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToPaywall: () -> Unit = {},
    onBack: () -> Unit,
    isAuthenticated: Boolean = userName.isNotBlank() || email.isNotBlank(),
    licensePlan: String = "trial",
    licenseStatus: String = "trial",
    onLoginClick: () -> Unit = {},
    onSignUpClick: () -> Unit = {},
    onNavigateToProjects: () -> Unit = {},
    onNavigateToExportHistory: () -> Unit = {},
    onNavigateToSecurity: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    val layoutDirection = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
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
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("profile_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = Strings.get(currentLang, "back"),
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Strings.get(currentLang, "profile"),
                    fontSize = 20.sp,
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
                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    shape = CircleShape,
                    color = Color(0xFF1E293B),
                    modifier = Modifier
                        .size(96.dp)
                        .border(2.dp, Color(0xFF38BDF8), CircleShape)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PersonOutline,
                            contentDescription = Strings.get(currentLang, "guest_label"),
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }

                Text(
                    text = Strings.get(currentLang, "guest_label"),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.testTag("profile_guest_title")
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0x2238BDF8),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8))
                ) {
                    Text(
                        text = Strings.get(currentLang, "guest_mode_badge"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Text(
                    text = Strings.get(currentLang, "guest_profile_desc"),
                    fontSize = 14.sp,
                    color = Color(0xFFCBD5E1),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onSignUpClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("profile_signup_button")
                    ) {
                        Text(
                            text = Strings.get(currentLang, "sign_up"),
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = onLoginClick,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("profile_login_button")
                    ) {
                        Text(
                            text = Strings.get(currentLang, "login"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF131D31))
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(22.dp))
                ) {
                    ProfileActionRow(
                        icon = Icons.Default.Settings,
                        label = Strings.get(currentLang, "settings"),
                        onClick = onNavigateToSettings
                    )
                }
            } else {
                // Authenticated Profile Avatar (strictly real Firebase profile values)
                if (photoUrl.isNotBlank()) {
                    AsyncImage(
                        model = photoUrl,
                        contentDescription = "Profile Photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(100.dp)
                            .clip(CircleShape)
                            .border(3.dp, Brush.linearGradient(listOf(Color(0xFF00E5FF), Color(0xFFA855F7))), CircleShape)
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF38BDF8),
                        modifier = Modifier.size(100.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = userName.trim().firstOrNull()?.uppercase() ?: "C",
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                Text(
                    text = userName.ifBlank { Strings.get(currentLang, "creator_account") },
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.testTag("profile_user_name")
                )

                if (email.isNotBlank()) {
                    Text(
                        text = email,
                        fontSize = 14.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.testTag("profile_user_email")
                    )
                }

                val isExpired = licenseStatus == "expired"
                val isPremium = licensePlan == "premium" || licenseStatus == "active"
                val statusLabel = when {
                    isExpired -> Strings.get(currentLang, "expired")
                    isPremium -> Strings.get(currentLang, "premium")
                    else -> Strings.get(currentLang, "trial_active")
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isExpired) Color(0x33EF4444) else Color(0x33F59E0B),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isExpired) Color(0xFFEF4444) else Color(0xFFFFB703)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = null,
                            tint = if (isExpired) Color(0xFFFCA5A5) else Color(0xFFFFD166),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isExpired) Color(0xFFFCA5A5) else Color(0xFFFFD166)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Authenticated Account & Studio Actions
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF131D31))
                        .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(22.dp))
                ) {
                    Column {
                        ProfileActionRow(
                            icon = Icons.Default.Folder,
                            label = Strings.get(currentLang, "my_projects"),
                            onClick = onNavigateToProjects
                        )
                        HorizontalDivider(color = Color(0xFF1E293B))
                        ProfileActionRow(
                            icon = Icons.Default.History,
                            label = Strings.get(currentLang, "export_history_label"),
                            onClick = onNavigateToExportHistory
                        )
                        HorizontalDivider(color = Color(0xFF1E293B))
                        ProfileActionRow(
                            icon = Icons.Default.CreditCard,
                            label = Strings.get(currentLang, "manage_subscription"),
                            onClick = onNavigateToPaywall
                        )
                        HorizontalDivider(color = Color(0xFF1E293B))
                        ProfileActionRow(
                            icon = Icons.Default.Devices,
                            label = Strings.get(currentLang, "devices_title"),
                            onClick = onNavigateToDevices
                        )
                        HorizontalDivider(color = Color(0xFF1E293B))
                        ProfileActionRow(
                            icon = Icons.Default.Security,
                            label = Strings.get(currentLang, "account_security"),
                            onClick = onNavigateToSecurity
                        )
                        HorizontalDivider(color = Color(0xFF1E293B))
                        ProfileActionRow(
                            icon = Icons.Default.Settings,
                            label = Strings.get(currentLang, "settings"),
                            onClick = onNavigateToSettings
                        )
                    }
                }

                // Logout Button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, Color(0xFFEF4444), RoundedCornerShape(16.dp))
                        .clickable { onLogout() }
                        .testTag("profile_logout_button"),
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
            }
        }
        }
    }
}

@Composable
private fun ProfileActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Color(0xFF38BDF8))
            Spacer(modifier = Modifier.width(14.dp))
            Text(label, fontSize = 15.sp, color = Color.White, fontWeight = FontWeight.Medium)
        }
        Icon(
            Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            tint = Color(0xFF64748B),
            modifier = Modifier.size(14.dp)
        )
    }
}
