package com.alaminitbd.onecreatorsoft.screenrecord

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.VisibleForTesting
import com.alaminitbd.onecreatorsoft.data.ProjectStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

sealed class GalleryExportResult {
    data class Success(
        val exportedUri: Uri,
        val displayName: String,
        val destinationFolder: String,
        val bytesCopied: Long
    ) : GalleryExportResult()

    data class Failure(val reason: String) : GalleryExportResult()
}

/**
 * Exports screen recordings as a separate public copy to Movies/AR Creator Studio/
 * using Android Scoped Storage (MediaStore + IS_PENDING) on API 29+ and app-scoped Movies
 * fallback on API < 29, preserving original project files and avoiding broad permissions.
 */
object ScreenRecorderMediaStoreExporter {

    const val RELATIVE_SUBFOLDER = "AR Creator Studio"

    suspend fun exportVideoToGallery(
        context: Context,
        sourceFile: File,
        displayName: String = sourceFile.name,
        durationMs: Long = 0L
    ): GalleryExportResult = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return@withContext GalleryExportResult.Failure("Source recording file is missing or empty.")
        }

        val available = ProjectStorageManager.getAvailableStorageBytes(context)
        if (available < sourceFile.length() + 1024L * 1024L) {
            return@withContext GalleryExportResult.Failure("Insufficient storage space to export video.")
        }

        val safeName = ensureMp4Filename(displayName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            exportViaMediaStoreQ(
                context = context,
                collectionUri = collection,
                sourceFile = sourceFile,
                displayName = safeName,
                durationMs = durationMs
            )
        } else {
            exportLegacyAppMovies(
                context = context,
                sourceFile = sourceFile,
                displayName = safeName
            )
        }
    }

    @VisibleForTesting
    internal fun exportViaMediaStoreQ(
        context: Context,
        collectionUri: Uri,
        sourceFile: File,
        displayName: String,
        durationMs: Long = 0L
    ): GalleryExportResult {
        val resolver = context.contentResolver
        val pendingValues = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/$RELATIVE_SUBFOLDER"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            if (durationMs > 0L) {
                put(MediaStore.Video.Media.DURATION, durationMs)
            }
        }

        val insertedUri = try {
            resolver.insert(collectionUri, pendingValues)
        } catch (t: Throwable) {
            null
        } ?: return GalleryExportResult.Failure("Failed to create MediaStore gallery entry.")

        return try {
            var totalCopied = 0L
            val outStream = resolver.openOutputStream(insertedUri)
                ?: throw IllegalStateException("ContentResolver returned null OutputStream")
            outStream.use { output ->
                FileInputStream(sourceFile).use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        totalCopied += read
                    }
                    output.flush()
                }
            }

            if (totalCopied <= 0L) {
                throw IllegalStateException("Copied zero bytes to MediaStore")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val commitValues = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                resolver.update(insertedUri, commitValues, null, null)
            }

            GalleryExportResult.Success(
                exportedUri = insertedUri,
                displayName = displayName,
                destinationFolder = "${Environment.DIRECTORY_MOVIES}/$RELATIVE_SUBFOLDER",
                bytesCopied = totalCopied
            )
        } catch (t: Throwable) {
            // Delete incomplete pending entry after failure
            runCatching { resolver.delete(insertedUri, null, null) }
            GalleryExportResult.Failure(t.localizedMessage ?: "Failed to export video to Device Gallery.")
        }
    }

    private fun exportLegacyAppMovies(
        context: Context,
        sourceFile: File,
        displayName: String
    ): GalleryExportResult {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val destDir = File(baseDir, RELATIVE_SUBFOLDER).apply { mkdirs() }
        val destFile = buildUniqueFile(destDir, displayName)
        return try {
            var copied = 0L
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read
                    }
                    output.flush()
                }
            }
            if (copied <= 0L) {
                destFile.delete()
                GalleryExportResult.Failure("Exported zero bytes.")
            } else {
                GalleryExportResult.Success(
                    exportedUri = Uri.fromFile(destFile),
                    displayName = destFile.name,
                    destinationFolder = "${Environment.DIRECTORY_MOVIES}/$RELATIVE_SUBFOLDER",
                    bytesCopied = copied
                )
            }
        } catch (t: Throwable) {
            if (destFile.exists()) destFile.delete()
            GalleryExportResult.Failure(t.localizedMessage ?: "Failed to save video copy.")
        }
    }

    internal fun ensureMp4Filename(raw: String): String {
        val cleaned = raw.trim().ifBlank { "screen_${System.currentTimeMillis()}" }
            .replace("[^a-zA-Z0-9._-]".toRegex(), "_")
        return if (cleaned.endsWith(".mp4", ignoreCase = true)) cleaned else "$cleaned.mp4"
    }

    private fun buildUniqueFile(dir: File, fileName: String): File {
        val candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val stem = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "mp4")
        return File(dir, "${stem}_${System.currentTimeMillis()}.$ext")
    }
}
