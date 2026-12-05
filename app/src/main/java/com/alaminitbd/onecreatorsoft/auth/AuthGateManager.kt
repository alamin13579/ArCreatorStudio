package com.alaminitbd.onecreatorsoft.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alaminitbd.onecreatorsoft.data.FirebaseRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings

enum class RouteAccess {
    PUBLIC,
    PROTECTED
}

enum class AuthMode(val tabIndex: Int) {
    LOGIN(0),
    SIGN_UP(1)
}

enum class ProtectedOperation {
    CAMERA_RECORD,
    SCREEN_RECORD,
    AUDIO_RECORD,
    PROJECT_CREATE,
    PROJECT_EDIT,
    MEDIA_EXPORT,
    AI_SCRIPT_GEN,
    AI_HOOK_GEN,
    AI_REWRITE,
    AI_THUMBNAIL,
    PRIVATE_PROJECTS,
    EXPORT_HISTORY,
    PERSONAL_PROFILE,
    ACCOUNT_STORAGE,
    SAVED_CONTENT
}

data class PendingAuthAction(
    val targetRoute: String,
    val actionLabel: String = "",
    val operation: ProtectedOperation? = null
)

sealed class AuthGateDecision {
    data object Allowed : AuthGateDecision()
    data class Blocked(
        val pendingAction: PendingAuthAction,
        val isSessionExpired: Boolean = false,
        val requiresEmailVerification: Boolean = false
    ) : AuthGateDecision()
}

class AuthRequiredException(message: String = "Authentication required") : SecurityException(message)

object AuthGateManager {

    private val defaultSessionProvider: () -> Boolean = {
        FirebaseRepository.auth?.currentUser != null
    }

    /**
     * Authoritative session provider backed by Firebase Auth.
     * Injectable in unit tests to simulate guest, authenticated, unverified, or expired sessions.
     */
    @Volatile
    internal var sessionProvider: () -> Boolean = defaultSessionProvider

    @Volatile
    internal var emailVerifiedProvider: (() -> Boolean)? = null

    @Volatile
    internal var uidProvider: () -> String? = {
        FirebaseRepository.auth?.currentUser?.uid
    }

    fun resetDefaultProviders() {
        sessionProvider = defaultSessionProvider
        emailVerifiedProvider = null
        uidProvider = { FirebaseRepository.auth?.currentUser?.uid }
    }

    fun hasSignedInSession(): Boolean {
        return try {
            sessionProvider()
        } catch (_: Throwable) {
            false
        }
    }

    fun isEmailVerified(): Boolean {
        val customVerifier = emailVerifiedProvider
        if (customVerifier != null) {
            return try {
                customVerifier()
            } catch (_: Throwable) {
                false
            }
        }
        if (sessionProvider === defaultSessionProvider) {
            return try {
                FirebaseRepository.auth?.currentUser?.isEmailVerified == true
            } catch (_: Throwable) {
                false
            }
        }
        return hasSignedInSession()
    }

    fun isAuthenticated(): Boolean {
        return hasSignedInSession() && isEmailVerified()
    }

    fun isUnverifiedSignedIn(): Boolean {
        return hasSignedInSession() && !isEmailVerified()
    }

    fun requireAuthenticatedUid(): Result<String> {
        if (isUnverifiedSignedIn()) {
            return Result.failure(EmailNotVerifiedException("Email verification required before continuing."))
        }
        if (!isAuthenticated()) {
            return Result.failure(AuthRequiredException("Sign in required to perform this action."))
        }
        val uid = try {
            uidProvider()
        } catch (_: Throwable) {
            null
        }
        return if (!uid.isNullOrBlank()) {
            Result.success(uid)
        } else {
            Result.failure(AuthRequiredException("Authenticated user session is missing or expired."))
        }
    }

    /**
     * Startup flow: Both guests and signed-in users open directly to the public Home Screen ("home").
     * Saved language preferences remain applied via PreferencesManager without forcing a launch gate.
     */
    fun resolveStartDestination(): String = "home"

    fun normalizeRoutePattern(route: String): String {
        val noQuery = route.substringBefore("?").trim()
        return noQuery.substringBefore("/").ifBlank { "home" }
    }

    /**
     * Public routes preserve Guest Home and basic offline Photo Editing, Video Editing,
     * and Camera/Recording experiences without forcing login.
     * Cloud account, AI generation, subscription/paywall, project workspace sync, and AR remain PROTECTED.
     */
    fun classifyRoute(route: String): RouteAccess {
        return when (normalizeRoutePattern(route)) {
            "home",
            "tools",
            "about",
            "help",
            "login",
            "register",
            "password_recovery",
            "email_verification",
            "settings",
            "profile",
            "feature_discovery",
            "coming_soon",
            "language_picker",
            // Basic offline Camera / Recording / Teleprompter / Audio capture & editing
            "camera_studio",
            "screen_recorder",
            "audio_studio",
            "audio_studio_workspace",
            "microphone_test",
            "lyrics_vocal_studio",
            "script_library",
            "smart_prompter",
            // Basic offline Video Editing
            "video_editor",
            "video_compressor",
            "audio_extractor",
            // Basic offline Photo / Design Editing & Offline Utilities
            "image_tools",
            "image_mockup",
            "thumbnail_studio",
            "graphics_studio",
            "print_studio",
            "script_formatter",
            "qr_code",
            "qr_scanner" -> RouteAccess.PUBLIC
            else -> RouteAccess.PROTECTED
        }
    }

