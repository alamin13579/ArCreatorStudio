package com.alaminitbd.onecreatorsoft.auth

import com.alaminitbd.onecreatorsoft.i18n.AppLanguage
import com.alaminitbd.onecreatorsoft.i18n.Strings
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser

object AuthEmailValidator {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_-]+(?:\\.[A-Za-z0-9+_-]+)*@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$")

    fun normalize(email: String): String = email.trim()

    fun isValidEmail(email: String): Boolean {
        val clean = normalize(email)
        if (clean.isEmpty() || clean.length > 254) return false
        return EMAIL_REGEX.matches(clean)
    }
}

class EmailVerificationCooldownTracker(
    private val cooldownMillis: Long = DEFAULT_COOLDOWN_MILLIS,
    private val timeProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val lastSentByEmail = mutableMapOf<String, Long>()
    private var globalLastSentMs: Long = 0L

    private fun keyFor(email: String?): String = email?.trim()?.lowercase().orEmpty()

    @Synchronized
    fun canSend(email: String? = null): Boolean = remainingSeconds(email) == 0

    @Synchronized
    fun remainingMillis(email: String? = null): Long {
        val key = keyFor(email)
        val lastSent = if (key.isNotEmpty()) lastSentByEmail[key] ?: globalLastSentMs else globalLastSentMs
        if (lastSent <= 0L) return 0L
        val elapsed = (timeProvider() - lastSent).coerceAtLeast(0L)
        return (cooldownMillis - elapsed).coerceAtLeast(0L)
    }

    @Synchronized
    fun remainingSeconds(email: String? = null): Int {
        val remMs = remainingMillis(email)
        if (remMs <= 0L) return 0
        return ((remMs + 999L) / 1000L).toInt()
    }

    @Synchronized
    fun recordSent(email: String? = null) {
        val now = timeProvider()
        globalLastSentMs = now
        val key = keyFor(email)
        if (key.isNotEmpty()) {
            lastSentByEmail[key] = now
        }
    }

    @Synchronized
    fun reset() {
        lastSentByEmail.clear()
        globalLastSentMs = 0L
    }

    companion object {
        const val DEFAULT_COOLDOWN_MILLIS: Long = 60_000L
        const val DEFAULT_COOLDOWN_SECONDS: Int = 60
    }
}

enum class AuthFlowErrorKind {
    EMPTY_FIELDS,
    INVALID_EMAIL,
    WEAK_PASSWORD,
    INVALID_CREDENTIALS,
    EMAIL_ALREADY_IN_USE,
    EMAIL_NOT_VERIFIED,
    ACCOUNT_BLOCKED,
    NETWORK_ERROR,
    RATE_LIMITED,
    USER_NOT_FOUND_SAFE,
    AUTH_NOT_INITIALIZED,
    UNKNOWN
}

sealed class EmailSignInResult {
    data class Verified(val user: FirebaseUser) : EmailSignInResult()
    data class VerificationRequired(val user: FirebaseUser, val email: String) : EmailSignInResult()
}

sealed class EmailRegisterResult {
    data class VerificationSent(val user: FirebaseUser, val email: String) : EmailRegisterResult()
    data class CreatedVerificationSendFailed(
        val user: FirebaseUser,
        val email: String,
        val cause: Throwable
    ) : EmailRegisterResult()
}

sealed class PasswordResetResult {
    data object NeutralSent : PasswordResetResult()
    data class Failure(val errorKind: AuthFlowErrorKind, val cause: Throwable? = null) : PasswordResetResult()
}

class EmailNotVerifiedException(
    message: String = "Email verification required before accessing account features."
) : SecurityException(message)

class InvalidEmailFormatException(
    message: String = "Please enter a valid email address."
) : IllegalArgumentException(message)

