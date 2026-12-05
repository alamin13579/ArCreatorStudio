package com.alaminitbd.onecreatorsoft.audio.mastering

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File

sealed class ShareIntentResult {
    data class Ready(
        val chooserIntent: Intent,
        val shareIntent: Intent,
        val grantedUri: Uri
    ) : ShareIntentResult()

    data class Invalid(val reason: String) : ShareIntentResult()
}

/**
 * Safe Android Share & Open-With helper using FileProvider (${applicationId}.fileprovider)
 * for internal app files and verified read-permission grants for SAF/MediaStore content URIs.
 */
object AudioShareManager {

    private const val TAG = "AudioShareManager"

    fun authorityFor(context: Context): String = "${context.packageName}.fileprovider"

    fun buildShareIntent(
        context: Context,
        uriString: String,
        mimeType: String,
        subjectTitle: String,
        chooserTitle: String
    ): ShareIntentResult {
        val resolvedUri = resolveReadableShareUri(context, uriString)
            ?: return ShareIntentResult.Invalid("Exported file does not exist or is unreadable")

        val safeMime = mimeType.ifBlank { "audio/*" }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = safeMime
            putExtra(Intent.EXTRA_STREAM, resolvedUri)
            putExtra(Intent.EXTRA_SUBJECT, subjectTitle)
            putExtra(Intent.EXTRA_TITLE, subjectTitle)
            clipData = ClipData.newRawUri(subjectTitle, resolvedUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return ShareIntentResult.Ready(
            chooserIntent = chooser,
            shareIntent = sendIntent,
            grantedUri = resolvedUri
        )
    }

    fun buildOpenAudioIntent(
        context: Context,
        uriString: String,
        mimeType: String
    ): ShareIntentResult {
        val resolvedUri = resolveReadableShareUri(context, uriString)
            ?: return ShareIntentResult.Invalid("Exported file does not exist or is unreadable")

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(resolvedUri, mimeType.ifBlank { "audio/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return ShareIntentResult.Ready(
            chooserIntent = Intent.createChooser(viewIntent, null),
            shareIntent = viewIntent,
            grantedUri = resolvedUri
        )
    }

    fun launchShare(
        context: Context,
        uriString: String,
        mimeType: String,
        subjectTitle: String,
        chooserTitle: String
    ): ShareIntentResult {
        val result = buildShareIntent(context, uriString, mimeType, subjectTitle, chooserTitle)
        if (result is ShareIntentResult.Ready) {
            try {
                if (context !is android.app.Activity) {
                    result.chooserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(result.chooserIntent)
            } catch (t: Throwable) {
                Log.e(TAG, "Unable to open Android share chooser", t)
                return ShareIntentResult.Invalid(t.message ?: "No compatible sharing app found")
            }
        }
        return result
    }

    fun launchOpenWith(
        context: Context,
        uriString: String,
        mimeType: String
    ): ShareIntentResult {
        val result = buildOpenAudioIntent(context, uriString, mimeType)
        if (result is ShareIntentResult.Ready) {
            try {
                if (context !is android.app.Activity) {
                    result.chooserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(result.chooserIntent)
            } catch (t: Throwable) {
                Log.e(TAG, "Unable to open media in external app", t)
                return ShareIntentResult.Invalid(t.message ?: "No external media viewer found")
            }
        }
        return result
    }

    fun resolveReadableShareUri(context: Context, uriString: String): Uri? {
        if (uriString.isBlank()) return null
        return try {
            val parsed = Uri.parse(uriString)
            when (parsed.scheme) {
                null, "", "file" -> {
                    val path = parsed.path ?: uriString
                    val file = File(path)
                    if (!file.exists() || !file.isFile || file.length() <= 0L) return null
                    val authority = authorityFor(context)
                    try {
                        FileProvider.getUriForFile(context, authority, file)
                    } catch (_: IllegalArgumentException) {
                        clearStaleFileProviderCache(authority)
                        FileProvider.getUriForFile(context, authority, file)
                    }
                }
                "content" -> {
                    val canOpen = try {
                        context.contentResolver.openAssetFileDescriptor(parsed, "r")?.use { afd ->
                            afd.length != 0L
                        } ?: false
                    } catch (_: Throwable) {
                        false
                    }
                    if (canOpen) parsed else null
                }
                else -> null
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed resolving share URI for $uriString: ${t.message}")
            null
        }
    }

    private fun clearStaleFileProviderCache(authority: String) {
        runCatching {
            val cacheField = FileProvider::class.java.getDeclaredField("sCache")
            cacheField.isAccessible = true
            val cache = cacheField.get(null) as? MutableMap<*, *>
            cache?.remove(authority)
        }
    }
}
