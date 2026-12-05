package com.alaminitbd.onecreatorsoft.ui.toolbox

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class ImageExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val supportsQuality: Boolean
) {
    JPEG("JPEG", "jpg", "image/jpeg", true),
    PNG("PNG (Lossless)", "png", "image/png", false),
    WEBP("WebP", "webp", "image/webp", true)
}

data class ImageResizePreset(
    val id: String,
    val label: String,
    val width: Int,
    val height: Int
)

data class InspectedImageInfo(
    val sourceUri: Uri,
    val displayName: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val exifOrientation: Int,
    val fileSizeBytes: Long,
    val hasAlpha: Boolean,
    val aspectRatioLabel: String
)

data class ProcessedImageOutcome(
    val previewBitmap: Bitmap,
    val encodedBytes: ByteArray,
    val outputWidth: Int,
    val outputHeight: Int,
    val format: ImageExportFormat,
    val originalBytes: Long,
    val compressedBytes: Long,
    val sizeDeltaPercent: Double
)

object ImageToolsEngine {

    const val MIN_DIMENSION = 16
    const val MAX_DIMENSION = 4096
    const val MAX_DECODE_EDGE = 2560

    val standardPresets: List<ImageResizePreset> = listOf(
        ImageResizePreset("fhd_16_9", "1920×1080 (16:9)", 1920, 1080),
        ImageResizePreset("hd_16_9", "1280×720 (HD)", 1280, 720),
        ImageResizePreset("sq_1_1", "1080×1080 (1:1)", 1080, 1080),
        ImageResizePreset("port_4_5", "1080×1350 (4:5)", 1080, 1350),
        ImageResizePreset("vert_9_16", "1080×1920 (9:16)", 1080, 1920)
    )

    fun calculateSampleSize(rawWidth: Int, rawHeight: Int, maxEdge: Int = MAX_DECODE_EDGE): Int {
        if (rawWidth <= 0 || rawHeight <= 0 || maxEdge <= 0) return 1
        var sampleSize = 1
        val targetLimit = maxEdge.coerceAtLeast(128)
        while ((rawWidth / (sampleSize * 2)) >= targetLimit && (rawHeight / (sampleSize * 2)) >= targetLimit) {
            sampleSize *= 2
        }
        // Also prevent huge single-axis images (panoramas) from exceeding 2x maxEdge
        while (max(rawWidth / sampleSize, rawHeight / sampleSize) > targetLimit * 2) {
            sampleSize *= 2
        }
        return sampleSize.coerceAtLeast(1)
    }

    fun calculateAspectLockedHeight(
        newWidth: Int,
        origWidth: Int,
        origHeight: Int
    ): Int {
        if (origWidth <= 0 || origHeight <= 0) return newWidth.coerceIn(MIN_DIMENSION, MAX_DIMENSION)
        val ratio = origHeight.toDouble() / origWidth.toDouble()
        return (newWidth * ratio).roundToInt().coerceIn(MIN_DIMENSION, MAX_DIMENSION)
    }

    fun calculateAspectLockedWidth(
        newHeight: Int,
        origWidth: Int,
        origHeight: Int
    ): Int {
        if (origWidth <= 0 || origHeight <= 0) return newHeight.coerceIn(MIN_DIMENSION, MAX_DIMENSION)
        val ratio = origWidth.toDouble() / origHeight.toDouble()
        return (newHeight * ratio).roundToInt().coerceIn(MIN_DIMENSION, MAX_DIMENSION)
    }

    fun formatAspectRatio(width: Int, height: Int): String {
        if (width <= 0 || height <= 0) return "—"
        fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
        val d = gcd(width, height)
        val rw = width / d
        val rh = height / d
        return "$rw:$rh"
    }

    fun calculateSavingsPercent(originalBytes: Long, compressedBytes: Long): Double {
        if (originalBytes <= 0L) return 0.0
        return ((originalBytes - compressedBytes).toDouble() / originalBytes.toDouble()) * 100.0
    }

    fun buildExifTransformMatrix(exifOrientation: Int): Matrix {
        val matrix = Matrix()
        when (exifOrientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> Unit
        }
        return matrix
    }

