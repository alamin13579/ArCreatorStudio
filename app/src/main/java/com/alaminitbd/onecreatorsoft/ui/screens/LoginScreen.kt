package com.alaminitbd.onecreatorsoft.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.auth.AuthEmailValidator
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.components.AppLogo
import com.alaminitbd.onecreatorsoft.ui.theme.BackgroundDark
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StarburstBadge(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(68.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerRadius = size.width / 2f - 2f
            val innerRadius = outerRadius * 0.78f
            val points = 16
            val step = Math.PI / points
            val path = Path()

            for (i in 0 until (points * 2)) {
                val r = if (i % 2 == 0) outerRadius else innerRadius
                val angle = i * step - Math.PI / 2
                val x = (cx + r * cos(angle)).toFloat()
                val y = (cy + r * sin(angle)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()

            drawPath(
                path = path,
                brush = Brush.linearGradient(
                    listOf(Color(0xFF854D0E), Color(0xFFCA8A04), Color(0xFF713F12))
                )
            )
        }
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFFEF08A),
            lineHeight = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun GoogleGIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(22.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = w * 0.45f

        val blue = Color(0xFF4285F4)

        drawCircle(color = blue, radius = r, center = Offset(cx, cy))
        drawCircle(color = Color.White, radius = r * 0.55f, center = Offset(cx, cy))

        drawLine(
            color = Color.White,
            start = Offset(cx, cy - r * 0.25f),
            end = Offset(cx + r, cy - r * 0.25f),
            strokeWidth = r * 0.5f
        )
        drawLine(
            color = blue,
            start = Offset(cx, cy),
            end = Offset(cx + r * 0.85f, cy),
            strokeWidth = r * 0.38f
        )
    }
}

@Composable
fun EmailVerificationScreen(
    currentLang: AppLanguage,
    email: String,
    isLoading: Boolean,
    statusMessage: String = "",
    errorMessage: String = "",
    resendCooldownSeconds: Int = 0,
    onCheckVerified: () -> Unit,
    onResendEmail: () -> Unit,
    onSwitchAccount: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val dir = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    BackHandler(enabled = onBack != null) {
        onBack?.invoke()
    }

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundDark)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .testTag("email_verification_screen")
        ) {
            if (onBack != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("email_verification_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = Strings.get(currentLang, "return_previous_screen"),
                            tint = Color.White
                        )
                    }
                    Text(
                        text = Strings.get(currentLang, "return_previous_screen"),
                        fontSize = 13.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.clickable { onBack() }
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(top = if (onBack != null) 48.dp else 0.dp)
                    .verticalScroll(rememberScrollState())
                    .widthIn(max = 420.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0x2238BDF8),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5538BDF8)),
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MarkEmailUnread,
                            contentDescription = Strings.get(currentLang, "email_verification_title"),
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = Strings.get(currentLang, "email_verification_title"),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                val safeEmail = email.ifBlank { Strings.get(currentLang, "email_label") }
                Text(
                    text = Strings.get(currentLang, "email_verification_desc").replace("{email}", safeEmail),
                    fontSize = 14.sp,
                    color = Color(0xFFCBD5E1),
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp,
                    modifier = Modifier.testTag("email_verification_email_text")
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (statusMessage.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0x2200E676),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5500E676)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("email_verification_status_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF86EFAC),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = statusMessage,
                                color = Color(0xFF86EFAC),
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                if (errorMessage.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0x33EF4444),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x66EF4444)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("email_verification_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = Strings.get(currentLang, "error"),
                                tint = Color(0xFFFCA5A5),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = errorMessage,
                                color = Color(0xFFFEE2E2),
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                Button(
                    onClick = onCheckVerified,
                    enabled = !isLoading,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("email_verification_check_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Strings.get(currentLang, "check_verification_status"),
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val canResend = !isLoading && resendCooldownSeconds <= 0
                val resendLabel = if (resendCooldownSeconds > 0) {
                    Strings.get(currentLang, "resend_cooldown_format")
                        .replace("{seconds}", Strings.formatNumber(currentLang, resendCooldownSeconds))
                } else {
                    Strings.get(currentLang, "resend_verification_email")
                }

                OutlinedButton(
                    onClick = onResendEmail,
                    enabled = canResend,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("email_verification_resend_button")
                ) {
                    Text(
                        text = resendLabel,
                        color = if (canResend) Color(0xFF38BDF8) else Color(0xFF64748B),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                TextButton(
                    onClick = onSwitchAccount,
                    enabled = !isLoading,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("email_verification_switch_account_button")
                ) {
                    Text(
                        text = Strings.get(currentLang, "switch_account"),
                        color = Color(0xFF94A3B8),
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
fun LoginScreen(
    currentLang: AppLanguage,
    isLoading: Boolean,
    errorMessage: String,
    initialTab: Int = 0,
    pendingActionLabel: String? = null,
    resetStatusMessage: String = "",
    verificationPendingEmail: String? = null,
    verificationStatusMessage: String = "",
    resendCooldownSeconds: Int = 0,
    onGoogleSignInClicked: () -> Unit,
    onEmailSignIn: (String, String) -> Unit,
    onEmailRegister: (String, String, String) -> Unit,
    onPasswordReset: (String) -> Unit = {},
    onCheckVerification: () -> Unit = {},
    onResendVerification: () -> Unit = {},
    onSwitchAccountFromVerification: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    if (!verificationPendingEmail.isNullOrBlank()) {
        EmailVerificationScreen(
            currentLang = currentLang,
            email = verificationPendingEmail,
            isLoading = isLoading,
            statusMessage = verificationStatusMessage,
            errorMessage = errorMessage,
            resendCooldownSeconds = resendCooldownSeconds,
            onCheckVerified = onCheckVerification,
            onResendEmail = onResendVerification,
            onSwitchAccount = onSwitchAccountFromVerification,
            onBack = onBack
        )
        return
    }

    val context = LocalContext.current
    val dir = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var emailText by remember { mutableStateOf("") }
    var passwordText by remember { mutableStateOf("") }
    var nameText by remember { mutableStateOf("") }
    var localValidationErr by remember { mutableStateOf("") }
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var resetEmailInput by remember { mutableStateOf("") }
    var resetDialogError by remember { mutableStateOf("") }

    LaunchedEffect(initialTab) {
        selectedTab = initialTab.coerceIn(0, 1)
    }

    BackHandler(enabled = onBack != null) {
        onBack?.invoke()
    }

    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundDark)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            if (onBack != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("login_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = Strings.get(currentLang, "return_previous_screen"),
                            tint = Color.White
                        )
                    }
                    Text(
                        text = Strings.get(currentLang, "return_previous_screen"),
                        fontSize = 13.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.clickable { onBack() }
                    )
                }
            }

            // Top Right: 7-day free trial starburst badge
            StarburstBadge(
                text = Strings.get(currentLang, "free_trial_badge"),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 4.dp)
            )

            // Center Content
            LazyColumn(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .widthIn(max = 420.dp)
                    .padding(top = 56.dp, bottom = 48.dp)
            ) {
                item {
                    AppLogo(size = 76.dp)

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = Strings.get(currentLang, "tagline"),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        lineHeight = 26.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    if (!pendingActionLabel.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0x2238BDF8),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5538BDF8)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .testTag("login_pending_action_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = Strings.get(currentLang, "sign_in_to_continue"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = pendingActionLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF7DD3FC)
                                    )
                                }
                            }
                        }
                    }

                    if (resetStatusMessage.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0x2200E676),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5500E676)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .testTag("login_reset_status_banner")
                        ) {
                            Text(
                                text = resetStatusMessage,
                                color = Color(0xFF86EFAC),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    val displayedError = if (localValidationErr.isNotBlank()) localValidationErr else errorMessage
                    if (displayedError.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0x33EF4444),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x66EF4444)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp)
                                .testTag("login_error_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = Strings.get(currentLang, "error"),
                                    tint = Color(0xFFFCA5A5)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = displayedError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFFEE2E2)
                                )
                            }
                        }
                    }

                    // Auth Mode Tabs (Sign In / Register)
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color.White,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                color = Color(0xFF38BDF8)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0; localValidationErr = "" },
                            modifier = Modifier.testTag("login_tab_signin"),
                            text = {
                                Text(
                                    Strings.get(currentLang, "sign_in_tab"),
                                    fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedTab == 0) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                                )
                            }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1; localValidationErr = "" },
                            modifier = Modifier.testTag("login_tab_signup"),
                            text = {
                                Text(
                                    Strings.get(currentLang, "sign_up_tab"),
                                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selectedTab == 1) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                                )
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Name field only for Registration
                    if (selectedTab == 1) {
                        OutlinedTextField(
                            value = nameText,
                            onValueChange = { nameText = it; localValidationErr = "" },
                            label = { Text(Strings.get(currentLang, "name_label")) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .testTag("login_name_input")
                        )
                    }

                    // Email field
                    OutlinedTextField(
                        value = emailText,
                        onValueChange = { emailText = it; localValidationErr = "" },
                        label = { Text(Strings.get(currentLang, "email_label")) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("login_email_input")
                    )

                    // Password field
                    OutlinedTextField(
                        value = passwordText,
                        onValueChange = { passwordText = it; localValidationErr = "" },
                        label = { Text(Strings.get(currentLang, "password_label")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (selectedTab == 0) 4.dp else 16.dp)
                            .testTag("login_password_input")
                    )

                    if (selectedTab == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = {
                                    resetEmailInput = emailText.trim()
                                    resetDialogError = ""
                                    showForgotPasswordDialog = true
                                },
                                modifier = Modifier.testTag("forgot_password_button")
                            ) {
                                Text(
                                    text = Strings.get(currentLang, "forgot_password"),
                                    fontSize = 13.sp,
                                    color = Color(0xFF38BDF8)
                                )
                            }
                        }
                    }

                    // Submit Button for Email / Password
                    Button(
                        onClick = {
                            val email = AuthEmailValidator.normalize(emailText)
                            val pass = passwordText.trim()
                            if (email.isBlank() || pass.isBlank() || (selectedTab == 1 && nameText.trim().isBlank())) {
                                localValidationErr = Strings.get(currentLang, "fill_all_fields")
                                return@Button
                            }
                            if (!AuthEmailValidator.isValidEmail(email)) {
                                localValidationErr = Strings.get(currentLang, "invalid_email_format")
                                return@Button
                            }
                            if (pass.length < 6) {
                                localValidationErr = Strings.get(currentLang, "weak_password")
                                return@Button
                            }
                            if (selectedTab == 0) {
                                onEmailSignIn(email, pass)
                            } else {
                                onEmailRegister(email, pass, nameText.trim())
                            }
                        },
                        enabled = !isLoading,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("login_submit_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = if (selectedTab == 0) Strings.get(currentLang, "sign_in_tab") else Strings.get(currentLang, "sign_up_tab"),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Quick Sign Up <-> Login cross-link
                    TextButton(
                        onClick = {
                            selectedTab = if (selectedTab == 0) 1 else 0
                            localValidationErr = ""
                        },
                        modifier = Modifier.testTag("auth_mode_switch_link")
                    ) {
                        Text(
                            text = if (selectedTab == 0) {
                                "${Strings.get(currentLang, "create_an_account")} • ${Strings.get(currentLang, "sign_up")}"
                            } else {
                                "${Strings.get(currentLang, "already_have_account")} • ${Strings.get(currentLang, "login")}"
                            },
                            fontSize = 13.sp,
                            color = Color(0xFF7DD3FC)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // OR Divider
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFF334155))
                        Text(
                            text = Strings.get(currentLang, "or_divider"),
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFF334155))
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // High-contrast Google button
                    Surface(
                        onClick = onGoogleSignInClicked,
                        enabled = !isLoading,
                        shape = RoundedCornerShape(28.dp),
                        color = Color.White,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("google_signin_button")
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Color(0xFF1E293B),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    GoogleGIcon(modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = Strings.get(currentLang, "continue_with_google"),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1F2937)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Links: Terms and Privacy
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Strings.get(currentLang, "terms_of_service"),
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8),
                    modifier = Modifier.clickable {
                        com.alaminitbd.onecreatorsoft.services.ExternalIntentService.openUrl(
                            context = context,
                            url = "https://onecreatorsoft.web.app/terms",
                            fallbackMessage = Strings.get(currentLang, "no_app_for_link")
                        )
                    }
                )
                Text(
                    text = Strings.get(currentLang, "privacy_policy"),
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8),
                    modifier = Modifier.clickable {
                        com.alaminitbd.onecreatorsoft.services.ExternalIntentService.openUrl(
                            context = context,
                            url = "https://onecreatorsoft.web.app/privacy",
                            fallbackMessage = Strings.get(currentLang, "no_app_for_link")
                        )
                    }
                )
            }
        }
    }

    if (showForgotPasswordDialog) {
        CompositionLocalProvider(LocalLayoutDirection provides dir) {
            AlertDialog(
                onDismissRequest = { showForgotPasswordDialog = false },
                containerColor = Color(0xFF131D31),
                title = {
                    Text(
                        text = Strings.get(currentLang, "password_recovery"),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = Strings.get(currentLang, "password_reset_prompt"),
                            color = Color(0xFFCBD5E1),
                            fontSize = 13.sp
                        )
                        OutlinedTextField(
                            value = resetEmailInput,
                            onValueChange = { resetEmailInput = it; resetDialogError = "" },
                            label = { Text(Strings.get(currentLang, "email_label")) },
                            singleLine = true,
                            isError = resetDialogError.isNotBlank(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("password_reset_email_input")
                        )
                        if (resetDialogError.isNotBlank()) {
                            Text(
                                text = resetDialogError,
                                color = Color(0xFFFCA5A5),
                                fontSize = 12.sp,
                                modifier = Modifier.testTag("password_reset_dialog_error")
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val targetEmail = AuthEmailValidator.normalize(resetEmailInput)
                            if (targetEmail.isBlank()) {
                                resetDialogError = Strings.get(currentLang, "fill_all_fields")
                                return@Button
                            }
                            if (!AuthEmailValidator.isValidEmail(targetEmail)) {
                                resetDialogError = Strings.get(currentLang, "invalid_email_format")
                                return@Button
                            }
                            showForgotPasswordDialog = false
                            onPasswordReset(targetEmail)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier.testTag("password_reset_send_button")
                    ) {
                        Text(Strings.get(currentLang, "send_reset_link"), color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showForgotPasswordDialog = false }) {
                        Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                    }
                }
            )
        }
    }
}