    fun checkNavigation(
        targetRoute: String,
        actionLabel: String = "",
        operation: ProtectedOperation? = null,
        hadPriorSession: Boolean = false
    ): AuthGateDecision {
        if (classifyRoute(targetRoute) == RouteAccess.PUBLIC) {
            return AuthGateDecision.Allowed
        }
        if (isAuthenticated()) {
            return AuthGateDecision.Allowed
        }
        val unverified = isUnverifiedSignedIn()
        return AuthGateDecision.Blocked(
            pendingAction = PendingAuthAction(
                targetRoute = targetRoute,
                actionLabel = actionLabel,
                operation = operation
            ),
            isSessionExpired = if (unverified) false else hadPriorSession,
            requiresEmailVerification = unverified
        )
    }

    fun checkOperation(
        operation: ProtectedOperation,
        targetRoute: String = "home",
        actionLabel: String = "",
        hadPriorSession: Boolean = false
    ): AuthGateDecision {
        if (isAuthenticated()) {
            return AuthGateDecision.Allowed
        }
        val unverified = isUnverifiedSignedIn()
        return AuthGateDecision.Blocked(
            pendingAction = PendingAuthAction(
                targetRoute = targetRoute,
                actionLabel = actionLabel,
                operation = operation
            ),
            isSessionExpired = if (unverified) false else hadPriorSession,
            requiresEmailVerification = unverified
        )
    }

    fun mapToolIdToRoute(toolId: String): String {
        return when (toolId) {
            "camera", "camera_studio" -> "camera_studio"
            "teleprompter", "script_lib" -> "script_library"
            "ar_preview" -> "ar_preview"
            "screen_recorder" -> "screen_recorder"
            "video_edit", "video_editor" -> "video_editor"
            "video_compressor" -> "video_compressor"
            "audio_studio", "audio_studio_preview" -> "audio_studio"
            "lyrics_vocal_studio" -> "lyrics_vocal_studio"
            "audio_extractor" -> "audio_extractor"
            "ai_idea" -> "ai_idea"
            "ai_script_writer" -> "ai_script_writer"
            "seo", "seo_pkg" -> "seo_pkg"
            "script_lib" -> "script_library"
            "qr_code" -> "qr_code"
            "qr_scanner" -> "qr_scanner"
            "image_tools" -> "image_tools"
            "image_mockup" -> "image_mockup"
            "storage_inspector" -> "storage_inspector"
            "hook_generator" -> "hook_generator"
            "script_formatter" -> "script_formatter"
            "thumbnail" -> "thumbnail_studio"
            "graphics_studio" -> "graphics_studio"
            "print_studio" -> "print_studio"
            else -> "coming_soon/$toolId"
        }
    }

    fun mapToolIdToOperation(toolId: String): ProtectedOperation {
        return when (toolId) {
            "camera", "camera_studio", "ar_preview" -> ProtectedOperation.CAMERA_RECORD
            "screen_recorder" -> ProtectedOperation.SCREEN_RECORD
            "audio_studio", "audio_studio_preview" -> ProtectedOperation.AUDIO_RECORD
            "ai_idea", "ai_script_writer", "seo", "seo_pkg" -> ProtectedOperation.AI_SCRIPT_GEN
            "hook_generator" -> ProtectedOperation.AI_HOOK_GEN
            "script_formatter" -> ProtectedOperation.AI_REWRITE
            "thumbnail" -> ProtectedOperation.AI_THUMBNAIL
            "storage_inspector" -> ProtectedOperation.ACCOUNT_STORAGE
            "teleprompter", "script_lib" -> ProtectedOperation.SAVED_CONTENT
            else -> ProtectedOperation.PROJECT_EDIT
        }
    }
}

@Composable
fun AuthRequiredDialog(
    currentLang: AppLanguage,
    actionLabel: String,
    isSessionExpired: Boolean = false,
    onLoginClick: () -> Unit,
    onSignUpClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val dir = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = Color(0xFF131D31),
            icon = {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = Strings.get(currentLang, "login_required"),
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = if (isSessionExpired) {
                        Strings.get(currentLang, "session_expired")
                    } else {
                        Strings.get(currentLang, "login_required")
                    },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = Strings.get(currentLang, "sign_in_to_continue"),
                        color = Color(0xFFCBD5E1),
                        fontSize = 14.sp
                    )
                    if (actionLabel.isNotBlank()) {
                        Text(
                            text = actionLabel,
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }
                }
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onSignUpClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("auth_dialog_signup_button")
                    ) {
                        Text(
                            text = Strings.get(currentLang, "sign_up"),
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = onLoginClick,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("auth_dialog_login_button")
                    ) {
                        Text(
                            text = Strings.get(currentLang, "login"),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("auth_dialog_cancel_button")
                ) {
                    Text(Strings.get(currentLang, "cancel"), color = Color(0xFF94A3B8))
                }
            }
        )
    }
}