    fun isOrientationSwappingAxes(exifOrientation: Int): Boolean {
        return exifOrientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            exifOrientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE
    }

    fun applyExifOrientation(bitmap: Bitmap, exifOrientation: Int): Bitmap {
        val matrix = buildExifTransformMatrix(exifOrientation)
        if (matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun resolveCompressFormat(format: ImageExportFormat, quality: Int): Bitmap.CompressFormat {
        return when (format) {
            ImageExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
            ImageExportFormat.PNG -> Bitmap.CompressFormat.PNG
            ImageExportFormat.WEBP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (quality >= 100) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }
        }
    }

    fun inspectUri(context: Context, uri: Uri): Result<InspectedImageInfo> {
        return runCatching {
            val resolver = context.contentResolver
            var displayName = "image_${System.currentTimeMillis()}"
            var fileSize = -1L

            if (uri.scheme == "file") {
                val f = File(uri.path ?: "")
                if (f.exists()) {
                    displayName = f.name
                    fileSize = f.length()
                }
            } else {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx >= 0) {
                                cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                            }
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                fileSize = cursor.getLong(sizeIdx)
                            }
                        }
                    }
                if (fileSize <= 0L) {
                    runCatching {
                        resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                            if (afd.length > 0) fileSize = afd.length
                        }
                    }
                }
            }

            if (fileSize <= 0L) {
                fileSize = resolver.openInputStream(uri)?.use { stream ->
                    val buf = ByteArray(8192)
                    var total = 0L
                    var read: Int
                    while (stream.read(buf).also { read = it } != -1) {
                        total += read
                    }
                    total
                } ?: 0L
            }

            if (fileSize <= 0L) {
                throw IllegalArgumentException("Empty or unreadable image file")
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: throw IllegalStateException("Unable to read selected image")

            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                throw IllegalArgumentException("Corrupt or unsupported image file")
            }

            val exifOrientation = runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val visualWidth = if (isOrientationSwappingAxes(exifOrientation)) boundsOpts.outHeight else boundsOpts.outWidth
            val visualHeight = if (isOrientationSwappingAxes(exifOrientation)) boundsOpts.outWidth else boundsOpts.outHeight

            val sampleForAlpha = calculateSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 512)
            val probeOpts = BitmapFactory.Options().apply { inSampleSize = sampleForAlpha }
            val probeBmp = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, probeOpts)
            } ?: throw IllegalArgumentException("Unable to decode selected image")
            val hasAlpha = probeBmp.hasAlpha()
            probeBmp.recycle()

            val mimeType = resolver.getType(uri)
                ?: boundsOpts.outMimeType
                ?: when (displayName.substringAfterLast('.', "").lowercase()) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                }

            InspectedImageInfo(
                sourceUri = uri,
                displayName = displayName,
                mimeType = mimeType,
                width = visualWidth,
                height = visualHeight,
                exifOrientation = exifOrientation,
                fileSizeBytes = fileSize.coerceAtLeast(0L),
                hasAlpha = hasAlpha,
                aspectRatioLabel = formatAspectRatio(visualWidth, visualHeight)
            )
        }
    }

    fun processImage(
        context: Context,
        info: InspectedImageInfo,
        targetWidth: Int,
        targetHeight: Int,
        format: ImageExportFormat,
        quality: Int
    ): Result<ProcessedImageOutcome> {
        return runCatching {
            val clampedW = targetWidth.coerceIn(MIN_DIMENSION, MAX_DIMENSION)
            val clampedH = targetHeight.coerceIn(MIN_DIMENSION, MAX_DIMENSION)
            val clampedQuality = quality.coerceIn(10, 100)

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(info.sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            } ?: throw IllegalStateException("Cannot reopen image source")

            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                throw IllegalArgumentException("Corrupt or unreadable image")
            }

            val requestedEdge = max(clampedW, clampedH).coerceAtLeast(1024).coerceAtMost(MAX_DECODE_EDGE)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = calculateSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, requestedEdge)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val sampled = context.contentResolver.openInputStream(info.sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: throw IllegalStateException("Failed to decode image")

            val oriented = try {
                applyExifOrientation(sampled, info.exifOrientation)
            } finally {
                if (sampled.isRecycled.not() && isOrientationSwappingAxesOrNonIdentity(info.exifOrientation)) {
                    // Only recycle if applyExifOrientation returned a different instance (handled below safely)
                }
            }
            if (oriented !== sampled && !sampled.isRecycled) {
                sampled.recycle()
            }

            val resized = if (oriented.width != clampedW || oriented.height != clampedH) {
                val scaled = Bitmap.createScaledBitmap(oriented, clampedW, clampedH, true)
                if (scaled !== oriented && !oriented.isRecycled) {
                    oriented.recycle()
                }
                scaled
            } else {
                oriented
            }

            // For JPEG output, composite transparent pixels onto white so alpha isn't black
            val readyForEncode = if (format == ImageExportFormat.JPEG && resized.hasAlpha()) {
                val flattened = Bitmap.createBitmap(resized.width, resized.height, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(flattened)
                canvas.drawColor(android.graphics.Color.WHITE)
                canvas.drawBitmap(resized, 0f, 0f, null)
                resized.recycle()
                flattened
            } else {
                resized
            }

            val outStream = ByteArrayOutputStream()
            val compressFormat = resolveCompressFormat(format, clampedQuality)
            val encodeSuccess = readyForEncode.compress(compressFormat, clampedQuality, outStream)
            if (!encodeSuccess) {
                readyForEncode.recycle()
                throw IllegalStateException("Bitmap compression failed for ${format.label}")
            }

            val encodedBytes = outStream.toByteArray()
            val previewBmp = BitmapFactory.decodeByteArray(encodedBytes, 0, encodedBytes.size)
                ?: readyForEncode
            if (previewBmp !== readyForEncode && !readyForEncode.isRecycled) {
                readyForEncode.recycle()
            }

            val compressedSize = encodedBytes.size.toLong()
            val savings = calculateSavingsPercent(info.fileSizeBytes, compressedSize)

            ProcessedImageOutcome(
                previewBitmap = previewBmp,
                encodedBytes = encodedBytes,
                outputWidth = previewBmp.width,
                outputHeight = previewBmp.height,
                format = format,
                originalBytes = info.fileSizeBytes,
                compressedBytes = compressedSize,
                sizeDeltaPercent = savings
            )
        }
    }

    private fun isOrientationSwappingAxesOrNonIdentity(exifOrientation: Int): Boolean {
        return exifOrientation != ExifInterface.ORIENTATION_NORMAL &&
            exifOrientation != ExifInterface.ORIENTATION_UNDEFINED
    }

    /**
     * Saves processed image bytes as a brand-new separate file (never overwrites original).
     * Persists a managed copy under filesDir/toolbox_exports/images for Storage Inspector + optional MediaStore export.
     */
    fun saveProcessedImage(
        context: Context,
        outcome: ProcessedImageOutcome,
        baseName: String
    ): Result<File> {
        return runCatching {
            val safeBase = baseName.substringBeforeLast('.')
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "edited_image" }
            val filename = "${safeBase}_${outcome.outputWidth}x${outcome.outputHeight}_${System.currentTimeMillis()}.${outcome.format.extension}"

            val exportDir = File(context.filesDir, "toolbox_exports/images").apply { mkdirs() }
            val localFile = File(exportDir, filename)
            FileOutputStream(localFile).use { fos ->
                fos.write(outcome.encodedBytes)
                fos.flush()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                        put(MediaStore.Images.Media.MIME_TYPE, outcome.format.mimeType)
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AR Creator Studio")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(outcome.encodedBytes)
                            stream.flush()
                        }
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        context.contentResolver.update(uri, values, null, null)
                    }
                }
            }

            localFile
        }
    }

    fun writeShareTempFile(context: Context, outcome: ProcessedImageOutcome): File {
        val cacheDir = File(context.cacheDir, "shared_toolbox").apply { mkdirs() }
        // Clean stale share temp images
        cacheDir.listFiles()?.forEach { f ->
            if (f.name.startsWith("share_img_")) f.delete()
        }
        val shareFile = File(cacheDir, "share_img_${System.currentTimeMillis()}.${outcome.format.extension}")
        FileOutputStream(shareFile).use { fos ->
            fos.write(outcome.encodedBytes)
            fos.flush()
        }
        return shareFile
    }
}
