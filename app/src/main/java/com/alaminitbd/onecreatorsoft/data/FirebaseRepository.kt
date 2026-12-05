package com.alaminitbd.onecreatorsoft.data

import android.app.Activity
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.alaminitbd.onecreatorsoft.auth.AuthEmailValidator
import com.alaminitbd.onecreatorsoft.auth.AuthErrorClassifier
import com.alaminitbd.onecreatorsoft.auth.AuthFlowErrorKind
import com.alaminitbd.onecreatorsoft.auth.EmailNotVerifiedException
import com.alaminitbd.onecreatorsoft.auth.EmailRegisterResult
import com.alaminitbd.onecreatorsoft.auth.EmailSignInResult
import com.alaminitbd.onecreatorsoft.auth.InvalidEmailFormatException
import com.alaminitbd.onecreatorsoft.auth.PasswordResetResult
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.Date

object FirebaseRepository {
    private const val TAG = "FirebaseRepository"

    @Volatile
    private var serverTimeOffsetMs: Long = 0L

    @Volatile
    private var isOffsetListenerRegistered: Boolean = false

    val auth: FirebaseAuth?
        get() = try {
            FirebaseAuth.getInstance()
        } catch (e: Throwable) {
            Log.e(TAG, "FirebaseAuth not available", e)
            null
        }

    val firestore: FirebaseFirestore?
        get() = try {
            FirebaseFirestore.getInstance()
        } catch (e: Throwable) {
            Log.e(TAG, "FirebaseFirestore not available", e)
            null
        }

    /**
     * Requirement 4: Uses firebase_url from google-services.json (options.databaseUrl).
     * If options.databaseUrl is blank, logs a clear error and returns null (no hardcoded fallback URL).
     */
    val rtdb: FirebaseDatabase?
        get() = try {
            val app = FirebaseApp.getInstance()
            val url = app.options.databaseUrl
            if (!url.isNullOrBlank()) {
                val db = FirebaseDatabase.getInstance(url)
                ensureServerTimeOffsetListener(db)
                db
            } else {
                Log.e(TAG, "Realtime Database URL is missing or blank in google-services.json (options.databaseUrl is empty). Online presence and RTDB features are disabled.")
                null
            }
        } catch (e: Throwable) {
            Log.e(TAG, "FirebaseDatabase not available", e)
            null
        }

    fun isDatabaseConfigured(): Boolean {
        return try {
            !FirebaseApp.getInstance().options.databaseUrl.isNullOrBlank()
        } catch (e: Throwable) {
            false
        }
    }

