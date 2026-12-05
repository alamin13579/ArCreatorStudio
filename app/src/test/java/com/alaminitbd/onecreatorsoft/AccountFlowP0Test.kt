package com.alaminitbd.onecreatorsoft

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.alaminitbd.onecreatorsoft.auth.AuthEmailValidator
import com.alaminitbd.onecreatorsoft.auth.AuthErrorClassifier
import com.alaminitbd.onecreatorsoft.auth.AuthFlowErrorKind
import com.alaminitbd.onecreatorsoft.auth.AuthGateDecision
import com.alaminitbd.onecreatorsoft.auth.AuthGateManager
import com.alaminitbd.onecreatorsoft.auth.EmailNotVerifiedException
import com.alaminitbd.onecreatorsoft.auth.EmailVerificationCooldownTracker
import com.alaminitbd.onecreatorsoft.auth.InvalidEmailFormatException
import com.alaminitbd.onecreatorsoft.auth.PasswordResetResult
import com.alaminitbd.onecreatorsoft.auth.ProtectedOperation
import com.alaminitbd.onecreatorsoft.auth.RouteAccess
import com.alaminitbd.onecreatorsoft.data.FirebaseRepository
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.ui.lyrics.FirestoreLyricsRemoteGateway
import com.alaminitbd.onecreatorsoft.ui.screens.EmailVerificationScreen
import com.alaminitbd.onecreatorsoft.ui.screens.LoginScreen
import com.alaminitbd.onecreatorsoft.ui.screens.PaywallScreen
import com.alaminitbd.onecreatorsoft.ui.theme.OneCreatorSoftTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountFlowP0Test {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val newAccountFlowKeys = listOf(
        "email_verification_title",
        "email_verification_desc",
        "email_verification_required",
        "email_verification_sent",
        "resend_verification_email",
        "resend_cooldown_format",
        "check_verification_status",
        "still_not_verified",
        "email_verified_success",
        "verification_send_failed",
        "invalid_email_format",
        "password_reset_neutral_sent",
        "password_reset_failed",
        "network_error_retry",
        "rate_limit_error",
        "email_already_in_use",
        "switch_account",
        "unverified_account_badge",
        "verify_email_to_unlock",
        "paywall_billing_unavailable",
        "paywall_restore_unavailable"
    )

    @After
    fun tearDown() {
        AuthGateManager.resetDefaultProviders()
    }

    @Test
    fun emailValidatorAcceptsStandardEmailsAndRejectsMalformedInputs() {
        assertTrue(AuthEmailValidator.isValidEmail("creator@example.com"))
        assertTrue(AuthEmailValidator.isValidEmail("  user.name+tag@studio-app.co.uk  "))
        assertFalse(AuthEmailValidator.isValidEmail(""))
        assertFalse(AuthEmailValidator.isValidEmail("   "))
        assertFalse(AuthEmailValidator.isValidEmail("missing-at-sign.com"))
        assertFalse(AuthEmailValidator.isValidEmail("user@"))
        assertFalse(AuthEmailValidator.isValidEmail("@domain.com"))
        assertFalse(AuthEmailValidator.isValidEmail("user@domain"))
        assertFalse(AuthEmailValidator.isValidEmail("user@domain.c"))
        assertFalse(AuthEmailValidator.isValidEmail("user name@example.com"))
        assertEquals("trimmed@example.com", AuthEmailValidator.normalize("  trimmed@example.com "))
    }

    @Test
    fun cooldownTrackerEnforces60SecondWindowAndResetsCleanly() {
        var nowMs = 1_000_000L
        val tracker = EmailVerificationCooldownTracker(
            cooldownMillis = 60_000L,
            timeProvider = { nowMs }
        )

        assertTrue(tracker.canSend("creator@example.com"))
        assertEquals(0, tracker.remainingSeconds("creator@example.com"))

        tracker.recordSent("creator@example.com")
        assertFalse(tracker.canSend("creator@example.com"))
        assertEquals(60, tracker.remainingSeconds("creator@example.com"))

        nowMs += 25_000L
        assertFalse(tracker.canSend("creator@example.com"))
        assertEquals(35, tracker.remainingSeconds("creator@example.com"))

        nowMs += 35_000L
        assertTrue(tracker.canSend("creator@example.com"))
        assertEquals(0, tracker.remainingSeconds("creator@example.com"))

        tracker.recordSent("creator@example.com")
        assertFalse(tracker.canSend("creator@example.com"))
        tracker.reset()
        assertTrue(tracker.canSend("creator@example.com"))
    }

    @Test
    fun unverifiedAccountIsBlockedFromProtectedRoutesAndTrialAccessWhileOfflineToolsStayPublic() {
        var verified = false
        AuthGateManager.sessionProvider = { true }
        AuthGateManager.emailVerifiedProvider = { verified }
        AuthGateManager.uidProvider = { "uid_unverified_1" }

        assertTrue(AuthGateManager.hasSignedInSession())
        assertTrue(AuthGateManager.isUnverifiedSignedIn())
        assertFalse(AuthGateManager.isAuthenticated())

        val uidFailure = AuthGateManager.requireAuthenticatedUid().exceptionOrNull()
        assertTrue(uidFailure is EmailNotVerifiedException)

        val protectedTargets = listOf("paywall", "projects", "ai_idea", "export_history", "devices")
        for (route in protectedTargets) {
            val decision = AuthGateManager.checkNavigation(route, actionLabel = "Protected")
            assertTrue("Expected $route blocked for unverified user", decision is AuthGateDecision.Blocked)
            val blocked = decision as AuthGateDecision.Blocked
            assertTrue("Expected requiresEmailVerification=true for $route", blocked.requiresEmailVerification)
            assertFalse(blocked.isSessionExpired)
        }

        val opBlocked = AuthGateManager.checkOperation(ProtectedOperation.AI_SCRIPT_GEN, "ai_script_writer")
        assertTrue(opBlocked is AuthGateDecision.Blocked)
        assertTrue((opBlocked as AuthGateDecision.Blocked).requiresEmailVerification)

        // Basic offline photo, video, and camera tools must stay accessible without forcing login/verification
        val offlineRoutes = listOf(
            "home",
            "camera_studio",
            "screen_recorder",
            "video_editor",
            "video_compressor",
            "audio_studio",
            "image_tools",
            "thumbnail_studio",
            "email_verification"
        )
        for (route in offlineRoutes) {
            assertEquals(RouteAccess.PUBLIC, AuthGateManager.classifyRoute(route))
            assertTrue(AuthGateManager.checkNavigation(route) is AuthGateDecision.Allowed)
        }

        // Once verified, protected routes and UID access unlock immediately
        verified = true
        assertFalse(AuthGateManager.isUnverifiedSignedIn())
        assertTrue(AuthGateManager.isAuthenticated())
        assertEquals("uid_unverified_1", AuthGateManager.requireAuthenticatedUid().getOrNull())
        assertTrue(AuthGateManager.checkNavigation("paywall") is AuthGateDecision.Allowed)
        assertTrue(AuthGateManager.checkNavigation("projects") is AuthGateDecision.Allowed)
    }

    @Test
    fun passwordRecoveryValidationAndNonEnumerationErrorClassificationWorkInAllFiveLanguages() = runBlocking {
        val invalidReset = FirebaseRepository.requestPasswordReset("not-an-email")
        assertTrue(invalidReset is PasswordResetResult.Failure)
        assertEquals(AuthFlowErrorKind.INVALID_EMAIL, (invalidReset as PasswordResetResult.Failure).errorKind)

        assertEquals(
            AuthFlowErrorKind.INVALID_EMAIL,
            AuthErrorClassifier.classifyFirebaseError(InvalidEmailFormatException())
        )
        assertEquals(
            AuthFlowErrorKind.EMAIL_NOT_VERIFIED,
            AuthErrorClassifier.classifyFirebaseError(EmailNotVerifiedException())
        )
        assertEquals(
            AuthFlowErrorKind.RATE_LIMITED,
            AuthErrorClassifier.classifyFirebaseError(RuntimeException("Too many requests quota exceeded"))
        )
        assertEquals(
            AuthFlowErrorKind.NETWORK_ERROR,
            AuthErrorClassifier.classifyFirebaseError(RuntimeException("A network error occurred"))
        )

        // Never expose account existence on password reset
        for (lang in AppLanguage.values()) {
            val safeResetMsg = AuthErrorClassifier.localize(
                lang = lang,
                kind = AuthFlowErrorKind.USER_NOT_FOUND_SAFE,
                isPasswordReset = true
            )
            assertEquals(Strings.get(lang, "password_reset_neutral_sent"), safeResetMsg)
            assertFalse(safeResetMsg.contains("not found", ignoreCase = true))
            assertFalse(safeResetMsg.contains("unregistered", ignoreCase = true))

            for (key in newAccountFlowKeys) {
                val value = Strings.get(lang, key)
                assertTrue("Blank localization for $key in $lang", value.isNotBlank())
                assertNotEquals("Missing translation for $key in $lang", key, value)
            }
        }
    }

    @Test
    fun emailVerificationScreenShowsStatusCooldownErrorAndSupportsRtl() {
        var checkClicks = 0
        var resendClicks = 0
        var switchClicks = 0
        var cooldown by mutableIntStateOf(42)
        var statusMsg by mutableStateOf(Strings.get(AppLanguage.ENGLISH, "email_verification_sent"))
        var errorMsg by mutableStateOf("")
        var lang by mutableStateOf(AppLanguage.ENGLISH)

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                EmailVerificationScreen(
                    currentLang = lang,
                    email = "creator@example.com",
                    isLoading = false,
                    statusMessage = statusMsg,
                    errorMessage = errorMsg,
                    resendCooldownSeconds = cooldown,
                    onCheckVerified = { checkClicks++ },
                    onResendEmail = { resendClicks++ },
                    onSwitchAccount = { switchClicks++ },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("email_verification_screen").assertIsDisplayed()
        assertEquals(
            LayoutDirection.Ltr,
            composeRule.onNodeWithTag("email_verification_screen").fetchSemanticsNode().layoutInfo.layoutDirection
        )
        composeRule.onNodeWithTag("email_verification_email_text").assertIsDisplayed()
        composeRule.onNodeWithTag("email_verification_status_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("email_verification_resend_button").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag("email_verification_check_button").performScrollTo().performClick()
        assertEquals(1, checkClicks)

        // When cooldown reaches 0, resend button becomes enabled
        cooldown = 0
        statusMsg = ""
        errorMsg = Strings.get(AppLanguage.ENGLISH, "still_not_verified")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("email_verification_error_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("email_verification_resend_button").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("email_verification_resend_button").performClick()
        assertEquals(1, resendClicks)

        composeRule.onNodeWithTag("email_verification_switch_account_button").performScrollTo().performClick()
        assertEquals(1, switchClicks)

        // Verify Arabic & Urdu RTL rendering inside EmailVerificationScreen
        lang = AppLanguage.ARABIC
        composeRule.waitForIdle()
        assertEquals(
            LayoutDirection.Rtl,
            composeRule.onNodeWithTag("email_verification_screen").fetchSemanticsNode().layoutInfo.layoutDirection
        )
        composeRule.onNodeWithText(Strings.get(AppLanguage.ARABIC, "check_verification_status")).performScrollTo().assertIsDisplayed()

        lang = AppLanguage.URDU
        composeRule.waitForIdle()
        assertEquals(
            LayoutDirection.Rtl,
            composeRule.onNodeWithTag("email_verification_screen").fetchSemanticsNode().layoutInfo.layoutDirection
        )
        composeRule.onNodeWithText(Strings.get(AppLanguage.URDU, "check_verification_status")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun loginScreenValidatesEmailInputsAndRendersVerificationWhenPending() {
        var signInCalls = 0
        var resetCalls = 0
        var pendingEmail by mutableStateOf<String?>(null)

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                LoginScreen(
                    currentLang = AppLanguage.ENGLISH,
                    isLoading = false,
                    errorMessage = "",
                    initialTab = 0,
                    verificationPendingEmail = pendingEmail,
                    verificationStatusMessage = Strings.get(AppLanguage.ENGLISH, "email_verification_sent"),
                    resendCooldownSeconds = 0,
                    onGoogleSignInClicked = {},
                    onEmailSignIn = { _, _ -> signInCalls++ },
                    onEmailRegister = { _, _, _ -> },
                    onPasswordReset = { resetCalls++ },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Invalid email on Sign In is rejected locally before Firebase call
        composeRule.onNodeWithTag("login_email_input").performTextInput("bad-email")
        composeRule.onNodeWithTag("login_password_input").performTextInput("StrongPass123")
        composeRule.onNodeWithTag("login_submit_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(0, signInCalls)
        composeRule.onNodeWithTag("login_error_banner").assertIsDisplayed()
        composeRule.onNodeWithText(Strings.get(AppLanguage.ENGLISH, "invalid_email_format")).assertIsDisplayed()

        // Invalid email inside Forgot Password dialog is rejected safely
        composeRule.onNodeWithTag("forgot_password_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("password_reset_email_input").performTextInput("invalid@")
        composeRule.onNodeWithTag("password_reset_send_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0, resetCalls)
        composeRule.onNodeWithTag("password_reset_dialog_error").assertIsDisplayed()

        // Setting verificationPendingEmail transitions LoginScreen into EmailVerificationScreen
        pendingEmail = "pending@example.com"
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("email_verification_screen").assertIsDisplayed()
    }

    @Test
    fun paywallDoesNotSelfGrantPremiumOnButtonClickWithoutVerifiedBilling() {
        var refreshCalls = 0
        var status by mutableStateOf("trial")

        composeRule.setContent {
            OneCreatorSoftTheme(themeMode = "dark") {
                PaywallScreen(
                    currentLang = AppLanguage.ENGLISH,
                    context = context,
                    licenseStatus = status,
                    licensePlan = "trial",
                    trialDaysRemaining = 5,
                    onRefreshEntitlement = { refreshCalls++ },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("paywall_subscribe_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, refreshCalls)
        assertEquals("trial", status)
        composeRule.onNodeWithTag("paywall_status_message").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(Strings.get(AppLanguage.ENGLISH, "paywall_billing_unavailable")).assertIsDisplayed()

        composeRule.onNodeWithTag("paywall_restore_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(2, refreshCalls)
        assertEquals("trial", status)
        composeRule.onNodeWithText(Strings.get(AppLanguage.ENGLISH, "paywall_restore_unavailable")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun firebaseOwnershipHelperAndLyricsCloudGatewayRejectUnverifiedOrMismatchedUsers() = runBlocking {
        // 1. FirebaseRepository ownership + email verification guard
        assertFalse(FirebaseRepository.hasVerifiedOwnerAccess(null, true))
        assertFalse(FirebaseRepository.hasVerifiedOwnerAccess("", true))
        assertFalse(FirebaseRepository.hasVerifiedOwnerAccess("uid_1", false))
        assertFalse(FirebaseRepository.hasVerifiedOwnerAccess("uid_1", false, "uid_1"))
        assertFalse(FirebaseRepository.hasVerifiedOwnerAccess("uid_1", true, ""))
        assertFalse(FirebaseRepository.hasVerifiedOwnerAccess("uid_1", true, "uid_2"))
        assertTrue(FirebaseRepository.hasVerifiedOwnerAccess("uid_1", true))
        assertTrue(FirebaseRepository.hasVerifiedOwnerAccess("uid_1", true, "uid_1"))

        assertEquals(-1, FirebaseRepository.getRealtimeOnlineCount())

        // 2. FirestoreLyricsRemoteGateway must block unverified signed-in sessions via AuthGateManager
        val gateway = FirestoreLyricsRemoteGateway()
        var verified = false
        AuthGateManager.sessionProvider = { true }
        AuthGateManager.emailVerifiedProvider = { verified }
        AuthGateManager.uidProvider = { "uid_lyrics_test" }

        assertNull(gateway.currentAuthenticatedUid())

        verified = true
        assertEquals("uid_lyrics_test", gateway.currentAuthenticatedUid())
    }
}
