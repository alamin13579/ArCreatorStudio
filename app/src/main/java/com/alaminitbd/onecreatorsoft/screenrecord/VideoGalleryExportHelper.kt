package com.alaminitbd.onecreatorsoft.screenrecord

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Dedicated, deduplicated Device Gallery export helper for Camera Studio video recordings.
 * Delegates scoped-storage MediaStore insertion (Movies/AR Creator Studio, IS_PENDING,
 * video/mp4, failure cleanup) without altering ScreenRecorder or Photo export behavior.
 */
object VideoGalleryExportHelper {

    private val mutex = Mutex()
    private val exportedFilesCache = LinkedHashMap<String, GalleryExportResult.Success>()

    suspend fun exportCameraVideoToGallery(
        context: Context,
        sourceFile: File,
        displayName: String = sourceFile.name,
        durationMs: Long = 0L
    ): GalleryExportResult = withContext(Dispatchers.IO) {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return@withContext GalleryExportResult.Failure("Recorded video file is missing or empty.")
        }

        val cacheKey = buildDedupKey(sourceFile)
        mutex.withLock {
            exportedFilesCache[cacheKey]?.let { previous ->
                return@withContext previous
            }

            val result = ScreenRecorderMediaStoreExporter.exportVideoToGallery(
                context = context,
                sourceFile = sourceFile,
                displayName = displayName,
                durationMs = durationMs
            )

            if (result is GalleryExportResult.Success) {
                if (exportedFilesCache.size >= 32) {
                    val oldestKey = exportedFilesCache.keys.firstOrNull()
                    if (oldestKey != null) exportedFilesCache.remove(oldestKey)
                }
                exportedFilesCache[cacheKey] = result
            }
            result
        }
    }

    internal fun buildDedupKey(file: File): String = "${file.absolutePath}:${file.length()}"
}
