package com.alaminitbd.onecreatorsoft

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.alaminitbd.onecreatorsoft.auth.AuthErrorClassifier
import com.alaminitbd.onecreatorsoft.auth.AuthFlowErrorKind
import com.alaminitbd.onecreatorsoft.auth.AuthGateDecision
import com.alaminitbd.onecreatorsoft.auth.AuthGateManager
import com.alaminitbd.onecreatorsoft.auth.AuthMode
import com.alaminitbd.onecreatorsoft.auth.AuthRequiredDialog
import com.alaminitbd.onecreatorsoft.auth.EmailRegisterResult
import com.alaminitbd.onecreatorsoft.auth.EmailSignInResult
import com.alaminitbd.onecreatorsoft.auth.EmailVerificationCooldownTracker
import com.alaminitbd.onecreatorsoft.auth.PasswordResetResult
import com.alaminitbd.onecreatorsoft.auth.PendingAuthAction
import com.alaminitbd.onecreatorsoft.auth.ProtectedOperation
import com.alaminitbd.onecreatorsoft.data.*
import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.alaminitbd.onecreatorsoft.screenrecord.ScreenRecorderScreen
import com.alaminitbd.onecreatorsoft.ui.ar.ArPreviewScreen
import com.alaminitbd.onecreatorsoft.ui.audio.*
import com.alaminitbd.onecreatorsoft.ui.components.FeatureDiscoverySheet
import com.alaminitbd.onecreatorsoft.ui.components.buildFeatureDiscoveryInfo
import com.alaminitbd.onecreatorsoft.ui.design.*
import com.alaminitbd.onecreatorsoft.ui.editor.*
import com.alaminitbd.onecreatorsoft.ui.lyrics.*
import com.alaminitbd.onecreatorsoft.ui.screens.*
import com.alaminitbd.onecreatorsoft.ui.script.*
import com.alaminitbd.onecreatorsoft.ui.theme.OneCreatorSoftTheme
import com.alaminitbd.onecreatorsoft.ui.toolbox.*
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private const val APP_CHECK_TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(APP_CHECK_TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(APP_CHECK_TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(APP_CHECK_TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(APP_CHECK_TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(APP_CHECK_TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(APP_CHECK_TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(APP_CHECK_TAG, "Failed to initialize Firebase App Check", e)
    }
}

class MainActivity : ComponentActivity() {
    private val TAG = "MainActivity"
    private lateinit var prefsManager: PreferencesManager
    private lateinit var appDatabase: AppDatabase
    private lateinit var credentialManager: CredentialManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Firebase from google-services.json", e)
        }
        configureAppCheck(this, intent)

        prefsManager = PreferencesManager(applicationContext)
        appDatabase = AppDatabase.getDatabase(applicationContext)
        credentialManager = CredentialManager.create(this)
        com.alaminitbd.onecreatorsoft.audio.mastering.RecycleBinCleanupWorker.schedulePeriodicCleanup(applicationContext)

        setContent {
            val navController = rememberNavController()

            val langCode by prefsManager.languageFlow.collectAsState(initial = "bn")
            val themeMode by prefsManager.themeModeFlow.collectAsState(initial = "dark")
            val uiScale by prefsManager.uiScaleFlow.collectAsState(initial = 1.0f)
            val orientation by prefsManager.orientationFlow.collectAsState(initial = "auto")

            val currentLang = when (langCode) {
                "en" -> AppLanguage.ENGLISH
                "hi" -> AppLanguage.HINDI
                "ar" -> AppLanguage.ARABIC
                "ur" -> AppLanguage.URDU
                else -> AppLanguage.BANGLA
            }

            requestedOrientation = when (orientation) {
                "portrait" -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                "landscape" -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }

            var currentUser by remember { mutableStateOf(FirebaseRepository.auth?.currentUser) }
            var isUserVerified by remember { mutableStateOf(currentUser?.isEmailVerified == true) }
            val isVerifiedAuthenticated = currentUser != null && isUserVerified
            var hadAuthenticatedSession by remember { mutableStateOf(isVerifiedAuthenticated) }
            var sessionExpiredFlag by remember { mutableStateOf(false) }
            var isManualSignOut by remember { mutableStateOf(false) }

            var licenseStatus by remember { mutableStateOf(if (isVerifiedAuthenticated) "trial" else "guest") }
            var licensePlan by remember { mutableStateOf(if (isVerifiedAuthenticated) "trial" else "guest") }
            var trialDaysRemaining by remember { mutableIntStateOf(0) }
            var isAuthLoading by remember { mutableStateOf(false) }
            var authErrorMessage by remember { mutableStateOf("") }
            var resetStatusMessage by remember { mutableStateOf("") }
            var verificationPendingEmail by remember { mutableStateOf<String?>(null) }
            var verificationStatusMessage by remember { mutableStateOf("") }
            val cooldownTracker = remember { EmailVerificationCooldownTracker() }
            var resendCooldownSeconds by remember { mutableIntStateOf(0) }

            var pendingAuthAction by remember { mutableStateOf<PendingAuthAction?>(null) }
            var authPromptAction by remember { mutableStateOf<PendingAuthAction?>(null) }
            var discoveryToolId by remember { mutableStateOf<String?>(null) }
            var showAccountSecurityDialog by remember { mutableStateOf(false) }

            LaunchedEffect(resendCooldownSeconds > 0, verificationPendingEmail) {
                while (resendCooldownSeconds > 0) {
                    delay(500L)
                    val targetEmail = verificationPendingEmail ?: currentUser?.email
                    resendCooldownSeconds = cooldownTracker.remainingSeconds(targetEmail)
                }
            }

            // Authoritative FirebaseAuth listener to catch external revocation / expiry in real time
            DisposableEffect(Unit) {
                val auth = FirebaseRepository.auth
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    val updatedUser = firebaseAuth.currentUser
                    val verifiedNow = updatedUser?.isEmailVerified == true
                    if (updatedUser == null && hadAuthenticatedSession && !isManualSignOut) {
                        sessionExpiredFlag = true
                    }
                    if (updatedUser == null) {
                        isUserVerified = false
                        verificationPendingEmail = null
                        verificationStatusMessage = ""
                        licenseStatus = "guest"
                        licensePlan = "guest"
                        trialDaysRemaining = 0
                    } else {
                        isUserVerified = verifiedNow
                        if (verifiedNow) {
                            hadAuthenticatedSession = true
                            sessionExpiredFlag = false
                        }
                    }
                    currentUser = updatedUser
                }
                auth?.addAuthStateListener(listener)
                onDispose {
                    auth?.removeAuthStateListener(listener)
                }
            }

            fun openAuthScreen(mode: AuthMode, actionToResume: PendingAuthAction? = pendingAuthAction) {
                authPromptAction = null
                discoveryToolId = null
                pendingAuthAction = actionToResume
                authErrorMessage = ""
                resetStatusMessage = ""
                verificationPendingEmail = null
                verificationStatusMessage = ""
                navController.navigate("login?tab=${mode.tabIndex}") {
                    launchSingleTop = true
                }
            }

            fun navigateOrPromptAuth(route: String, actionLabel: String = "", operation: ProtectedOperation? = null) {
                when (val decision = AuthGateManager.checkNavigation(
                    targetRoute = route,
                    actionLabel = actionLabel,
                    operation = operation,
                    hadPriorSession = sessionExpiredFlag
                )) {
                    is AuthGateDecision.Allowed -> {
                        navController.navigate(route)
                    }
                    is AuthGateDecision.Blocked -> {
                        pendingAuthAction = decision.pendingAction
                        if (decision.requiresEmailVerification) {
                            authPromptAction = null
                            verificationPendingEmail = currentUser?.email
                            verificationStatusMessage = ""
                            authErrorMessage = Strings.get(currentLang, "email_verification_required")
                            navController.navigate("email_verification") {
                                launchSingleTop = true
                            }
                        } else {
                            authPromptAction = decision.pendingAction
                        }
                    }
                }
            }

            @Composable
            fun RedirectProtectedRouteToLogin(route: String, actionLabel: String = "") {
                LaunchedEffect(route, currentUser, isUserVerified) {
                    val pending = PendingAuthAction(targetRoute = route, actionLabel = actionLabel)
                    pendingAuthAction = pending
                    val signedInUnverified = currentUser != null && !isUserVerified
                    if (signedInUnverified) {
                        verificationPendingEmail = currentUser?.email
                        verificationStatusMessage = ""
                        authErrorMessage = Strings.get(currentLang, "email_verification_required")
                        navController.navigate("email_verification") {
                            popUpTo("home") { inclusive = false }
                            launchSingleTop = true
                        }
                    } else {
                        authErrorMessage = if (sessionExpiredFlag) {
                            Strings.get(currentLang, "session_expired")
                        } else {
                            ""
                        }
                        navController.navigate("login?tab=0") {
                            popUpTo("home") { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                }
            }

            fun setupAccountAndNavigate(user: FirebaseUser) {
                isAuthLoading = true
                authErrorMessage = ""
                lifecycleScope.launch {
                    val verified = if (user.isEmailVerified) {
                        true
                    } else {
                        FirebaseRepository.refreshUserVerification(user).getOrNull() == true
                    }
                    if (!verified) {
                        currentUser = user
                        isUserVerified = false
                        licenseStatus = "guest"
                        licensePlan = "guest"
                        trialDaysRemaining = 0
                        verificationPendingEmail = user.email.orEmpty()
                        verificationStatusMessage = ""
                        authErrorMessage = Strings.get(currentLang, "email_verification_required")
                        isAuthLoading = false
                        navController.navigate("email_verification") {
                            launchSingleTop = true
                        }
                        return@launch
                    }

                    val deviceId = prefsManager.getOrCreateDeviceId()
                    val initResult = FirebaseRepository.initializeUserAndLicense(
                        uid = user.uid,
                        name = user.displayName ?: user.email?.substringBefore("@") ?: "",
                        email = user.email ?: "",
                        photoUrl = user.photoUrl?.toString() ?: "",
                        deviceId = deviceId,
                        model = android.os.Build.MODEL,
                        language = langCode
                    )

                    if (initResult.isSuccess) {
                        val state = initResult.getOrNull()
                        if (state != null && state.isBlocked) {
                            FirebaseRepository.auth?.signOut()
                            currentUser = null
                            isUserVerified = false
                            verificationPendingEmail = null
                            licenseStatus = "guest"
                            licensePlan = "guest"
                            trialDaysRemaining = 0
                            authErrorMessage = Strings.get(currentLang, "account_blocked")
                            isAuthLoading = false
                            navController.navigate("login?tab=0") { popUpTo("home") { inclusive = false } }
                            return@launch
                        }

                        val lic = FirebaseRepository.getLicense(user.uid)
                        if (lic != null) {
                            licenseStatus = lic.status
                            licensePlan = lic.plan
                            trialDaysRemaining = FirebaseRepository.getTrialDaysRemaining(lic.trialStart)
                        } else {
                            licenseStatus = "trial"
                            licensePlan = "trial"
                            trialDaysRemaining = 0
                        }
                        currentUser = user
                        isUserVerified = true
                        verificationPendingEmail = null
                        verificationStatusMessage = ""
                        hadAuthenticatedSession = true
                        sessionExpiredFlag = false
                        isAuthLoading = false

                        val targetRoute = pendingAuthAction?.targetRoute?.takeIf {
                            it.isNotBlank() && it != "login" && it != "register" && it != "email_verification"
                        } ?: "home"
                        pendingAuthAction = null

                        android.widget.Toast.makeText(
                            this@MainActivity,
                            Strings.get(currentLang, "authentication_successful"),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()

                        navController.navigate(targetRoute) {
                            popUpTo("home") { inclusive = false }
                            launchSingleTop = true
                        }
                    } else {
                        val ex = initResult.exceptionOrNull()
                        if (ex is FirebaseRepository.AccountBlockedException) {
                            FirebaseRepository.auth?.signOut()
                            currentUser = null
                            isUserVerified = false
                            verificationPendingEmail = null
                            licenseStatus = "guest"
                            licensePlan = "guest"
                            trialDaysRemaining = 0
                            authErrorMessage = Strings.get(currentLang, "account_blocked")
                            isAuthLoading = false
                            navController.navigate("login?tab=0") { popUpTo("home") { inclusive = false } }
                        } else {
                            Log.e(TAG, "Account setup failed with network/firestore error", ex)
                            isAuthLoading = false
                            val kind = AuthErrorClassifier.classifyFirebaseError(ex)
                            authErrorMessage = if (kind == AuthFlowErrorKind.EMAIL_NOT_VERIFIED ||
                                kind == AuthFlowErrorKind.NETWORK_ERROR ||
                                kind == AuthFlowErrorKind.RATE_LIMITED
                            ) {
                                AuthErrorClassifier.localize(currentLang, kind)
                            } else {
                                Strings.get(currentLang, "init_failed_retry")
                            }
                        }
                    }
                }
            }

            LaunchedEffect(currentUser) {
                if (isAuthLoading) return@LaunchedEffect
                val user = currentUser
                if (user != null) {
                    val refreshResult = FirebaseRepository.refreshUserVerification(user)
                    val verified = refreshResult.getOrNull() ?: user.isEmailVerified
                    isUserVerified = verified
                    if (!verified) {
                        licenseStatus = "guest"
                        licensePlan = "guest"
                        trialDaysRemaining = 0
                        return@LaunchedEffect
                    }

                    val deviceId = prefsManager.getOrCreateDeviceId()
                    val initResult = FirebaseRepository.initializeUserAndLicense(
                        uid = user.uid,
                        name = user.displayName ?: user.email?.substringBefore("@") ?: "",
                        email = user.email ?: "",
                        photoUrl = user.photoUrl?.toString() ?: "",
                        deviceId = deviceId,
                        model = android.os.Build.MODEL,
                        language = langCode
                    )
                    if (initResult.isSuccess) {
                        val state = initResult.getOrNull()
                        if (state != null && state.isBlocked) {
                            FirebaseRepository.auth?.signOut()
                            currentUser = null
                            isUserVerified = false
                            licenseStatus = "guest"
                            licensePlan = "guest"
                            trialDaysRemaining = 0
                            authErrorMessage = Strings.get(currentLang, "account_blocked")
                        } else {
                            hadAuthenticatedSession = true
                            sessionExpiredFlag = false
                            val lic = FirebaseRepository.getLicense(user.uid)
                            if (lic != null) {
                                licenseStatus = lic.status
                                licensePlan = lic.plan
                                trialDaysRemaining = FirebaseRepository.getTrialDaysRemaining(lic.trialStart)
                            }
                        }
                    } else {
                        val ex = initResult.exceptionOrNull()
                        if (ex is FirebaseRepository.AccountBlockedException) {
                            FirebaseRepository.auth?.signOut()
                            currentUser = null
                            isUserVerified = false
                            licenseStatus = "guest"
                            licensePlan = "guest"
                            trialDaysRemaining = 0
                            authErrorMessage = Strings.get(currentLang, "account_blocked")
                        }
                    }
                } else {
                    isUserVerified = false
                    licenseStatus = "guest"
                    licensePlan = "guest"
                    trialDaysRemaining = 0
                }
            }

            fun performGoogleSignIn() {
                val auth = FirebaseRepository.auth
                if (auth == null) {
                    authErrorMessage = Strings.get(currentLang, "sign_in_error")
                    return
                }

                val resId = resources.getIdentifier("default_web_client_id", "string", packageName)
                if (resId == 0) {
                    authErrorMessage = "Error: default_web_client_id was not generated from google-services.json"
                    return
                }
                val webClientId = getString(resId)

                val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId).build()
                val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()

                isAuthLoading = true
                authErrorMessage = ""

                lifecycleScope.launch {
                    try {
                        val result = credentialManager.getCredential(this@MainActivity, request)
                        val credential = result.credential
                        if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                            val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                            val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                            val authResult = auth.signInWithCredential(authCredential).await()
                            val user = authResult.user
                            if (user != null) {
                                setupAccountAndNavigate(user)
                            } else {
                                isAuthLoading = false
                                authErrorMessage = Strings.get(currentLang, "sign_in_error")
                            }
                        } else {
                            isAuthLoading = false
                            authErrorMessage = Strings.get(currentLang, "sign_in_error")
                        }
                    } catch (e: GetCredentialCancellationException) {
                        Log.w(TAG, "Google Sign-In flow cancelled: ${e.message}", e)
                        isAuthLoading = false
                        authErrorMessage = Strings.get(currentLang, "sign_in_cancelled")
                    } catch (e: Exception) {
                        Log.e(TAG, "Google Sign-In failed", e)
                        isAuthLoading = false
                        val kind = AuthErrorClassifier.classifyFirebaseError(e)
                        authErrorMessage = AuthErrorClassifier.localize(currentLang, kind)
                    }
                }
            }

            fun performEmailSignIn(email: String, pass: String) {
                isAuthLoading = true
                authErrorMessage = ""
                resetStatusMessage = ""
                verificationStatusMessage = ""
                lifecycleScope.launch {
                    val result = FirebaseRepository.signInWithEmail(email, pass)
                    if (result.isSuccess) {
                        when (val signInOutcome = result.getOrNull()) {
                            is EmailSignInResult.Verified -> {
                                setupAccountAndNavigate(signInOutcome.user)
                            }
                            is EmailSignInResult.VerificationRequired -> {
                                isAuthLoading = false
                                currentUser = signInOutcome.user
                                isUserVerified = false
                                licenseStatus = "guest"
                                licensePlan = "guest"
                                trialDaysRemaining = 0
                                verificationPendingEmail = signInOutcome.email
                                verificationStatusMessage = ""
                                authErrorMessage = Strings.get(currentLang, "email_verification_required")
                                resendCooldownSeconds = cooldownTracker.remainingSeconds(signInOutcome.email)
                                navController.navigate("email_verification") {
                                    launchSingleTop = true
                                }
                            }
                            null -> {
                                isAuthLoading = false
                                authErrorMessage = Strings.get(currentLang, "invalid_credentials")
                            }
                        }
                    } else {
                        isAuthLoading = false
                        val kind = AuthErrorClassifier.classifyFirebaseError(result.exceptionOrNull())
                        authErrorMessage = AuthErrorClassifier.localize(currentLang, kind)
                    }
                }
            }

            fun performEmailRegister(email: String, pass: String, name: String) {
                isAuthLoading = true
                authErrorMessage = ""
                resetStatusMessage = ""
                verificationStatusMessage = ""
                lifecycleScope.launch {
                    val result = FirebaseRepository.registerWithEmail(email, pass, name)
                    if (result.isSuccess) {
                        when (val regOutcome = result.getOrNull()) {
                            is EmailRegisterResult.VerificationSent -> {
                                isAuthLoading = false
                                currentUser = regOutcome.user
                                isUserVerified = false
                                licenseStatus = "guest"
                                licensePlan = "guest"
                                trialDaysRemaining = 0
                                verificationPendingEmail = regOutcome.email
                                authErrorMessage = ""
                                verificationStatusMessage = Strings.get(currentLang, "email_verification_sent")
                                cooldownTracker.recordSent(regOutcome.email)
                                resendCooldownSeconds = cooldownTracker.remainingSeconds(regOutcome.email)
                                navController.navigate("email_verification") {
                                    launchSingleTop = true
                                }
                            }
                            is EmailRegisterResult.CreatedVerificationSendFailed -> {
                                isAuthLoading = false
                                currentUser = regOutcome.user
                                isUserVerified = false
                                licenseStatus = "guest"
                                licensePlan = "guest"
                                trialDaysRemaining = 0
                                verificationPendingEmail = regOutcome.email
                                verificationStatusMessage = ""
                                val kind = AuthErrorClassifier.classifyFirebaseError(regOutcome.cause)
                                authErrorMessage = if (kind == AuthFlowErrorKind.RATE_LIMITED ||
                                    kind == AuthFlowErrorKind.NETWORK_ERROR
                                ) {
                                    AuthErrorClassifier.localize(currentLang, kind)
                                } else {
                                    Strings.get(currentLang, "verification_send_failed")
                                }
                                navController.navigate("email_verification") {
                                    launchSingleTop = true
                                }
                            }
                            null -> {
                                isAuthLoading = false
                                authErrorMessage = Strings.get(currentLang, "sign_in_error")
                            }
                        }
                    } else {
                        isAuthLoading = false
                        val kind = AuthErrorClassifier.classifyFirebaseError(result.exceptionOrNull())
                        authErrorMessage = AuthErrorClassifier.localize(currentLang, kind)
                    }
                }
            }

            fun performCheckVerification() {
                val target = currentUser ?: FirebaseRepository.auth?.currentUser
                if (target == null) {
                    authErrorMessage = Strings.get(currentLang, "sign_in_error")
                    return
                }
                isAuthLoading = true
                authErrorMessage = ""
                verificationStatusMessage = ""
                lifecycleScope.launch {
                    val res = FirebaseRepository.refreshUserVerification(target)
                    if (res.isSuccess) {
                        val verified = res.getOrNull() == true
                        if (verified) {
                            verificationStatusMessage = Strings.get(currentLang, "email_verified_success")
                            setupAccountAndNavigate(target)
                        } else {
                            isAuthLoading = false
                            isUserVerified = false
                            authErrorMessage = Strings.get(currentLang, "still_not_verified")
                        }
                    } else {
                        isAuthLoading = false
                        val kind = AuthErrorClassifier.classifyFirebaseError(res.exceptionOrNull())
                        authErrorMessage = AuthErrorClassifier.localize(currentLang, kind)
                    }
                }
            }

            fun performResendVerification() {
                val target = currentUser ?: FirebaseRepository.auth?.currentUser
                val targetEmail = verificationPendingEmail ?: target?.email
                if (target == null) {
                    authErrorMessage = Strings.get(currentLang, "sign_in_error")
                    return
                }
                if (!cooldownTracker.canSend(targetEmail)) {
                    resendCooldownSeconds = cooldownTracker.remainingSeconds(targetEmail)
                    return
                }
                isAuthLoading = true
                authErrorMessage = ""
                verificationStatusMessage = ""
                lifecycleScope.launch {
                    val res = FirebaseRepository.resendVerificationEmail(target)
                    if (res.isSuccess) {
                        val alreadyVerified = res.getOrNull() == true
                        if (alreadyVerified) {
                            verificationStatusMessage = Strings.get(currentLang, "email_verified_success")
                            setupAccountAndNavigate(target)
                        } else {
                            isAuthLoading = false
                            cooldownTracker.recordSent(targetEmail)
                            resendCooldownSeconds = cooldownTracker.remainingSeconds(targetEmail)
                            verificationStatusMessage = Strings.get(currentLang, "email_verification_sent")
                        }
                    } else {
                        isAuthLoading = false
                        val kind = AuthErrorClassifier.classifyFirebaseError(res.exceptionOrNull())
                        authErrorMessage = if (kind == AuthFlowErrorKind.RATE_LIMITED ||
                            kind == AuthFlowErrorKind.NETWORK_ERROR
                        ) {
                            AuthErrorClassifier.localize(currentLang, kind)
                        } else {
                            Strings.get(currentLang, "verification_send_failed")
                        }
                    }
                }
            }

            fun performPasswordReset(email: String) {
                isAuthLoading = true
                authErrorMessage = ""
                resetStatusMessage = ""
                lifecycleScope.launch {
                    when (val res = FirebaseRepository.requestPasswordReset(email)) {
                        is PasswordResetResult.NeutralSent -> {
                            isAuthLoading = false
                            resetStatusMessage = Strings.get(currentLang, "password_reset_neutral_sent")
                        }
                        is PasswordResetResult.Failure -> {
                            isAuthLoading = false
                            authErrorMessage = AuthErrorClassifier.localize(
                                lang = currentLang,
                                kind = res.errorKind,
                                isPasswordReset = true
                            )
                        }
                    }
                }
            }

            fun performSignOut(destinationRoute: String = "home") {
                isManualSignOut = true
                val uidToClear = currentUser?.uid
                if (!uidToClear.isNullOrBlank() && isUserVerified) {
                    FirebaseRepository.setRealtimePresence(uidToClear, false)
                }
                FirebaseRepository.auth?.signOut()
                lifecycleScope.launch {
                    try {
                        credentialManager.clearCredentialState(ClearCredentialStateRequest())
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to clear credential state", e)
                    }
                    currentUser = null
                    isUserVerified = false
                    verificationPendingEmail = null
                    verificationStatusMessage = ""
                    hadAuthenticatedSession = false
                    sessionExpiredFlag = false
                    licenseStatus = "guest"
                    licensePlan = "guest"
                    trialDaysRemaining = 0
                    resendCooldownSeconds = 0
                    cooldownTracker.reset()
                    if (destinationRoute == "home") {
                        pendingAuthAction = null
                    }
                    authPromptAction = null
                    showAccountSecurityDialog = false
                    authErrorMessage = ""
                    resetStatusMessage = ""
                    isAuthLoading = false
                    isManualSignOut = false
                    if (destinationRoute == "home") {
                        navController.navigate("home") {
                            popUpTo(0) { inclusive = true }
                        }
                    } else {
                        navController.navigate(destinationRoute) {
                            popUpTo("home") { inclusive = false }
                            launchSingleTop = true
                        }
                    }
                }
            }

            OneCreatorSoftTheme(themeMode = themeMode, uiScale = uiScale) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = AuthGateManager.resolveStartDestination()
                    ) {
                        composable("language_picker") {
                            LanguagePickerScreen(
                                onLanguageSelected = { selectedLang ->
                                    lifecycleScope.launch {
                                        prefsManager.setLanguage(selectedLang.code)
                                        prefsManager.setFirstLaunchDone()
                                        if (isVerifiedAuthenticated) {
                                            currentUser?.let { user ->
                                                FirebaseRepository.updateUserLanguage(user.uid, selectedLang.code)
                                            }
                                        }
                                    }
                                    navController.navigate("home") {
                                        popUpTo("language_picker") { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(
                            route = "login?tab={tab}",
                            arguments = listOf(
                                navArgument("tab") {
                                    type = NavType.IntType
                                    defaultValue = 0
                                }
                            )
                        ) { backStackEntry ->
                            val initialTab = backStackEntry.arguments?.getInt("tab") ?: 0
                            LoginScreen(
                                currentLang = currentLang,
                                isLoading = isAuthLoading,
                                errorMessage = authErrorMessage,
                                initialTab = initialTab,
                                pendingActionLabel = pendingAuthAction?.actionLabel,
                                resetStatusMessage = resetStatusMessage,
                                verificationPendingEmail = verificationPendingEmail,
                                verificationStatusMessage = verificationStatusMessage,
                                resendCooldownSeconds = resendCooldownSeconds,
                                onGoogleSignInClicked = { performGoogleSignIn() },
                                onEmailSignIn = { email, pass -> performEmailSignIn(email, pass) },
                                onEmailRegister = { email, pass, name -> performEmailRegister(email, pass, name) },
                                onPasswordReset = { email -> performPasswordReset(email) },
                                onCheckVerification = { performCheckVerification() },
                                onResendVerification = { performResendVerification() },
                                onSwitchAccountFromVerification = { performSignOut(destinationRoute = "login?tab=0") },
                                onBack = {
                                    pendingAuthAction = null
                                    authErrorMessage = ""
                                    verificationPendingEmail = null
                                    verificationStatusMessage = ""
                                    if (!navController.popBackStack()) {
                                        navController.navigate("home") {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }

                        composable("register") {
                            LoginScreen(
                                currentLang = currentLang,
                                isLoading = isAuthLoading,
                                errorMessage = authErrorMessage,
                                initialTab = 1,
                                pendingActionLabel = pendingAuthAction?.actionLabel,
                                resetStatusMessage = resetStatusMessage,
                                verificationPendingEmail = verificationPendingEmail,
                                verificationStatusMessage = verificationStatusMessage,
                                resendCooldownSeconds = resendCooldownSeconds,
                                onGoogleSignInClicked = { performGoogleSignIn() },
                                onEmailSignIn = { email, pass -> performEmailSignIn(email, pass) },
                                onEmailRegister = { email, pass, name -> performEmailRegister(email, pass, name) },
                                onPasswordReset = { email -> performPasswordReset(email) },
                                onCheckVerification = { performCheckVerification() },
                                onResendVerification = { performResendVerification() },
                                onSwitchAccountFromVerification = { performSignOut(destinationRoute = "login?tab=0") },
                                onBack = {
                                    pendingAuthAction = null
                                    authErrorMessage = ""
                                    verificationPendingEmail = null
                                    verificationStatusMessage = ""
                                    if (!navController.popBackStack()) {
                                        navController.navigate("home") {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }

                        composable("email_verification") {
                            val pendingEmail = verificationPendingEmail ?: currentUser?.email.orEmpty()
                            EmailVerificationScreen(
                                currentLang = currentLang,
                                email = pendingEmail,
                                isLoading = isAuthLoading,
                                statusMessage = verificationStatusMessage,
                                errorMessage = authErrorMessage,
                                resendCooldownSeconds = resendCooldownSeconds,
                                onCheckVerified = { performCheckVerification() },
                                onResendEmail = { performResendVerification() },
                                onSwitchAccount = { performSignOut(destinationRoute = "login?tab=0") },
                                onBack = {
                                    pendingAuthAction = null
                                    authErrorMessage = ""
                                    verificationStatusMessage = ""
                                    verificationPendingEmail = null
                                    if (!navController.popBackStack()) {
                                        navController.navigate("home") {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }

                        composable("paywall") {
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("paywall", Strings.get(currentLang, "manage_subscription"))
                            } else {
                                PaywallScreen(
                                    currentLang = currentLang,
                                    context = applicationContext,
                                    licenseStatus = licenseStatus,
                                    licensePlan = licensePlan,
                                    trialDaysRemaining = trialDaysRemaining,
                                    onRefreshEntitlement = {
                                        val uid = currentUser?.uid
                                        if (!uid.isNullOrBlank()) {
                                            lifecycleScope.launch {
                                                val lic = FirebaseRepository.getLicense(uid)
                                                if (lic != null) {
                                                    licenseStatus = lic.status
                                                    licensePlan = lic.plan
                                                    trialDaysRemaining = FirebaseRepository.getTrialDaysRemaining(lic.trialStart)
                                                }
                                            }
                                        }
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }

                        composable("home") {
                            val user = currentUser
                            val isAuthed = isVerifiedAuthenticated
                            val realName = if (isAuthed) {
                                user?.let { u ->
                                    u.displayName?.takeIf { it.isNotBlank() }
                                        ?: u.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                                        ?: ""
                                } ?: ""
                            } else {
                                ""
                            }
                            HomeScreen(
                                currentLang = currentLang,
                                context = applicationContext,
                                userName = realName,
                                userPhotoUrl = if (isAuthed) user?.photoUrl?.toString() ?: "" else "",
                                uid = if (isAuthed) user?.uid ?: "" else "",
                                isAuthenticated = isAuthed,
                                onNavigateToTool = { toolId, _ ->
                                    val route = AuthGateManager.mapToolIdToRoute(toolId)
                                    val op = AuthGateManager.mapToolIdToOperation(toolId)
                                    val label = buildFeatureDiscoveryInfo(toolId, currentLang).title
                                    navigateOrPromptAuth(route, label, op)
                                },
                                onOpenProfile = { navController.navigate("profile") },
                                onOpenSettings = { navController.navigate("settings") },
                                onOpenProjects = {
                                    navigateOrPromptAuth(
                                        route = "projects",
                                        actionLabel = Strings.get(currentLang, "my_projects"),
                                        operation = ProtectedOperation.PRIVATE_PROJECTS
                                    )
                                },
                                onOpenPaywall = {
                                    navigateOrPromptAuth(
                                        route = "paywall",
                                        actionLabel = Strings.get(currentLang, "manage_subscription")
                                    )
                                },
                                onResumeProject = { proj ->
                                    val target = when (proj.projectType.lowercase()) {
                                        "audio" -> "audio_studio_workspace/${proj.id}"
                                        "script" -> "script_library"
                                        else -> "video_editor/${proj.id}"
                                    }
                                    navigateOrPromptAuth(target, proj.name, ProtectedOperation.PROJECT_EDIT)
                                },
                                onResumeScript = { scriptId ->
                                    navigateOrPromptAuth("smart_prompter/$scriptId", Strings.get(currentLang, "tool_teleprompter"), ProtectedOperation.SAVED_CONTENT)
                                },
                                onLoginClick = { openAuthScreen(AuthMode.LOGIN, null) },
                                onSignUpClick = { openAuthScreen(AuthMode.SIGN_UP, null) },
                                onOpenExportHistory = {
                                    navigateOrPromptAuth(
                                        route = "export_history",
                                        actionLabel = Strings.get(currentLang, "export_history_label"),
                                        operation = ProtectedOperation.EXPORT_HISTORY
                                    )
                                },
                                onOpenSecurity = {
                                    if (isVerifiedAuthenticated) {
                                        showAccountSecurityDialog = true
                                    } else if (currentUser != null && !isUserVerified) {
                                        verificationPendingEmail = currentUser?.email
                                        authErrorMessage = Strings.get(currentLang, "email_verification_required")
                                        navController.navigate("email_verification") { launchSingleTop = true }
                                    } else {
                                        authPromptAction = PendingAuthAction(
                                            targetRoute = "profile",
                                            actionLabel = Strings.get(currentLang, "account_security"),
                                            operation = ProtectedOperation.PERSONAL_PROFILE
                                        )
                                    }
                                },
                                onLogout = { performSignOut() },
                                onDiscoverTool = { toolId ->
                                    discoveryToolId = toolId
                                },
                                onRequireAuthForAction = { toolOrRoute, label ->
                                    val route = if (toolOrRoute in setOf("projects", "export_history", "paywall", "devices")) {
                                        toolOrRoute
                                    } else {
                                        AuthGateManager.mapToolIdToRoute(toolOrRoute)
                                    }
                                    val pending = PendingAuthAction(
                                        targetRoute = route,
                                        actionLabel = label,
                                        operation = AuthGateManager.mapToolIdToOperation(toolOrRoute)
                                    )
                                    pendingAuthAction = pending
                                    if (currentUser != null && !isUserVerified) {
                                        authPromptAction = null
                                        verificationPendingEmail = currentUser?.email
                                        authErrorMessage = Strings.get(currentLang, "email_verification_required")
                                        navController.navigate("email_verification") { launchSingleTop = true }
                                    } else {
                                        authPromptAction = pending
                                    }
                                }
                            )
                        }

                        composable("camera_studio") {
                            val projectRepo = remember {
                                ProjectRepository(
                                    context = applicationContext,
                                    projectDao = appDatabase.projectDao(),
                                    scriptDao = appDatabase.scriptDao()
                                )
                            }
                            CameraStudioScreen(
                                currentLang = currentLang,
                                projectRepository = projectRepo,
                                scope = lifecycleScope,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToProject = {
                                    navigateOrPromptAuth("projects", Strings.get(currentLang, "my_projects"), ProtectedOperation.PRIVATE_PROJECTS)
                                },
                                onOpenMicTest = { navController.navigate("microphone_test") }
                            )
                        }

                        composable(
                            "camera_studio/{projectId}",
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val projectId = backStackEntry.arguments?.getString("projectId")
                            val projectRepo = remember {
                                ProjectRepository(
                                    context = applicationContext,
                                    projectDao = appDatabase.projectDao(),
                                    scriptDao = appDatabase.scriptDao()
                                )
                            }
                            CameraStudioScreen(
                                currentLang = currentLang,
                                projectRepository = projectRepo,
                                scope = lifecycleScope,
                                initialProjectId = projectId,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToProject = {
                                    navigateOrPromptAuth("projects", Strings.get(currentLang, "my_projects"), ProtectedOperation.PRIVATE_PROJECTS)
                                },
                                onOpenMicTest = { navController.navigate("microphone_test") }
                            )
                        }

                        composable("ar_preview") {
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("ar_preview", Strings.get(currentLang, "tool_ar_preview"))
                            } else {
                                ArPreviewScreen(
                                    currentLang = currentLang,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }

                        composable("screen_recorder") {
                            val projectRepo = remember {
                                ProjectRepository(
                                    context = applicationContext,
                                    projectDao = appDatabase.projectDao(),
                                    scriptDao = appDatabase.scriptDao()
                                )
                            }
                            ScreenRecorderScreen(
                                currentLang = currentLang,
                                projectRepository = projectRepo,
                                scope = lifecycleScope,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToProject = { pId -> navController.navigate("video_editor/$pId") },
                                onNavigateToCompressor = { pId, assetId ->
                                    navController.navigate("video_compressor?projectId=$pId&assetId=$assetId")
                                },
                                onNavigateToAudioExtractor = { pId, assetId ->
                                    navController.navigate("audio_extractor?projectId=$pId&assetId=$assetId")
                                }
                            )
                        }

                        composable(
                            "screen_recorder/{projectId}",
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val projectId = backStackEntry.arguments?.getString("projectId")
                            val projectRepo = remember {
                                ProjectRepository(
                                    context = applicationContext,
                                    projectDao = appDatabase.projectDao(),
                                    scriptDao = appDatabase.scriptDao()
                                )
                            }
                            ScreenRecorderScreen(
                                currentLang = currentLang,
                                projectRepository = projectRepo,
                                scope = lifecycleScope,
                                initialProjectId = projectId,
                                onNavigateBack = { navController.popBackStack() },
                                onNavigateToProject = { pId -> navController.navigate("video_editor/$pId") },
                                onNavigateToCompressor = { pId, assetId ->
                                    navController.navigate("video_compressor?projectId=$pId&assetId=$assetId")
                                },
                                onNavigateToAudioExtractor = { pId, assetId ->
                                    navController.navigate("audio_extractor?projectId=$pId&assetId=$assetId")
                                }
                            )
                        }

                        composable("video_editor") {
                            VideoEditorProjectPickerScreen(
                                currentLang = currentLang,
                                onSelectProject = { projectId ->
                                    navController.navigate("video_editor/$projectId")
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            "video_editor/{projectId}",
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                            VideoEditorScreen(
                                currentLang = currentLang,
                                projectId = projectId,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("audio_studio") {
                            AudioStudioDashboardScreen(
                                currentLang = currentLang,
                                onOpenStudio = { pId, presetId ->
                                    if (presetId != null) {
                                        navController.navigate("audio_studio_workspace/$pId?preset=$presetId")
                                    } else {
                                        navController.navigate("audio_studio_workspace/$pId")
                                    }
                                },
                                onOpenLyricsLibrary = { navController.navigate("lyrics_vocal_studio") },
                                onOpenAiScript = {
                                    navigateOrPromptAuth("ai_idea", Strings.get(currentLang, "ai_idea_title"), ProtectedOperation.AI_SCRIPT_GEN)
                                },
                                onOpenMicTest = { navController.navigate("microphone_test") },
                                onOpenMasterExport = { pId ->
                                    navigateOrPromptAuth("audio_mastering/$pId", Strings.get(currentLang, "mastering_title"), ProtectedOperation.MEDIA_EXPORT)
                                },
                                onOpenExportHistory = {
                                    navigateOrPromptAuth("export_history", Strings.get(currentLang, "export_history_label"), ProtectedOperation.EXPORT_HISTORY)
                                },
                                onOpenRecycleBin = {
                                    navigateOrPromptAuth("recycle_bin", Strings.get(currentLang, "recycle_bin_title"), ProtectedOperation.ACCOUNT_STORAGE)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            "audio_mastering/{projectId}",
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("audio_mastering/$projectId", Strings.get(currentLang, "mastering_title"))
                            } else {
                                AudioMasteringScreen(
                                    currentLang = currentLang,
                                    projectId = projectId,
                                    onOpenExportHistory = { navController.navigate("export_history") },
                                    onOpenRecycleBin = { navController.navigate("recycle_bin") },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }

                        composable("export_history") {
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("export_history", Strings.get(currentLang, "export_history_label"))
                            } else {
                                ExportHistoryScreen(
                                    currentLang = currentLang,
                                    onOpenMasteringForProject = { pId -> navController.navigate("audio_mastering/$pId") },
                                    onOpenVideoEditorForProject = { pId -> navController.navigate("video_editor/$pId") },
                                    onOpenVideoCompressor = { navController.navigate("video_compressor") },
                                    onOpenRecycleBin = { navController.navigate("recycle_bin") },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }

                        composable("recycle_bin") {
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("recycle_bin", Strings.get(currentLang, "recycle_bin_title"))
                            } else {
                                RecycleBinScreen(
                                    currentLang = currentLang,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }

                        composable("microphone_test") {
                            MicrophoneTestScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("lyrics_vocal_studio") {
                            LyricsStudioScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() },
                                onCreateQuoteGraphic = { quote ->
                                    navController.navigate("graphics_studio?quote=${Uri.encode(quote)}")
                                }
                            )
                        }

                        composable("script_library") {
                            ScriptLibraryScreen(
                                currentLang = currentLang,
                                onOpenTeleprompter = { scriptId -> navController.navigate("smart_prompter/$scriptId") },
                                onNavigateToAiWriter = {
                                    navigateOrPromptAuth("ai_script_writer", Strings.get(currentLang, "ai_script_writer_title"), ProtectedOperation.AI_SCRIPT_GEN)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            "smart_prompter/{scriptId}",
                            arguments = listOf(navArgument("scriptId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val scriptId = backStackEntry.arguments?.getString("scriptId") ?: ""
                            SmartTeleprompterScreen(
                                currentLang = currentLang,
                                scriptId = scriptId,
                                onBack = { navController.popBackStack() },
                                onNavigateToVideoEditor = { projectId ->
                                    navController.navigate("video_editor/$projectId")
                                },
                                onNavigateToProjects = {
                                    navigateOrPromptAuth("projects", Strings.get(currentLang, "my_projects"), ProtectedOperation.PRIVATE_PROJECTS)
                                }
                            )
                        }

                        composable(
                            "audio_studio_workspace/{projectId}?preset={preset}",
                            arguments = listOf(
                                navArgument("projectId") { type = NavType.StringType },
                                navArgument("preset") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { backStackEntry ->
                            val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                            val presetId = backStackEntry.arguments?.getString("preset")
                            AudioStudioScreen(
                                currentLang = currentLang,
                                projectId = projectId,
                                initialPresetId = presetId,
                                onOpenMicTest = { navController.navigate("microphone_test") },
                                onOpenMastering = {
                                    navigateOrPromptAuth("audio_mastering/$projectId", Strings.get(currentLang, "mastering_title"), ProtectedOperation.MEDIA_EXPORT)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            "audio_studio_workspace/{projectId}",
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                            AudioStudioScreen(
                                currentLang = currentLang,
                                projectId = projectId,
                                initialPresetId = null,
                                onOpenMicTest = { navController.navigate("microphone_test") },
                                onOpenMastering = {
                                    navigateOrPromptAuth("audio_mastering/$projectId", Strings.get(currentLang, "mastering_title"), ProtectedOperation.MEDIA_EXPORT)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            "audio_studio/{projectId}",
                            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val projectId = backStackEntry.arguments?.getString("projectId") ?: ""
                            AudioStudioScreen(
                                currentLang = currentLang,
                                projectId = projectId,
                                initialPresetId = null,
                                onOpenMicTest = { navController.navigate("microphone_test") },
                                onOpenMastering = {
                                    navigateOrPromptAuth("audio_mastering/$projectId", Strings.get(currentLang, "mastering_title"), ProtectedOperation.MEDIA_EXPORT)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("ai_idea") {
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("ai_idea", Strings.get(currentLang, "ai_idea_title"))
                            } else {
                                AiScriptWriterScreen(
                                    currentLang = currentLang,
                                    onBack = { navController.popBackStack() },
                                    onNavigateToLibrary = { navController.navigate("script_library") },
                                    onNavigateToTeleprompter = { scriptId -> navController.navigate("smart_prompter/$scriptId") }
                                )
                            }
                        }

                        composable("ai_script_writer") {
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("ai_script_writer", Strings.get(currentLang, "ai_script_writer_title"))
                            } else {
                                AiScriptWriterScreen(
                                    currentLang = currentLang,
                                    onBack = { navController.popBackStack() },
                                    onNavigateToLibrary = { navController.navigate("script_library") },
                                    onNavigateToTeleprompter = { scriptId -> navController.navigate("smart_prompter/$scriptId") }
                                )
                            }
                        }

                        composable("seo_pkg") {
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("seo_pkg", Strings.get(currentLang, "tool_seo_package"))
                            } else {
                                SeoPackageScreen(
                                    currentLang = currentLang,
                                    context = applicationContext,
                                    onBack = { navController.popBackStack() },
                                    onCreateThumbnail = { headline ->
                                        navController.navigate("thumbnail_studio?headline=${Uri.encode(headline)}")
                                    }
                                )
                            }
                        }

                        composable(
                            "thumbnail_studio?headline={headline}",
                            arguments = listOf(
                                navArgument("headline") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { backStackEntry ->
                            val headline = backStackEntry.arguments?.getString("headline")
                            ThumbnailStudioScreen(
                                currentLang = currentLang,
                                initialHeadline = headline,
                                onBack = { navController.popBackStack() },
                                onOpenImageTools = { uriStr ->
                                    navController.navigate("image_tools?initialUri=${Uri.encode(uriStr)}")
                                }
                            )
                        }

                        composable(
                            "graphics_studio?quote={quote}",
                            arguments = listOf(
                                navArgument("quote") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { backStackEntry ->
                            val quote = backStackEntry.arguments?.getString("quote")
                            GraphicsStudioScreen(
                                currentLang = currentLang,
                                initialQuote = quote,
                                onBack = { navController.popBackStack() },
                                onOpenImageTools = { uriStr ->
                                    navController.navigate("image_tools?initialUri=${Uri.encode(uriStr)}")
                                }
                            )
                        }

                        composable("print_studio") {
                            PrintStudioScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() },
                                onOpenImageTools = { uriStr ->
                                    navController.navigate("image_tools?initialUri=${Uri.encode(uriStr)}")
                                }
                            )
                        }

                        composable("qr_code") {
                            QrBarcodeScreen(
                                currentLang = currentLang,
                                context = applicationContext,
                                onBack = { navController.popBackStack() },
                                onOpenScanner = { navController.navigate("qr_scanner") }
                            )
                        }

                        composable("qr_scanner") {
                            QrBarcodeScannerScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            "image_tools?initialUri={initialUri}",
                            arguments = listOf(
                                navArgument("initialUri") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { backStackEntry ->
                            val initialUri = backStackEntry.arguments?.getString("initialUri")
                            ImageToolsScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() },
                                onOpenMockup = { navController.navigate("image_mockup") },
                                initialImageUri = initialUri
                            )
                        }

                        composable("image_mockup") {
                            ImageMockupScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("storage_inspector") {
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("storage_inspector", Strings.get(currentLang, "storage_inspector_title"))
                            } else {
                                StorageInspectorScreen(
                                    currentLang = currentLang,
                                    onBack = { navController.popBackStack() },
                                    onOpenProject = { projId, projType ->
                                        when (projType.lowercase()) {
                                            "audio" -> navController.navigate("audio_studio_workspace/$projId")
                                            "script" -> navController.navigate("script_library")
                                            else -> navController.navigate("video_editor/$projId")
                                        }
                                    },
                                    onOpenRecycleBin = { navController.navigate("recycle_bin") }
                                )
                            }
                        }

                        composable("hook_generator") {
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("hook_generator", Strings.get(currentLang, "hook_generator_title"))
                            } else {
                                HookGeneratorScreen(
                                    currentLang = currentLang,
                                    onBack = { navController.popBackStack() },
                                    onNavigateToLibrary = { navController.navigate("script_library") }
                                )
                            }
                        }

                        composable("script_formatter") {
                            ScriptFormatterScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() },
                                onNavigateToLibrary = { navController.navigate("script_library") }
                            )
                        }

                        composable("video_compressor") {
                            VideoCompressorScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            "video_compressor?projectId={projectId}&assetId={assetId}",
                            arguments = listOf(
                                navArgument("projectId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("assetId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { backStackEntry ->
                            VideoCompressorScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() },
                                initialProjectId = backStackEntry.arguments?.getString("projectId"),
                                initialAssetId = backStackEntry.arguments?.getString("assetId")
                            )
                        }

                        composable("audio_extractor") {
                            AudioExtractorScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            "audio_extractor?projectId={projectId}&assetId={assetId}",
                            arguments = listOf(
                                navArgument("projectId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("assetId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { backStackEntry ->
                            AudioExtractorScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() },
                                initialProjectId = backStackEntry.arguments?.getString("projectId"),
                                initialAssetId = backStackEntry.arguments?.getString("assetId")
                            )
                        }

                        composable("projects") {
                            if (!isVerifiedAuthenticated) {
                                RedirectProtectedRouteToLogin("projects", Strings.get(currentLang, "my_projects"))
                            } else {
                                val projectRepo = remember {
                                    ProjectRepository(
                                        context = applicationContext,
                                        projectDao = appDatabase.projectDao(),
                                        scriptDao = appDatabase.scriptDao()
                                    )
                                }
                                ProjectsScreen(
                                    currentLang = currentLang,
                                    projectRepository = projectRepo,
                                    scope = lifecycleScope,
                                    onNavigateBack = { navController.popBackStack() },
                                    onOpenStudioForProject = { projId -> navController.navigate("camera_studio/$projId") },
                                    onOpenVideoEditorForProject = { projId -> navController.navigate("video_editor/$projId") }
                                )
                            }
                        }

                        composable("profile") {
                            val user = currentUser
                            val isAuthed = isVerifiedAuthenticated
                            val realName = if (isAuthed) {
                                user?.let { u ->
                                    u.displayName?.takeIf { it.isNotBlank() }
                                        ?: u.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                                        ?: ""
                                } ?: ""
                            } else {
                                ""
                            }
                            ProfileScreen(
                                currentLang = currentLang,
                                userName = realName,
                                email = if (isAuthed) user?.email ?: "" else "",
                                photoUrl = if (isAuthed) user?.photoUrl?.toString() ?: "" else "",
                                isAuthenticated = isAuthed,
                                licensePlan = licensePlan,
                                licenseStatus = licenseStatus,
                                onNavigateToDevices = { navigateOrPromptAuth("devices", Strings.get(currentLang, "devices_title")) },
                                onNavigateToSettings = { navController.navigate("settings") },
                                onNavigateToPaywall = { navigateOrPromptAuth("paywall", Strings.get(currentLang, "manage_subscription")) },
                                onNavigateToProjects = { navigateOrPromptAuth("projects", Strings.get(currentLang, "my_projects"), ProtectedOperation.PRIVATE_PROJECTS) },
                                onNavigateToExportHistory = { navigateOrPromptAuth("export_history", Strings.get(currentLang, "export_history_label"), ProtectedOperation.EXPORT_HISTORY) },
                                onNavigateToSecurity = {
                                    if (isAuthed) showAccountSecurityDialog = true
                                    else if (currentUser != null && !isUserVerified) {
                                        verificationPendingEmail = currentUser?.email
                                        authErrorMessage = Strings.get(currentLang, "email_verification_required")
                                        navController.navigate("email_verification") { launchSingleTop = true }
                                    } else {
                                        openAuthScreen(AuthMode.LOGIN, PendingAuthAction("profile", Strings.get(currentLang, "account_security")))
                                    }
                                },
                                onLoginClick = { openAuthScreen(AuthMode.LOGIN, PendingAuthAction("profile", Strings.get(currentLang, "profile"))) },
                                onSignUpClick = { openAuthScreen(AuthMode.SIGN_UP, PendingAuthAction("profile", Strings.get(currentLang, "profile"))) },
                                onLogout = { performSignOut() },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("devices") {
                            val user = currentUser
                            if (!isVerifiedAuthenticated || user == null) {
                                RedirectProtectedRouteToLogin("devices", Strings.get(currentLang, "devices_title"))
                            } else {
                                DevicesScreen(
                                    currentLang = currentLang,
                                    uid = user.uid,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }

                        composable("settings") {
                            val user = currentUser
                            val isAuthed = isVerifiedAuthenticated
                            val realName = if (isAuthed) {
                                user?.let { u ->
                                    u.displayName?.takeIf { it.isNotBlank() }
                                        ?: u.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                                        ?: ""
                                } ?: ""
                            } else {
                                ""
                            }
                            SettingsScreen(
                                currentLang = currentLang,
                                userName = realName,
                                email = if (isAuthed) user?.email ?: "" else "",
                                photoUrl = if (isAuthed) user?.photoUrl?.toString() ?: "" else "",
                                currentThemeMode = themeMode,
                                currentUiScale = uiScale,
                                currentOrientation = orientation,
                                isAuthenticated = isAuthed,
                                onLoginClick = { openAuthScreen(AuthMode.LOGIN, null) },
                                onSignUpClick = { openAuthScreen(AuthMode.SIGN_UP, null) },
                                onLanguageChange = { newLang ->
                                    lifecycleScope.launch {
                                        prefsManager.setLanguage(newLang.code)
                                        if (isAuthed && user != null) {
                                            FirebaseRepository.updateUserLanguage(user.uid, newLang.code)
                                        }
                                    }
                                },
                                onThemeModeChange = { newMode ->
                                    lifecycleScope.launch { prefsManager.setThemeMode(newMode) }
                                },
                                onUiScaleChange = { newScale ->
                                    lifecycleScope.launch { prefsManager.setUiScale(newScale) }
                                },
                                onOrientationChange = { newOri ->
                                    lifecycleScope.launch { prefsManager.setOrientation(newOri) }
                                },
                                onLogout = { performSignOut() },
                                onDeleteAccount = { password ->
                                    val authedUser = currentUser ?: return@SettingsScreen
                                    lifecycleScope.launch {
                                        val resId = resources.getIdentifier("default_web_client_id", "string", packageName)
                                        val webClientId = if (resId != 0) getString(resId) else ""
                                        val result = FirebaseRepository.deleteUserAccount(
                                            activity = this@MainActivity,
                                            user = authedUser,
                                            credentialManager = credentialManager,
                                            webClientId = webClientId,
                                            emailPassword = password
                                        )
                                        if (result.isSuccess) {
                                            currentUser = null
                                            isUserVerified = false
                                            verificationPendingEmail = null
                                            hadAuthenticatedSession = false
                                            licenseStatus = "guest"
                                            licensePlan = "guest"
                                            trialDaysRemaining = 0
                                            navController.navigate("home") {
                                                popUpTo(0) { inclusive = true }
                                            }
                                        } else {
                                            val ex = result.exceptionOrNull()
                                            val errorMsg = if (ex is GetCredentialCancellationException) {
                                                Strings.get(currentLang, "reauth_cancelled")
                                            } else {
                                                Strings.get(currentLang, "reauth_failed")
                                            }
                                            android.widget.Toast.makeText(this@MainActivity, errorMsg, android.widget.Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                onNavigateToAbout = { navController.navigate("about") },
                                onNavigateToPaywall = { navigateOrPromptAuth("paywall", Strings.get(currentLang, "manage_subscription")) },
                                onNavigateToDevices = { navigateOrPromptAuth("devices", Strings.get(currentLang, "devices_title")) },
                                onNavigateToProfile = { navController.navigate("profile") },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("about") {
                            AboutScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("help") {
                            AboutScreen(
                                currentLang = currentLang,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable("coming_soon/{toolName}") { backStackEntry ->
                            val toolName = backStackEntry.arguments?.getString("toolName") ?: "Tool"
                            ComingSoonScreen(
                                currentLang = currentLang,
                                toolName = toolName,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    // Centralized Auth Required Prompt Dialog (preserves intended destination for Guest & Expired Sessions)
                    val prompt = authPromptAction
                    if (prompt != null) {
                        AuthRequiredDialog(
                            currentLang = currentLang,
                            actionLabel = prompt.actionLabel,
                            isSessionExpired = sessionExpiredFlag,
                            onLoginClick = { openAuthScreen(AuthMode.LOGIN, prompt) },
                            onSignUpClick = { openAuthScreen(AuthMode.SIGN_UP, prompt) },
                            onDismiss = { authPromptAction = null }
                        )
                    }

                    // Public Feature Discovery Bottom Sheet for Guests
                    val discoverId = discoveryToolId
                    if (discoverId != null) {
                        val info = buildFeatureDiscoveryInfo(discoverId, currentLang)
                        FeatureDiscoverySheet(
                            currentLang = currentLang,
                            info = info,
                            isAuthenticated = isVerifiedAuthenticated,
                            onOpenTool = {
                                discoveryToolId = null
                                val route = AuthGateManager.mapToolIdToRoute(discoverId)
                                navigateOrPromptAuth(route, info.title, AuthGateManager.mapToolIdToOperation(discoverId))
                            },
                            onLoginClick = {
                                val route = AuthGateManager.mapToolIdToRoute(discoverId)
                                val pending = PendingAuthAction(route, info.title, AuthGateManager.mapToolIdToOperation(discoverId))
                                openAuthScreen(AuthMode.LOGIN, pending)
                            },
                            onSignUpClick = {
                                val route = AuthGateManager.mapToolIdToRoute(discoverId)
                                val pending = PendingAuthAction(route, info.title, AuthGateManager.mapToolIdToOperation(discoverId))
                                openAuthScreen(AuthMode.SIGN_UP, pending)
                            },
                            onDismiss = { discoveryToolId = null }
                        )
                    }

                    // Account Security Dialog for Verified Authenticated Users
                    if (showAccountSecurityDialog && isVerifiedAuthenticated && currentUser != null) {
                        val authed = currentUser!!
                        val emailStr = authed.email.orEmpty()
                        val hasPasswordProvider = authed.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
                        val securityDir = if (currentLang.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                        CompositionLocalProvider(LocalLayoutDirection provides securityDir) {
                            AlertDialog(
                                onDismissRequest = { showAccountSecurityDialog = false },
                                containerColor = Color(0xFF131D31),
                                title = {
                                    Text(
                                        text = Strings.get(currentLang, "account_security"),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (emailStr.isNotBlank()) {
                                            Text(
                                                text = "${Strings.get(currentLang, "email_label")}: $emailStr",
                                                color = Color(0xFFCBD5E1),
                                                fontSize = 13.sp
                                            )
                                        }
                                        if (hasPasswordProvider && emailStr.isNotBlank()) {
                                            Button(
                                                onClick = {
                                                    performPasswordReset(emailStr)
                                                    showAccountSecurityDialog = false
                                                    android.widget.Toast.makeText(
                                                        this@MainActivity,
                                                        Strings.get(currentLang, "password_reset_neutral_sent"),
                                                        android.widget.Toast.LENGTH_LONG
                                                    ).show()
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(Strings.get(currentLang, "send_reset_link"), color = Color.White)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                showAccountSecurityDialog = false
                                                navController.navigate("devices")
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(Strings.get(currentLang, "devices_title"), color = Color(0xFF38BDF8))
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                showAccountSecurityDialog = false
                                                navController.navigate("settings")
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(Strings.get(currentLang, "settings"), color = Color.White)
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showAccountSecurityDialog = false }) {
                                        Text(Strings.get(currentLang, "close"), color = Color(0xFF38BDF8))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
