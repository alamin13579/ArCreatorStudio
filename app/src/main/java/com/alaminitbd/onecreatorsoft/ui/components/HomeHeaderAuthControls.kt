package com.alaminitbd.onecreatorsoft.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

@Composable
fun HeaderProfileAvatar(
    isAuthenticated: Boolean,
    userName: String,
    userPhotoUrl: String,
    sizeDp: Int = 36
) {
    val colors = MaterialTheme.colorScheme
    if (!isAuthenticated) {
        Surface(
            shape = CircleShape,
            color = colors.surfaceContainerHigh,
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = Modifier.size(sizeDp.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.PersonOutline,
                    contentDescription = "Guest",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size((sizeDp * 0.56f).dp)
                )
            }
        }
    } else if (userPhotoUrl.isNotBlank()) {
        AsyncImage(
            model = userPhotoUrl,
            contentDescription = "Profile Photo",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .border(1.5.dp, colors.primary, CircleShape)
        )
    } else {
        Surface(
            shape = CircleShape,
            color = colors.primaryContainer,
            border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.4f)),
            modifier = Modifier.size(sizeDp.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = userName.trim().firstOrNull()?.uppercase() ?: "C",
                    fontSize = (sizeDp * 0.42f).sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
fun HeaderProfileMenuButton(
    currentLang: AppLanguage,
    isAuthenticated: Boolean,
    onLoginClick: () -> Unit,
    onSignUpClick: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenExportHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSecurity: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Box(modifier = modifier) {
        IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier
                .size(48.dp)
                .testTag(if (isAuthenticated) "header_auth_profile_menu_button" else "header_guest_profile_button")
        ) {
            Icon(
                imageVector = if (isAuthenticated) Icons.Default.Person else Icons.Default.PersonOutline,
                contentDescription = Strings.get(currentLang, "profile"),
                tint = colors.onSurface
            )
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            modifier = Modifier
                .background(colors.surface)
                .testTag(if (isAuthenticated) "auth_profile_dropdown" else "guest_profile_dropdown")
        ) {
            if (!isAuthenticated) {
                DropdownMenuItem(
                    text = {
                        Text(
                            Strings.get(currentLang, "sign_in_tab"),
                            color = colors.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, tint = colors.primary)
                    },
                    onClick = {
                        menuExpanded = false
                        onLoginClick()
                    },
                    modifier = Modifier.testTag("guest_menu_signin")
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            Strings.get(currentLang, "create_an_account"),
                            color = colors.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, tint = colors.primary)
                    },
                    onClick = {
                        menuExpanded = false
                        onSignUpClick()
                    },
                    modifier = Modifier.testTag("guest_menu_signup")
                )
                HorizontalDivider(color = colors.outlineVariant)
                DropdownMenuItem(
                    text = { Text(Strings.get(currentLang, "profile"), color = colors.onSurfaceVariant) },
                    leadingIcon = {
                        Icon(Icons.Default.PersonOutline, contentDescription = null, tint = colors.onSurfaceVariant)
                    },
                    onClick = {
                        menuExpanded = false
                        onOpenProfile()
                    },
                    modifier = Modifier.testTag("guest_menu_profile")
                )
            } else {
                DropdownMenuItem(
                    text = { Text(Strings.get(currentLang, "my_profile"), color = colors.onSurface) },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = colors.primary) },
                    onClick = {
                        menuExpanded = false
                        onOpenProfile()
                    },
                    modifier = Modifier.testTag("menu_my_profile")
                )
                DropdownMenuItem(
                    text = { Text(Strings.get(currentLang, "my_projects"), color = colors.onSurface) },
                    leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null, tint = colors.primary) },
                    onClick = {
                        menuExpanded = false
                        onOpenProjects()
                    },
                    modifier = Modifier.testTag("menu_my_projects")
                )
                DropdownMenuItem(
                    text = { Text(Strings.get(currentLang, "export_history_label"), color = colors.onSurface) },
                    leadingIcon = { Icon(Icons.Default.History, contentDescription = null, tint = colors.primary) },
                    onClick = {
                        menuExpanded = false
                        onOpenExportHistory()
                    },
                    modifier = Modifier.testTag("menu_export_history")
                )
                DropdownMenuItem(
                    text = { Text(Strings.get(currentLang, "settings"), color = colors.onSurface) },
                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null, tint = colors.primary) },
                    onClick = {
                        menuExpanded = false
                        onOpenSettings()
                    },
                    modifier = Modifier.testTag("menu_settings")
                )
                DropdownMenuItem(
                    text = { Text(Strings.get(currentLang, "account_security"), color = colors.onSurface) },
                    leadingIcon = { Icon(Icons.Default.Security, contentDescription = null, tint = colors.primary) },
                    onClick = {
                        menuExpanded = false
                        onOpenSecurity()
                    },
                    modifier = Modifier.testTag("menu_account_security")
                )
                HorizontalDivider(color = colors.outlineVariant)
                DropdownMenuItem(
                    text = {
                        Text(
                            Strings.get(currentLang, "logout"),
                            color = colors.error,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = colors.error)
                    },
                    onClick = {
                        menuExpanded = false
                        onLogout()
                    },
                    modifier = Modifier.testTag("menu_logout")
                )
            }
        }
    }
}

@Composable
fun GuestHeaderAuthButtonsRow(
    currentLang: AppLanguage,
    onLoginClick: () -> Unit,
    onSignUpClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val buttonHeight = if (compact) 36.dp else 40.dp
    val hPad = if (compact) 10.dp else 14.dp
    val fontSize = if (compact) 12.sp else 13.sp

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.surfaceContainer,
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = Modifier
                .height(buttonHeight)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onLoginClick() }
                .testTag("header_login_button")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = hPad)
            ) {
                Text(
                    text = Strings.get(currentLang, "login"),
                    color = colors.onSurface,
                    fontSize = fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = colors.primary,
            modifier = Modifier
                .height(buttonHeight)
                .clip(RoundedCornerShape(10.dp))
                .clickable { onSignUpClick() }
                .testTag("header_signup_button")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = hPad)
            ) {
                Text(
                    text = Strings.get(currentLang, "sign_up"),
                    color = colors.onPrimary,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun GuestWelcomeBannerCard(
    currentLang: AppLanguage,
    onLoginClick: () -> Unit,
    onSignUpClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(18.dp))
            .padding(16.dp)
            .testTag("guest_welcome_banner"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = Strings.get(currentLang, "guest_projects_empty_title"),
            color = colors.onSurface,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = Strings.get(currentLang, "guest_explore_desc"),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onLoginClick,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Text(
                    text = Strings.get(currentLang, "login"),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Button(
                onClick = onSignUpClick,
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
            ) {
                Text(
                    text = Strings.get(currentLang, "create_an_account"),
                    color = colors.onPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