object AuthErrorClassifier {
    fun classifyFirebaseError(error: Throwable?): AuthFlowErrorKind {
        if (error == null) return AuthFlowErrorKind.UNKNOWN
        if (error is InvalidEmailFormatException) return AuthFlowErrorKind.INVALID_EMAIL
        if (error is EmailNotVerifiedException) return AuthFlowErrorKind.EMAIL_NOT_VERIFIED
        if (error is FirebaseTooManyRequestsException) return AuthFlowErrorKind.RATE_LIMITED
        if (error is FirebaseNetworkException) return AuthFlowErrorKind.NETWORK_ERROR
        if (error is FirebaseAuthWeakPasswordException) return AuthFlowErrorKind.WEAK_PASSWORD
        if (error is FirebaseAuthUserCollisionException) return AuthFlowErrorKind.EMAIL_ALREADY_IN_USE
        if (error is FirebaseAuthInvalidUserException) return AuthFlowErrorKind.USER_NOT_FOUND_SAFE
        if (error is FirebaseAuthInvalidCredentialsException) {
            return if (error.errorCode == "ERROR_INVALID_EMAIL") {
                AuthFlowErrorKind.INVALID_EMAIL
            } else {
                AuthFlowErrorKind.INVALID_CREDENTIALS
            }
        }
        if (error is FirebaseAuthException) {
            return when (error.errorCode) {
                "ERROR_INVALID_EMAIL" -> AuthFlowErrorKind.INVALID_EMAIL
                "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" -> AuthFlowErrorKind.INVALID_CREDENTIALS
                "ERROR_USER_NOT_FOUND" -> AuthFlowErrorKind.USER_NOT_FOUND_SAFE
                "ERROR_USER_DISABLED" -> AuthFlowErrorKind.ACCOUNT_BLOCKED
                "ERROR_EMAIL_ALREADY_IN_USE" -> AuthFlowErrorKind.EMAIL_ALREADY_IN_USE
                "ERROR_WEAK_PASSWORD" -> AuthFlowErrorKind.WEAK_PASSWORD
                "ERROR_TOO_MANY_REQUESTS" -> AuthFlowErrorKind.RATE_LIMITED
                "ERROR_NETWORK_REQUEST_FAILED" -> AuthFlowErrorKind.NETWORK_ERROR
                else -> AuthFlowErrorKind.UNKNOWN
            }
        }
        val msg = error.message.orEmpty().lowercase()
        return when {
            "too many" in msg || "quota" in msg || "rate" in msg -> AuthFlowErrorKind.RATE_LIMITED
            "network" in msg || "timeout" in msg || "unable to resolve host" in msg -> AuthFlowErrorKind.NETWORK_ERROR
            "not initialized" in msg -> AuthFlowErrorKind.AUTH_NOT_INITIALIZED
            else -> AuthFlowErrorKind.UNKNOWN
        }
    }

    fun localize(lang: AppLanguage, kind: AuthFlowErrorKind, isPasswordReset: Boolean = false): String {
        return when (kind) {
            AuthFlowErrorKind.EMPTY_FIELDS -> Strings.get(lang, "fill_all_fields")
            AuthFlowErrorKind.INVALID_EMAIL -> Strings.get(lang, "invalid_email_format")
            AuthFlowErrorKind.WEAK_PASSWORD -> Strings.get(lang, "weak_password")
            AuthFlowErrorKind.INVALID_CREDENTIALS -> Strings.get(lang, "invalid_credentials")
            AuthFlowErrorKind.USER_NOT_FOUND_SAFE -> if (isPasswordReset) {
                Strings.get(lang, "password_reset_neutral_sent")
            } else {
                Strings.get(lang, "invalid_credentials")
            }
            AuthFlowErrorKind.EMAIL_ALREADY_IN_USE -> Strings.get(lang, "email_already_in_use")
            AuthFlowErrorKind.EMAIL_NOT_VERIFIED -> Strings.get(lang, "email_verification_required")
            AuthFlowErrorKind.ACCOUNT_BLOCKED -> Strings.get(lang, "account_blocked")
            AuthFlowErrorKind.NETWORK_ERROR -> Strings.get(lang, "network_error_retry")
            AuthFlowErrorKind.RATE_LIMITED -> Strings.get(lang, "rate_limit_error")
            AuthFlowErrorKind.AUTH_NOT_INITIALIZED -> Strings.get(lang, "sign_in_error")
            AuthFlowErrorKind.UNKNOWN -> if (isPasswordReset) {
                Strings.get(lang, "password_reset_failed")
            } else {
                Strings.get(lang, "sign_in_error")
            }
        }
    }
}
