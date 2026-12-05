package com.alaminitbd.onecreatorsoft.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.alaminitbd.onecreatorsoft.screenrecord.GalleryExportResult
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object ProjectStorageManager {
    private const val TAG = "ProjectStorageManager"

    val FOLDER_SCRIPTS = "scripts"
    val FOLDER_ORIGINAL_MEDIA = "original_media"
    val FOLDER_IMPORTED_MEDIA = "imported_media"
    val FOLDER_RECORDED_MEDIA = "recorded_media"
    val FOLDER_AUDIO = "audio"
    val FOLDER_IMAGES = "images"
    val FOLDER_THUMBNAILS = "thumbnails"
    val FOLDER_SUBTITLES = "subtitles"
    val FOLDER_NEWS_TEMPLATES = "news_templates"
    val FOLDER_TIMELINE = "timeline"
    val FOLDER_EXPORTS = "exports"

    val ALL_FOLDERS = listOf(
        FOLDER_SCRIPTS,
        FOLDER_ORIGINAL_MEDIA,
        FOLDER_IMPORTED_MEDIA,
        FOLDER_RECORDED_MEDIA,
        FOLDER_AUDIO,
        FOLDER_IMAGES,
        FOLDER_THUMBNAILS,
        FOLDER_SUBTITLES,
        FOLDER_NEWS_TEMPLATES,
        FOLDER_TIMELINE,
        FOLDER_EXPORTS
    )

    fun getProjectBaseDir(context: Context, projectId: String): File {
        val baseDir = File(context.filesDir, "projects/$projectId")
        if (!baseDir.exists()) {
            baseDir.mkdirs()
        }
        return baseDir
    }

    fun getProjectFolderDir(context: Context, projectId: String, folderName: String): File {
        val folderDir = File(getProjectBaseDir(context, projectId), folderName)
        if (!folderDir.exists()) {
            folderDir.mkdirs()
        }
        return folderDir
    }

    fun initializeProjectDirectories(context: Context, projectId: String): List<ProjectFolderEntity> {
        val createdFolders = mutableListOf<ProjectFolderEntity>()
        for (folder in ALL_FOLDERS) {
            val dir = getProjectFolderDir(context, projectId, folder)
            createdFolders.add(
                ProjectFolderEntity(
                    id = UUID.randomUUID().toString(),
                    projectId = projectId,
                    folderName = folder,
                    folderType = folder,
                    parentFolderId = null,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
        return createdFolders
    }

    /**
     * Copy imported or recorded media from Content URI into app-managed project directory.
     * Uses buffered streaming (64KB chunks) to prevent OutOfMemoryError with large video/audio.
     * Cleans up partial files on failure.
     * Preserves original source file, persists local copy, and returns local file URI.
     */
    fun importMediaFile(
        context: Context,
        projectId: String,
        sourceUri: Uri,
        originalFileName: String,
        mediaType: MediaType
    ): Pair<Uri, String?> {
        val targetFolderName = when (mediaType) {
            MediaType.VIDEO -> FOLDER_IMPORTED_MEDIA
            MediaType.AUDIO -> FOLDER_AUDIO
            MediaType.IMAGE, MediaType.PHOTO, MediaType.LOGO -> FOLDER_IMAGES
            MediaType.THUMBNAIL -> FOLDER_THUMBNAILS
            MediaType.SUBTITLE -> FOLDER_SUBTITLES
            MediaType.NEWS_TEMPLATE -> FOLDER_NEWS_TEMPLATES
            else -> FOLDER_ORIGINAL_MEDIA
        }

        val targetDir = getProjectFolderDir(context, projectId, targetFolderName)
        val safeFileName = "${System.currentTimeMillis()}_${originalFileName.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}"
        val destFile = File(targetDir, safeFileName)

        try {
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(64 * 1024) // 64 KB buffer for streaming large video/audio
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                    }
                    output.flush()
                }
            } ?: run {
                Log.e(TAG, "ContentResolver returned null InputStream for $sourceUri")
                return Pair(sourceUri, null)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy media from URI: $sourceUri to ${destFile.absolutePath}", e)
            if (destFile.exists()) {
                destFile.delete() // Clean up partial failed copy
            }
            return Pair(sourceUri, null)
        }

        val localUri = Uri.fromFile(destFile)
        val thumbnailUri = if (mediaType == MediaType.VIDEO) {
            generateVideoThumbnail(context, projectId, destFile)
        } else null

        return Pair(localUri, thumbnailUri?.toString())
    }

    fun generateVideoThumbnail(context: Context, projectId: String, videoFile: File): Uri? {
        val retriever = MediaMetadataRetriever()
        var bmp: Bitmap? = null
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            bmp = retriever.getFrameAtTime(1000000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)

            if (bmp != null) {
                val thumbDir = getProjectFolderDir(context, projectId, FOLDER_THUMBNAILS)
                val thumbFile = File(thumbDir, "thumb_${videoFile.nameWithoutExtension}.jpg")
                FileOutputStream(thumbFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
                Uri.fromFile(thumbFile)
            } else null
        } catch (e: Exception) {
            Log.w(TAG, "Could not generate video thumbnail for ${videoFile.name}", e)
            null
        } finally {
            try { bmp?.recycle() } catch (_: Exception) {}
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    fun isMediaAccessible(context: Context, uriString: String): Boolean {
        return try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                val f = File(uri.path ?: return false)
                f.exists() && f.canRead()
            } else {
                context.contentResolver.openInputStream(uri)?.use { true } ?: false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun deleteProjectStorage(context: Context, projectId: String): Boolean {
        // Validation: Ensure projectId is non-blank and prevents path traversal (e.g. "../")
        if (projectId.isBlank() || projectId.contains("..") || projectId.contains("/")) {
            Log.e(TAG, "Unsafe projectId rejected for deletion: $projectId")
            return false
        }
        return try {
            val dir = File(context.filesDir, "projects/$projectId")
            if (dir.exists()) {
                dir.deleteRecursively()
            } else true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete project storage for $projectId", e)
            false
        }
    }

    fun getAvailableStorageBytes(context: Context): Long {
        return try {
            context.filesDir.usableSpace
        } catch (e: Exception) {
            Long.MAX_VALUE
        }
    }

    /**
     * Reads display dimensions (accounting for 90/270 EXIF rotation) and rotation degrees
     * without decoding the full pixel buffer into memory.
     */
    fun readImageDimensionsAndOrientation(imageFile: File): Triple<Int, Int, Int> {
        if (!imageFile.exists() || imageFile.length() <= 0L) {
            return Triple(0, 0, 0)
        }
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(imageFile.absolutePath, opts)
            val rawW = opts.outWidth.coerceAtLeast(0)
            val rawH = opts.outHeight.coerceAtLeast(0)
            val exif = ExifInterface(imageFile.absolutePath)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val degrees = exifOrientationToDegrees(orientation)
            if (degrees == 90 || degrees == 270) {
                Triple(rawH, rawW, degrees)
            } else {
                Triple(rawW, rawH, degrees)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read image dimensions/EXIF for ${imageFile.name}", e)
            Triple(0, 0, 0)
        }
    }

    /**
     * Generates a memory-efficient subsampled thumbnail respecting EXIF orientation.
     * Never loads full-resolution camera captures into Compose or memory.
     */
    fun generateImageThumbnail(
        context: Context,
        projectId: String,
        imageFile: File,
        maxDimension: Int = 512,
        targetDirOverride: File? = null
    ): Uri? {
        if (!imageFile.exists() || imageFile.length() <= 0L) return null
        var sampledBmp: Bitmap? = null
        var rotatedBmp: Bitmap? = null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(imageFile.absolutePath, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return null

            var sampleSize = 1
            while ((rawW / sampleSize) > maxDimension * 2 || (rawH / sampleSize) > maxDimension * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            sampledBmp = BitmapFactory.decodeFile(imageFile.absolutePath, decodeOpts) ?: return null

            val exif = ExifInterface(imageFile.absolutePath)
            val orientation = exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            val degrees = exifOrientationToDegrees(orientation)
            val finalBmp = if (degrees != 0) {
                val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
                rotatedBmp = Bitmap.createBitmap(
                    sampledBmp, 0, 0, sampledBmp.width, sampledBmp.height, matrix, true
                )
                rotatedBmp
            } else {
                sampledBmp
            }

            val thumbDir = targetDirOverride ?: getProjectFolderDir(context, projectId, FOLDER_THUMBNAILS)
            if (!thumbDir.exists()) thumbDir.mkdirs()
            val thumbFile = File(thumbDir, "thumb_${imageFile.nameWithoutExtension}.jpg")
            FileOutputStream(thumbFile).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
            Uri.fromFile(thumbFile)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to generate image thumbnail for ${imageFile.name}", e)
            null
        } finally {
            if (rotatedBmp != null && rotatedBmp != sampledBmp) {
                runCatching { rotatedBmp.recycle() }
            }
            runCatching { sampledBmp?.recycle() }
        }
    }

    /**
     * Center-crops a real CameraX ImageCapture JPEG when a non-native aspect ratio (1:1 or 4:5)
     * is selected, preserving EXIF orientation and key camera metadata tags.
     */
    @Suppress("DEPRECATION")
    fun cropCapturedJpegToAspectRatioIfNeeded(
        sourceFile: File,
        desiredDisplayAspectRatio: Float?,
        jpegQuality: Int = 95
    ): Boolean {
        if (desiredDisplayAspectRatio == null || desiredDisplayAspectRatio <= 0f) return true
        if (!sourceFile.exists() || sourceFile.length() <= 0L) return false

        var regionBmp: Bitmap? = null
        val tempOut = File(sourceFile.parentFile, "${sourceFile.nameWithoutExtension}_crop_tmp.jpg")
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return false

            val srcExif = ExifInterface(sourceFile.absolutePath)
            val orientation = srcExif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            val degrees = exifOrientationToDegrees(orientation)

            // Convert desired display W/H aspect ratio into raw sensor coordinates
            val rawTargetRatio = if (degrees == 90 || degrees == 270) {
                1f / desiredDisplayAspectRatio
            } else {
                desiredDisplayAspectRatio
            }
            val currentRawRatio = rawW.toFloat() / rawH.toFloat()
            if (kotlin.math.abs(currentRawRatio - rawTargetRatio) < 0.015f) {
                return true
            }

            val cropRect = if (currentRawRatio > rawTargetRatio) {
                val targetW = (rawH * rawTargetRatio).roundToInt().coerceIn(1, rawW)
                val left = ((rawW - targetW) / 2).coerceAtLeast(0)
                Rect(left, 0, left + targetW, rawH)
            } else {
                val targetH = (rawW / rawTargetRatio).roundToInt().coerceIn(1, rawH)
                val top = ((rawH - targetH) / 2).coerceAtLeast(0)
                Rect(0, top, rawW, top + targetH)
            }

            val decoder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                BitmapRegionDecoder.newInstance(sourceFile.absolutePath)
            } else {
                BitmapRegionDecoder.newInstance(sourceFile.absolutePath, false)
            }
            try {
                regionBmp = decoder.decodeRegion(cropRect, BitmapFactory.Options())
            } finally {
                decoder.recycle()
            }
            if (regionBmp == null) return false

            FileOutputStream(tempOut).use { out ->
                regionBmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(75, 100), out)
                out.flush()
            }

            val dstExif = ExifInterface(tempOut.absolutePath)
            val exifTags = listOf(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.TAG_DATETIME,
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_APERTURE_VALUE,
                ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_ISO_SPEED_RATINGS,
                ExifInterface.TAG_FLASH,
                ExifInterface.TAG_WHITE_BALANCE
            )
            exifTags.forEach { tag ->
                srcExif.getAttribute(tag)?.let { value ->
                    dstExif.setAttribute(tag, value)
                }
            }
            dstExif.saveAttributes()

            if (!tempOut.renameTo(sourceFile)) {
                tempOut.copyTo(sourceFile, overwrite = true)
                tempOut.delete()
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Aspect crop failed, keeping original capture", e)
            if (tempOut.exists()) tempOut.delete()
            false
        } finally {
            runCatching { regionBmp?.recycle() }
        }
    }

    /**
     * Atomically moves or copies a pending captured photo into the project's images directory.
     */
    fun commitPendingPhotoToProject(
        context: Context,
        projectId: String,
        pendingFile: File
    ): File {
        val imagesDir = getProjectFolderDir(context, projectId, FOLDER_IMAGES)
        val destFile = File(imagesDir, pendingFile.name)
        if (pendingFile.absolutePath == destFile.absolutePath) {
            return destFile
        }
        if (pendingFile.renameTo(destFile)) {
            return destFile
        }
        pendingFile.copyTo(destFile, overwrite = true)
        pendingFile.delete()
        return destFile
    }

    /**
     * Exports a captured JPEG to the user's Device Gallery via scoped MediaStore IS_PENDING
     * on API 29+, or app-scoped Pictures directory on API < 29 without broad permissions.
     */
    fun exportPhotoToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String = sourceFile.name
    ): GalleryExportResult {
        if (!sourceFile.exists() || sourceFile.length() <= 0L) {
            return GalleryExportResult.Failure("Source photo file is missing or empty.")
        }
        val available = getAvailableStorageBytes(context)
        if (available < sourceFile.length() + 512L * 1024L) {
            return GalleryExportResult.Failure("Insufficient storage space to export photo.")
        }

        val safeName = if (displayName.lowercase().endsWith(".jpg") || displayName.lowercase().endsWith(".jpeg")) {
            displayName
        } else {
            "$displayName.jpg"
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val pendingValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AR Creator Studio")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val insertedUri = runCatching { resolver.insert(collection, pendingValues) }.getOrNull()
                ?: return GalleryExportResult.Failure("Failed to create MediaStore gallery entry.")

            try {
                var copied = 0L
                val outStream = resolver.openOutputStream(insertedUri)
                    ?: throw IllegalStateException("ContentResolver returned null OutputStream")
                outStream.use { output ->
                    FileInputStream(sourceFile).use { input ->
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
                    throw IllegalStateException("Copied zero bytes to MediaStore")
                }
                val commitValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(insertedUri, commitValues, null, null)
                GalleryExportResult.Success(
                    exportedUri = insertedUri,
                    displayName = safeName,
                    destinationFolder = "${Environment.DIRECTORY_PICTURES}/AR Creator Studio",
                    bytesCopied = copied
                )
            } catch (t: Throwable) {
                runCatching { resolver.delete(insertedUri, null, null) }
                GalleryExportResult.Failure(t.localizedMessage ?: "Failed to export photo to Gallery.")
            }
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
            val destDir = File(baseDir, "AR Creator Studio").apply { mkdirs() }
            val destFile = File(destDir, safeName)
            try {
                sourceFile.copyTo(destFile, overwrite = true)
                GalleryExportResult.Success(
                    exportedUri = Uri.fromFile(destFile),
                    displayName = safeName,
                    destinationFolder = destDir.absolutePath,
                    bytesCopied = destFile.length()
                )
            } catch (t: Throwable) {
                if (destFile.exists()) destFile.delete()
                GalleryExportResult.Failure(t.localizedMessage ?: "Failed to export photo.")
            }
        }
    }

    private fun exifOrientationToDegrees(orientation: Int): Int {
        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270
            else -> 0
        }
    }
}