    /**
     * Requirement 3: Observe RTDB '.info/serverTimeOffset' to compute real server time
     */
    private fun ensureServerTimeOffsetListener(database: FirebaseDatabase) {
        if (isOffsetListenerRegistered) return
        try {
            database.getReference(".info/serverTimeOffset").addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val offset = snapshot.getValue(Long::class.java) ?: 0L
                    serverTimeOffsetMs = offset
                    isOffsetListenerRegistered = true
                }
                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "serverTimeOffset listener cancelled: ${error.message}")
                }
            })
        } catch (e: Throwable) {
            Log.w(TAG, "Could not register .info/serverTimeOffset listener", e)
        }
    }

    /**
     * Requirement 3: Compute current server time using RTDB '.info/serverTimeOffset'
     */
    fun getCurrentServerTime(): Long {
        rtdb // triggers ensureServerTimeOffsetListener if not yet registered
        return System.currentTimeMillis() + serverTimeOffsetMs
    }

    data class UserAccountState(
        val uid: String,
        val role: String,
        val isBlocked: Boolean
    )

    class AccountBlockedException(message: String = "ACCOUNT_BLOCKED") : Exception(message)

    fun isUserVerified(user: FirebaseUser?): Boolean = user?.isEmailVerified == true

    internal fun hasVerifiedOwnerAccess(
        currentUid: String?,
        isEmailVerified: Boolean,
        targetUid: String? = null
    ): Boolean {
        if (currentUid.isNullOrBlank() || !isEmailVerified) return false
        return targetUid == null || (targetUid.isNotBlank() && currentUid == targetUid)
    }

    private suspend fun refreshVerifiedToken(user: FirebaseUser) {
        if (!user.isEmailVerified) return
        try {
            user.getIdToken(true).await()
        } catch (e: Exception) {
            Log.w(TAG, "Non-fatal getIdToken(true) refresh warning", e)
        }
    }

    suspend fun signInWithEmail(email: String, pass: String): Result<EmailSignInResult> {
        val cleanEmail = AuthEmailValidator.normalize(email)
        if (!AuthEmailValidator.isValidEmail(cleanEmail)) {
            return Result.failure(InvalidEmailFormatException())
        }
        if (pass.isBlank()) {
            return Result.failure(IllegalArgumentException("Password is required."))
        }
        val authInstance = auth ?: return Result.failure(IllegalStateException("FirebaseAuth not initialized"))
        return try {
            val res = authInstance.signInWithEmailAndPassword(cleanEmail, pass).await()
            val u = res.user ?: throw IllegalStateException("User is null after sign in")
            try {
                u.reload().await()
            } catch (e: FirebaseAuthInvalidUserException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Non-fatal user.reload() warning during signInWithEmail", e)
            }
            if (u.isEmailVerified) {
                refreshVerifiedToken(u)
                Result.success(EmailSignInResult.Verified(u))
            } else {
                Result.success(
                    EmailSignInResult.VerificationRequired(
                        user = u,
                        email = u.email ?: cleanEmail
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "signInWithEmail failed", e)
            Result.failure(e)
        }
    }

    suspend fun registerWithEmail(email: String, pass: String, displayName: String): Result<EmailRegisterResult> {
        val cleanEmail = AuthEmailValidator.normalize(email)
        if (!AuthEmailValidator.isValidEmail(cleanEmail)) {
            return Result.failure(InvalidEmailFormatException())
        }
        val authInstance = auth ?: return Result.failure(IllegalStateException("FirebaseAuth not initialized"))
        return try {
            val res = authInstance.createUserWithEmailAndPassword(cleanEmail, pass).await()
            val u = res.user ?: throw IllegalStateException("User is null after registration")
            if (displayName.isNotBlank()) {
                val updateReq = com.google.firebase.auth.userProfileChangeRequest {
                    this.displayName = displayName.trim()
                }
                u.updateProfile(updateReq).await()
            }
            val registeredEmail = u.email ?: cleanEmail
            try {
                u.sendEmailVerification().await()
                Result.success(EmailRegisterResult.VerificationSent(user = u, email = registeredEmail))
            } catch (e: Exception) {
                Log.w(TAG, "Created user but sendEmailVerification failed", e)
                Result.success(
                    EmailRegisterResult.CreatedVerificationSendFailed(
                        user = u,
                        email = registeredEmail,
                        cause = e
                    )
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "registerWithEmail failed", e)
            Result.failure(e)
        }
    }

    /**
     * Reloads current FirebaseUser verification state from server.
     * Returns true if email is now verified, false if still unverified.
     */
    suspend fun refreshUserVerification(user: FirebaseUser? = auth?.currentUser): Result<Boolean> {
        val target = user ?: return Result.failure(IllegalStateException("No signed-in user"))
        return try {
            target.reload().await()
            if (target.isEmailVerified) {
                refreshVerifiedToken(target)
            }
            Result.success(target.isEmailVerified)
        } catch (e: Exception) {
            Log.e(TAG, "refreshUserVerification failed", e)
            Result.failure(e)
        }
    }

    /**
     * Reloads verification status first; if already verified returns Result.success(true),
     * otherwise dispatches verification email and returns Result.success(false).
     */
    suspend fun resendVerificationEmail(user: FirebaseUser? = auth?.currentUser): Result<Boolean> {
        val target = user ?: return Result.failure(IllegalStateException("No signed-in user"))
        return try {
            try {
                target.reload().await()
            } catch (e: FirebaseAuthInvalidUserException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Non-fatal reload warning before resendVerificationEmail", e)
            }
            if (target.isEmailVerified) {
                refreshVerifiedToken(target)
                return Result.success(true)
            }
            target.sendEmailVerification().await()
            Result.success(false)
        } catch (e: Exception) {
            Log.e(TAG, "resendVerificationEmail failed", e)
            Result.failure(e)
        }
    }

    /**
     * Password recovery with strict email validation and non-enumeration safety:
     * FirebaseAuthInvalidUserException maps to NeutralSent so callers never reveal account existence.
     */
    suspend fun requestPasswordReset(email: String): PasswordResetResult {
        val cleanEmail = AuthEmailValidator.normalize(email)
        if (!AuthEmailValidator.isValidEmail(cleanEmail)) {
            return PasswordResetResult.Failure(
                errorKind = AuthFlowErrorKind.INVALID_EMAIL,
                cause = InvalidEmailFormatException()
            )
        }
        val authInstance = auth ?: return PasswordResetResult.Failure(
            errorKind = AuthFlowErrorKind.AUTH_NOT_INITIALIZED,
            cause = IllegalStateException("FirebaseAuth not initialized")
        )
        return try {
            authInstance.sendPasswordResetEmail(cleanEmail).await()
            PasswordResetResult.NeutralSent
        } catch (_: FirebaseAuthInvalidUserException) {
            // Do not leak whether an email address is registered
            PasswordResetResult.NeutralSent
        } catch (e: Exception) {
            val kind = AuthErrorClassifier.classifyFirebaseError(e)
            if (kind == AuthFlowErrorKind.USER_NOT_FOUND_SAFE) {
                PasswordResetResult.NeutralSent
            } else {
                Log.e(TAG, "requestPasswordReset failed: $kind", e)
                PasswordResetResult.Failure(kind, e)
            }
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return when (val outcome = requestPasswordReset(email)) {
            is PasswordResetResult.NeutralSent -> Result.success(Unit)
            is PasswordResetResult.Failure -> Result.failure(
                outcome.cause ?: IllegalStateException("Password reset failed: ${outcome.errorKind}")
            )
        }
    }

    /**
     * Requirement 5: Save user's selected language in users/{uid}.language instead of hardcoding 'bn'.
     * Requirement: Idempotent initialization. Check if user is blocked. Return Result<UserAccountState>.
     * Never initializes trial/user/device records for unverified accounts.
     */
    suspend fun initializeUserAndLicense(
        uid: String,
        name: String,
        email: String,
        photoUrl: String,
        deviceId: String,
        model: String,
        language: String
    ): Result<UserAccountState> {
        val current = auth?.currentUser
        if (current == null || current.uid != uid || !current.isEmailVerified) {
            Log.w(TAG, "Refusing user/license initialization for unverified or mismatched user: $uid")
            return Result.failure(EmailNotVerifiedException())
        }
        val db = firestore ?: return Result.failure(IllegalStateException("Firestore not initialized"))
        return try {
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val safeLang = if (language.isNotBlank()) language else "bn"

            val isBlocked = userSnap.getBoolean("blocked") ?: false
            val role = userSnap.getString("role") ?: "user"

            if (isBlocked) {
                Log.w(TAG, "Account is blocked for uid: $uid")
                return Result.failure(AccountBlockedException("Account is suspended or blocked."))
            }

            if (!userSnap.exists()) {
                val userDoc = mapOf(
                    "uid" to uid,
                    "name" to name,
                    "email" to email,
                    "photoUrl" to photoUrl,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "lastLogin" to FieldValue.serverTimestamp(),
                    "language" to safeLang,
                    "role" to "user",
                    "blocked" to false
                )
                userRef.set(userDoc).await()
            } else {
                userRef.update(
                    mapOf(
                        "lastLogin" to FieldValue.serverTimestamp(),
                        "language" to safeLang
                    )
                ).await()
            }

            // Create initial trial license if missing (strictly plan, status, source, and trialStart)
            val licenseRef = db.collection("licenses").document(uid)
            val licenseSnap = licenseRef.get().await()
            if (!licenseSnap.exists()) {
                val licenseDoc = mapOf(
                    "plan" to "trial",
                    "status" to "trial",
                    "source" to "trial",
                    "trialStart" to FieldValue.serverTimestamp()
                )
                licenseRef.set(licenseDoc).await()
            }

            val deviceDocId = "${uid}_$deviceId"
            val deviceRef = db.collection("devices").document(deviceDocId)
            val deviceMap = mapOf(
                "deviceId" to deviceId,
                "uid" to uid,
                "model" to model,
                "osVersion" to android.os.Build.VERSION.RELEASE,
                "firstSeen" to FieldValue.serverTimestamp(),
                "lastSeen" to FieldValue.serverTimestamp()
            )
            deviceRef.set(deviceMap).await()

            Result.success(UserAccountState(uid = uid, role = role, isBlocked = false))
        } catch (e: AccountBlockedException) {
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize user and license", e)
            Result.failure(e)
        }
    }

    /**
     * Requirement 5: Updates users/{uid}.language when language preference changes
     */
    suspend fun updateUserLanguage(uid: String, language: String) {
        val user = auth?.currentUser
        if (!hasVerifiedOwnerAccess(user?.uid, user?.isEmailVerified == true, uid)) return
        val db = firestore ?: return
        try {
            db.collection("users").document(uid).update("language", language).await()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update language in users/$uid", e)
        }
    }

    /**
     * Requirement 3: Trial/license expiry checks must use server time (computed with RTDB .info/serverTimeOffset)
     * and compare against trialStart.
     */
    suspend fun getLicense(uid: String): LicenseInfo? {
        val user = auth?.currentUser
        if (!hasVerifiedOwnerAccess(user?.uid, user?.isEmailVerified == true, uid)) return null
        val db = firestore ?: return null
        return try {
            val doc = db.collection("licenses").document(uid).get().await()
            if (doc.exists()) {
                val plan = doc.getString("plan") ?: "trial"
                val rawStatus = doc.getString("status") ?: "trial"

                val trialStartMillis = when (val ts = doc.get("trialStart")) {
                    is Timestamp -> ts.toDate().time
                    is Number -> ts.toLong()
                    else -> doc.getTimestamp("trialStart")?.toDate()?.time ?: getCurrentServerTime()
                }

                // 7-day trial expiry calculated from trialStart
                val trialExpiresAt = trialStartMillis + 7L * 24 * 3600 * 1000
                val currentServerTime = getCurrentServerTime()

                // Expiry comparison strictly using server time against trialStart
                val effectiveStatus = if (plan == "trial") {
                    if (currentServerTime >= trialExpiresAt) "expired" else "trial"
                } else {
                    rawStatus
                }

                val storedExpires = when (val exp = doc.get("expiresAt")) {
                    is Timestamp -> exp.toDate().time
                    is Number -> exp.toLong()
                    else -> trialExpiresAt
                }

                LicenseInfo(
                    plan = plan,
                    status = effectiveStatus,
                    trialStart = trialStartMillis,
                    expiresAt = if (plan == "trial") trialExpiresAt else storedExpires,
                    source = doc.getString("source") ?: "trial",
                    lastVerifiedAt = currentServerTime
                )
            } else null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get license", e)
            null
        }
    }

    fun getTrialDaysRemaining(trialStartMillis: Long): Int {
        val currentServerTime = getCurrentServerTime()
        val trialExpiresAt = trialStartMillis + 7L * 24 * 3600 * 1000
        val millisLeft = trialExpiresAt - currentServerTime
        if (millisLeft <= 0) return 0
        return ((millisLeft + 86400000L - 1L) / 86400000L).toInt().coerceIn(0, 7)
    }

    suspend fun getUserDevices(uid: String): List<DeviceRecord> {
        val user = auth?.currentUser
        if (!hasVerifiedOwnerAccess(user?.uid, user?.isEmailVerified == true, uid)) return emptyList()
        val db = firestore ?: return emptyList()
        return try {
            val query = db.collection("devices").whereEqualTo("uid", uid).get().await()
            query.documents.map { doc ->
                DeviceRecord(
                    deviceId = doc.getString("deviceId") ?: "",
                    uid = doc.getString("uid") ?: "",
                    model = doc.getString("model") ?: "Unknown",
                    osVersion = doc.getString("osVersion") ?: "",
                    firstSeen = doc.getLong("firstSeen") ?: System.currentTimeMillis(),
                    lastSeen = doc.getLong("lastSeen") ?: System.currentTimeMillis()
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get user devices", e)
            emptyList()
        }
    }

    suspend fun removeDevice(deviceId: String, uid: String) {
        val user = auth?.currentUser
        if (deviceId.isBlank() || !hasVerifiedOwnerAccess(user?.uid, user?.isEmailVerified == true, uid)) return
        val db = firestore ?: return
        try {
            db.collection("devices").document("${uid}_$deviceId").delete().await()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to remove device", e)
        }
    }

    suspend fun getAnnouncements(langCode: String? = null): List<Announcement> {
        val user = auth?.currentUser
        if (!hasVerifiedOwnerAccess(user?.uid, user?.isEmailVerified == true)) return emptyList()
        val db = firestore ?: return emptyList()
        return try {
            val snapshot = db.collection("announcements").get().await()
            val parsed = snapshot.documents.mapNotNull { doc ->
                val title = doc.getString("title")?.trim().orEmpty()
                val body = doc.getString("body")?.trim().orEmpty()
                if (title.isEmpty() && body.isEmpty()) return@mapNotNull null
                val createdAt = when (val rawTs = doc.get("createdAt")) {
                    is Timestamp -> rawTs.toDate().time
                    is Number -> rawTs.toLong()
                    else -> 0L
                }
                Announcement(
                    id = doc.id,
                    title = title,
                    body = body,
                    lang = doc.getString("lang")?.trim()?.ifBlank { "all" } ?: "all",
                    createdAt = createdAt
                )
            }
            filterAnnouncementsForLanguage(parsed, langCode)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load announcements", e)
            emptyList()
        }
    }

    fun filterAnnouncementsForLanguage(
        announcements: List<Announcement>,
        langCode: String?
    ): List<Announcement> {
        return announcements
            .filter { item ->
                item.title.isNotBlank() || item.body.isNotBlank()
            }
            .filter { item ->
                langCode.isNullOrBlank() ||
                    item.lang.equals("all", ignoreCase = true) ||
                    item.lang.equals(langCode, ignoreCase = true) ||
                    item.lang.equals("en", ignoreCase = true)
            }
            .sortedByDescending { it.createdAt }
    }

    fun setRealtimePresence(uid: String, online: Boolean) {
        val user = auth?.currentUser
        if (!hasVerifiedOwnerAccess(user?.uid, user?.isEmailVerified == true, uid)) return
        try {
            val db = rtdb ?: return
            val presenceRef = db.getReference("presence").child(uid)
            if (online) {
                presenceRef.setValue(true)
                presenceRef.onDisconnect().removeValue()
            } else {
                presenceRef.removeValue()
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to set RTDB presence", e)
        }
    }

    suspend fun getRealtimeOnlineCount(): Int {
        val user = auth?.currentUser
        if (!hasVerifiedOwnerAccess(user?.uid, user?.isEmailVerified == true)) return -1
        return try {
            val db = rtdb ?: return -1
            val snapshot = db.getReference("presence").get().await()
            snapshot.childrenCount.toInt()
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to get RTDB presence count", e)
            -1
        }
    }

    /**
     * Requirement 1:
     * Delete Account order:
     * 1. Re-authenticate with Google FIRST.
     * 2. ONLY if that succeeds:
     *    - delete /presence/{uid} in Realtime Database,
     *    - delete Firestore docs (users/{uid}, licenses/{uid}, devices/{uid}_{deviceId}),
     *    - delete the Firebase Auth user,
     *    - clear Credential Manager state.
     * 3. If re-auth fails or is cancelled, delete NOTHING and return Result.failure.
     */
    /**
     * Task 4: Support appropriate re-authentication for both Google and Email/Password accounts.
     * Never delete Firestore records before successful re-authentication.
     * Ensure partial deletion failures are recoverable and do not falsely report complete account deletion.
     * Passwords are used strictly for in-memory AuthCredential reauthentication and never logged.
     */
    suspend fun deleteUserAccount(
        activity: Activity,
        user: FirebaseUser,
        credentialManager: CredentialManager,
        webClientId: String,
        emailPassword: String? = null
    ): Result<Unit> {
        val uid = user.uid
        val providers = user.providerData.map { it.providerId }
        val isPasswordProvider = providers.contains(com.google.firebase.auth.EmailAuthProvider.PROVIDER_ID)
        val isGoogleProvider = providers.contains(com.google.firebase.auth.GoogleAuthProvider.PROVIDER_ID)

        // 1. RE-AUTHENTICATE FIRST ACCORDING TO PROVIDER
        try {
            if (isPasswordProvider && !emailPassword.isNullOrBlank()) {
                val email = user.email ?: throw IllegalStateException("User email is missing for re-authentication.")
                val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(email, emailPassword)
                user.reauthenticate(credential).await()
            } else if (isGoogleProvider || isPasswordProvider.not()) {
                if (webClientId.isBlank()) {
                    val err = IllegalStateException("Web client ID is missing; cannot re-authenticate with Google.")
                    Log.e(TAG, "Re-authentication failed: missing web client ID", err)
                    return Result.failure(err)
                }

                val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId).build()
                val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
                val credResult = credentialManager.getCredential(activity, request)
                val credential = credResult.credential

                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCred = GoogleAuthProvider.getCredential(idToken, null)
                    user.reauthenticate(authCred).await()
                } else {
                    val err = IllegalStateException("Unsupported credential type during re-authentication.")
                    Log.e(TAG, "Re-authentication failed", err)
                    return Result.failure(err)
                }
            } else {
                return Result.failure(IllegalStateException("Password is required for Email account re-authentication."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "User cancelled re-authentication. Deleting nothing.", e)
            return Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Re-authentication failed. Deleting nothing.", e)
            return Result.failure(e)
        }

        // 2. ONLY IF RE-AUTH SUCCEEDED:
        val deletionErrors = mutableListOf<String>()

        // 2a. Delete /presence/{uid} in Realtime Database (best-effort, presence will expire on disconnect)
        try {
            rtdb?.getReference("presence")?.child(uid)?.removeValue()?.await()
        } catch (e: Exception) {
            Log.w(TAG, "Non-fatal error removing RTDB presence during deletion", e)
        }

        // 2b. Delete Firestore documents (users, licenses, devices)
        val db = firestore
        if (db != null) {
            try {
                db.collection("users").document(uid).delete().await()
            } catch (e: Exception) {
                Log.e(TAG, "Error deleting users doc", e)
                deletionErrors.add("users: ${e.localizedMessage}")
            }
            try {
                db.collection("licenses").document(uid).delete().await()
            } catch (e: Exception) {
                Log.e(TAG, "Error deleting licenses doc", e)
                deletionErrors.add("licenses: ${e.localizedMessage}")
            }
            try {
                val devicesSnap = db.collection("devices").whereEqualTo("uid", uid).get().await()
                for (doc in devicesSnap.documents) {
                    try {
                        doc.reference.delete().await()
                    } catch (e: Exception) {
                        Log.e(TAG, "Error deleting device doc: ${doc.id}", e)
                        deletionErrors.add("device(${doc.id}): ${e.localizedMessage}")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error querying user device docs for deletion", e)
                deletionErrors.add("devices_query: ${e.localizedMessage}")
            }
        }

        // If Firestore deletion failed, do not delete the Auth account yet so the user can re-try cleanup
        if (deletionErrors.isNotEmpty()) {
            val combinedError = IllegalStateException("Partial deletion failure in Firestore: ${deletionErrors.joinToString("; ")}. Auth account retained for retry.")
            Log.e(TAG, "Aborting Auth account deletion due to Firestore cleanup failures", combinedError)
            return Result.failure(combinedError)
        }

        // 2c. Delete Firebase Auth user ONLY after Firestore docs are cleanly deleted
        try {
            user.delete().await()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete Firebase Auth user after Firestore deletion", e)
            return Result.failure(e)
        }

        // 2d. Clear Credential Manager state
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to clear credential state", e)
        }

        return Result.success(Unit)
    }
}
