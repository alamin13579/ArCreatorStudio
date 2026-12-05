package com.alaminitbd.onecreatorsoft.services

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import android.widget.Toast

object NetworkService {
    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

object ClipboardService {
    fun copyText(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("OneCreatorSoft", text)
        clipboard.setPrimaryClip(clip)
    }
}

object ExternalIntentService {
    private const val TAG = "ExternalIntentService"

    fun buildSafeUrlIntent(url: String, requireNewTask: Boolean): Intent? {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null
        val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https" && scheme != "mailto") return null
        return Intent(Intent.ACTION_VIEW, parsed).apply {
            if (requireNewTask) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun openUrl(
        context: Context,
        url: String,
        fallbackMessage: String = "No compatible app found to open this link."
    ): Result<Unit> {
        val intent = buildSafeUrlIntent(url, requireNewTask = context !is Activity)
        if (intent == null) {
            showSafeToast(context, fallbackMessage)
            return Result.failure(IllegalArgumentException("Invalid or unsupported URL: $url"))
        }
        return launchIntent(context, intent, fallbackMessage)
    }

    fun launchIntent(
        context: Context,
        intent: Intent,
        fallbackMessage: String = "No compatible app found to handle this action."
    ): Result<Unit> {
        return try {
            if (context !is Activity) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch external intent: ${intent.action}", e)
            showSafeToast(context, fallbackMessage)
            Result.failure(e)
        }
    }

    fun shareChooser(
        context: Context,
        intent: Intent,
        chooserTitle: String,
        fallbackMessage: String = "No compatible sharing app found."
    ): Result<Unit> {
        val chooser = Intent.createChooser(intent, chooserTitle)
        return launchIntent(context, chooser, fallbackMessage)
    }

    private fun showSafeToast(context: Context, message: String) {
        if (message.isBlank()) return
        try {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
            // Ignore Toast failures in headless test contexts
        }
    }
}

object BillingService {
    /**
     * Fail closed until a real Play Billing client, verified product catalogue,
     * and trusted purchase-entitlement verification are configured.
     *
     * This deliberately never reports a successful purchase or grants access.
     */
    fun subscribe(context: Context, planId: String, onResult: (String) -> Unit) {
        onResult("Purchases are temporarily unavailable. No payment or subscription was started.")
    }
}

